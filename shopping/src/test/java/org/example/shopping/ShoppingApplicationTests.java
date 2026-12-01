package org.example.shopping;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

// 테스트 전용 설정(application-test.yml: H2, 가짜 키)으로 띄운다. MySQL·.env 가 없어도 된다
@SpringBootTest
@ActiveProfiles("test")
class ShoppingApplicationTests {

    @Test
    void contextLoads() {
    }

}
