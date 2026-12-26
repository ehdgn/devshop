package org.example.shopping;

import org.example.shopping.category.Category;
import org.example.shopping.category.CategoryRepository;
import org.example.shopping.payment.service.PaymentService;
import org.example.shopping.users.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 운영 설정(application-prod.yml)으로 실제로 띄워 본다. DB 만 MySQL 대신 H2 를 쓴다
class ProdProfileTest {

    // 첫 배포 때 쓰는 값. H2 는 LONGTEXT 열의 종류를 MySQL 과 다르게 알려 줘 validate 를 통과하지 못하므로 재시작 때도 쓴다
    private static final String CREATE_TABLES = "--spring.jpa.hibernate.ddl-auto=update";

    private final String dbUrl = "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1";

    @Test
    void 다시_시작해도_데이터가_남고_데모_데이터와_모의_결제는_없다() {
        try (var first = start(CREATE_TABLES)) {
            assertThat(first.getBean(UserRepository.class).count()).isZero();
            first.getBean(CategoryRepository.class).save(Category.builder().categoryName("남아야 하는 값").depth(1).build());
        }

        try (var second = start(CREATE_TABLES)) {
            assertThat(second.getBean(CategoryRepository.class).count()).isEqualTo(1);
            assertThat(ReflectionTestUtils.getField(second.getBean(PaymentService.class), "mockEnabled")).isEqualTo(false);
        }
    }

    @Test
    void 테이블이_없으면_만들지_않고_시작을_멈춘다() {
        assertThatThrownBy(this::start).isInstanceOf(BeanCreationException.class)
                .hasStackTraceContaining("missing table");
    }

    private ConfigurableApplicationContext start(String... extra) {
        List<String> args = new ArrayList<>(List.of(
                "--spring.profiles.active=prod", "--server.port=0",
                "--DB_URL=" + dbUrl, "--DB_USERNAME=sa", "--DB_PASSWORD=",
                "--MAIL_PASSWORD=test", "--FILE_UPLOAD_PATH=build/test-uploads", "--APP_ALLOWED_ORIGINS=http://localhost",
                "--oauth.kakao.client-id=test", "--oauth.kakao.client-secret=test",
                "--payment.toss.secret-key=test", "--payment.toss.client-key=test", "--payment.toss.base-url=http://localhost",
                "--address.juso.key=test"));
        args.addAll(List.of(extra));
        return new SpringApplicationBuilder(ShoppingApplication.class).run(args.toArray(String[]::new));
    }
}
