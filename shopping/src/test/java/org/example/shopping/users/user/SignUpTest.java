package org.example.shopping.users.user;

import org.example.shopping.users.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional // 끝나면 되돌려 다른 테스트에 회원이 남지 않게 한다
class SignUpTest {

    @Autowired UserRepository userRepository;
    @Autowired JdbcTemplate jdbc;

    @Test
    void 입력한_생일이_그대로_저장된다() {
        User user = userRepository.saveAndFlush(User.builder().username("birth01").birthday(LocalDate.of(1999, 5, 5)).build());

        assertEquals(LocalDate.of(1999, 5, 5),
                jdbc.queryForObject("SELECT birthday FROM user_tb WHERE id = ?", LocalDate.class, user.getId()));
    }

    // 동시에 가입하면 서비스의 중복 확인을 둘 다 통과한다. 그때 막아 주는 것은 DB 뿐이다
    @Test
    void 같은_아이디는_DB_가_거절한다() {
        assertThrows(DataIntegrityViolationException.class,
                () -> userRepository.saveAndFlush(User.builder().username("user03").build()));
    }
}
