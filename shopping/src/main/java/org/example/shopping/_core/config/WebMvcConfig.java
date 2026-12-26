package org.example.shopping._core.config;

import lombok.RequiredArgsConstructor;
import org.example.shopping._core.interceptor.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Paths;

@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {
    private final LoginInterceptor loginInterceptor;
    private final SessionInterceptor sessionInterceptor;
    private final OwnerInterceptor ownerInterceptor;
    private final AdminInterceptor adminInterceptor;
    private final CategoryInterceptor categoryInterceptor;

    @Value("${file.upload.path}")
    private String uploadPath;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 맨 앞: 삭제된 회원의 세션을 끊은 다음에 로그인·권한을 검사해야 한다
        registry.addInterceptor(sessionInterceptor)
                .addPathPatterns("/**");

        registry.addInterceptor(categoryInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns("/css/**", "/js/**", "/img/**");

        registry.addInterceptor(loginInterceptor)
                // /user/** 는 내 정보(/user)도 포함한다. 가입(POST /users, /owners)은 이 목록 밖이라 로그인 없이 된다
                .addPathPatterns("/orders/**", "/order-items/**", "/checkout", "/payments/**", "/payment/**",
                        "/reviews/**", "/user/**", "/cart/**", "/products/**", "/api/**")
                .excludePathPatterns(
                        "/user/login", "/user/join", "/user/email/**", "/user/logout",
                        "/products/{productId}", "/products/{productId}/reviews", "/products/{productId}/statistics"
                );

        registry.addInterceptor(adminInterceptor)
                .addPathPatterns("/admin/**")
                .excludePathPatterns("/admin/products/**");

        registry.addInterceptor(ownerInterceptor)
                .addPathPatterns("/owner/**")
                .excludePathPatterns("/owner/join");
    }


    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // 업로드 저장 경로(FileUtil)와 같은 설정값을 써야 저장한 이미지가 보인다
        String location = Paths.get(uploadPath).toAbsolutePath().normalize().toUri().toString();
        if (!location.endsWith("/")) {
            location += "/"; // 폴더가 아직 없으면 toUri() 가 끝에 / 를 붙이지 않음
        }
        registry.addResourceHandler("/images/**")
                .addResourceLocations(location);
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
