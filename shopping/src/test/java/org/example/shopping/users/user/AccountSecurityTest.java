package org.example.shopping.users.user;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 실제 DB 와 요청으로 확인한다. 틀린 횟수는 트랜잭션이 끝난 뒤에도 남아야 해서 @Transactional 을 쓰지 않는다
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class AccountSecurityTest {

    private static final String PASSWORD = "12341234";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @Test
    void 현재_비밀번호를_모르면_비밀번호를_바꿀_수_없다() throws Exception {
        MockHttpSession session = loggedIn("user03");

        edit(session, "wrong-pass", "hacked99").andExpect(status().isBadRequest());
        edit(session, "", "hacked99").andExpect(status().isBadRequest());
        login("user03", PASSWORD).andExpect(status().is3xxRedirection());

        edit(session, PASSWORD, "newpass99").andExpect(status().is3xxRedirection());
        login("user03", PASSWORD).andExpect(status().isUnauthorized());
        login("user03", "newpass99").andExpect(status().is3xxRedirection());
    }

    @Test
    void 새_비밀번호를_비우면_비밀번호는_그대로다() throws Exception {
        edit(loggedIn("user03"), PASSWORD, "").andExpect(status().is3xxRedirection());

        login("user03", PASSWORD).andExpect(status().is3xxRedirection());
        assertEquals("새이름", jdbc.queryForObject("SELECT nickname FROM user_tb WHERE id = 3", String.class));
    }

    @Test
    void 카카오_회원은_비밀번호_없이_정보를_고친다() throws Exception {
        MockHttpSession session = loggedIn("user03");
        jdbc.update("UPDATE user_tb SET provider = 'KAKAO' WHERE id = 3");

        edit(session, "", "hacked99").andExpect(status().is3xxRedirection());
        login("user03", PASSWORD).andExpect(status().is3xxRedirection()); // 새 비밀번호를 보내도 무시한다
    }

    @Test
    void 다섯_번_틀리면_맞는_비밀번호도_잠시_거절한다() throws Exception {
        for (int i = 0; i < 5; i++) {
            login("user03", "wrong-pass").andExpect(status().isUnauthorized());
        }
        login("user03", PASSWORD).andExpect(status().isBadRequest());
        login("user02", PASSWORD).andExpect(status().is3xxRedirection()); // 다른 회원은 그대로

        jdbc.update("UPDATE user_tb SET locked_until = TIMESTAMP '2000-01-01 00:00:00' WHERE id = 3");
        login("user03", PASSWORD).andExpect(status().is3xxRedirection());
    }

    @Test
    void 동시에_시도해도_다섯_번까지만_확인한다() throws Exception {
        Callable<Integer> attempt = () -> login("user03", "wrong-pass").andReturn().getResponse().getStatus();
        List<Integer> statuses = new ArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(8);
        for (Future<Integer> result : pool.invokeAll(Collections.nCopies(20, attempt))) {
            statuses.add(result.get());
        }
        pool.shutdown();

        assertEquals(5, statuses.stream().filter(s -> s == 401).count());
        assertEquals(15, statuses.stream().filter(s -> s == 400).count());
    }

    @Test
    void 삭제된_회원은_로그인이_풀린다() throws Exception {
        MockHttpSession session = loggedIn("user03");
        mvc.perform(get("/cart").session(session)).andExpect(status().isOk());

        mvc.perform(delete("/admin/users/3").session(loggedIn("user01"))).andExpect(status().is3xxRedirection());

        mvc.perform(get("/cart").session(session)).andExpect(status().isUnauthorized());
        assertTrue(session.isInvalid());
    }

    private ResultActions login(String username, String password) throws Exception {
        return mvc.perform(post("/user/login").param("username", username).param("password", password));
    }

    private MockHttpSession loggedIn(String username) throws Exception {
        return (MockHttpSession) login(username, PASSWORD).andExpect(status().is3xxRedirection())
                .andReturn().getRequest().getSession();
    }

    private ResultActions edit(MockHttpSession session, String currentPassword, String newPassword) throws Exception {
        return mvc.perform(put("/user").session(session).param("nickname", "새이름")
                .param("address.zipNo", "12345").param("address.roadAddr", "도로명").param("address.addrDetail", "1층")
                .param("currentPassword", currentPassword).param("newPassword", newPassword));
    }
}
