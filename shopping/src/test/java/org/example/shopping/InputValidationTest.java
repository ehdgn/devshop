package org.example.shopping;

import org.example.shopping.users.User;
import org.example.shopping.users.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 화면을 거치지 않고 직접 보낸 잘못된 값은 저장되거나 500 이 나지 않고 400 으로 거절돼야 한다
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InputValidationTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository userRepository;

    @Test
    void 이름이_빈_카테고리는_저장되지_않는다() throws Exception {
        rejected(multipart("/admin/categories").file("imageUrl", new byte[0])
                .param("categoryName", "").param("displayOrder", "1"), "user01", "카테고리명은 필수입니다.");
    }

    @Test
    void 재고가_음수인_상품은_저장되지_않는다() throws Exception {
        rejected(multipart("/owner/products").file("thumbnail", new byte[0])
                .param("categoryId", "1").param("productName", "상품").param("productCode", "c1")
                .param("price", "1000").param("stockQuantity", "-5"), "user02", "재고는 0보다 작을 수 없습니다.");
    }

    @Test
    void 숫자_칸에_글자가_오면_내부_문구를_감춘다() throws Exception {
        rejected(multipart("/owner/products").file("thumbnail", new byte[0])
                .param("categoryId", "1").param("productName", "상품").param("productCode", "c1")
                .param("price", "abc"), "user02", "요청 형식이 올바르지 않습니다.");
    }

    @Test
    void 장바구니_값이_빠지면_400() throws Exception {
        rejected(json(patch("/cart/items/1/quantity"), "{}"), "user03", "수량을 입력해 주세요.");
        rejected(json(patch("/cart/items/checked"), "{}"), "user03", "선택 여부를 보내 주세요.");
    }

    @Test
    void 이메일이_없거나_형식이_틀리면_400() throws Exception {
        rejected(json(post("/user/email/codes"), "{}"), "user03", "이메일을 입력해 주세요.");
        rejected(json(post("/user/email/codes"), "{\"email\":\"abc\"}"), "user03", "유효한 이메일 주소를 입력해주세요.");
    }

    @Test
    void 결제_방식이_빠지면_400() throws Exception {
        rejected(post("/payments").param("cartId", "3"), "user03", "지원하지 않는 결제 방식입니다.");
    }

    // 지침의 오류 형식: 우리가 던진 예외와 스프링이 먼저 거절한 요청이 같은 모양이어야 한다
    @Test
    void 오류_응답은_모두_같은_형식이다() throws Exception {
        MockHttpSession buyer = session("user03");
        errorBody(patch("/cart/items/checked").session(buyer).contentType(MediaType.APPLICATION_JSON).content("{}"),
                400, "INVALID_INPUT", "isChecked");
        errorBody(get("/orders/999999").session(buyer), 404, "NOT_FOUND", "");
        errorBody(get("/no-such-page"), 404, "NOT_FOUND", "");
        errorBody(delete("/user/login"), 405, "METHOD_NOT_ALLOWED", "");
        errorBody(post("/payments").session(buyer), 400, "INVALID_INPUT", "");
    }

    @Test
    void health_는_DB_상태를_보여주고_자세한_정보는_감춘다() throws Exception {
        mvc.perform(get("/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.components.db.status").value("UP"))
                .andExpect(jsonPath("$.components.db.details").doesNotExist());
    }

    private void errorBody(MockHttpServletRequestBuilder request, int status, String code, String details) throws Exception {
        mvc.perform(request.accept(MediaType.APPLICATION_JSON))
                .andExpect(status().is(status))
                .andExpect(jsonPath("$.error.code").value(code))
                .andExpect(jsonPath("$.error.message").isNotEmpty())
                .andExpect(jsonPath("$.error.details").value(details));
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private MockHttpSession session(String username) {
        User user = userRepository.findByUsername(username).orElseThrow();
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("sessionUser", user);
        return session;
    }

    private void rejected(org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder<?> request,
                          String username, String message) throws Exception {
        mvc.perform(request.session(session(username)).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.message").value(message));
    }
}
