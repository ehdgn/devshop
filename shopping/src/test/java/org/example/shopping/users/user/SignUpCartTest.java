package org.example.shopping.users.user;

import org.example.shopping.cart.CartRepository;
import org.example.shopping.cart.CartService;
import org.example.shopping.users.User;
import org.example.shopping.users.dto.UserRequest;
import org.example.shopping.users.dto.UserResponse;
import org.example.shopping.users.owner.OwnerService;
import org.example.shopping.users.owner.dto.OwnerRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

// 일반·판매자·카카오 가입 모두 회원과 장바구니가 함께 저장되거나, 함께 저장되지 않아야 한다
// @Transactional 을 붙이지 않는다: 테스트 트랜잭션에 묶이면 서비스가 정말 되돌리는지 볼 수 없다
@SpringBootTest
@ActiveProfiles("test")
class SignUpCartTest {

    @Autowired UserService userService;
    @Autowired OwnerService ownerService;
    @Autowired UserRepository userRepository;
    @Autowired CartRepository cartRepository;
    @MockitoSpyBean CartService cartService;

    private List<Supplier<User>> signUps(String name, long kakaoId) {
        return List.of(
                () -> userService.signUp(fill(new UserRequest.SignUpDTO(), name + "_user")),
                () -> {
                    OwnerRequest.OwnerSignUpDTO dto = fill(new OwnerRequest.OwnerSignUpDTO(), name + "_owner");
                    dto.setOwnerName("새 입점사");
                    return ownerService.ownerSignUp(dto);
                },
                () -> userService.findOrCreateKakaoUser(kakaoProfile(kakaoId)));
    }

    @Test
    void 가입하면_장바구니도_생긴다() {
        for (Supplier<User> signUp : signUps("ok", 1001L)) {
            assertTrue(cartRepository.findByUserId(signUp.get().getId()).isPresent());
        }
    }

    @Test
    void 장바구니를_만들지_못하면_회원도_저장되지_않는다() {
        long before = userRepository.count();
        doThrow(new IllegalStateException("장바구니 저장 실패")).when(cartService).createCart(any());

        for (Supplier<User> signUp : signUps("fail", 1002L)) {
            assertThrows(IllegalStateException.class, signUp::get);
        }

        assertEquals(before, userRepository.count());
    }

    private <T extends UserRequest.SignUpDTO> T fill(T dto, String username) {
        dto.setUsername(username);
        dto.setPassword("12341234");
        dto.setNickname("새회원");
        dto.setEmail(username + "@example.com");
        dto.setPhoneNumber("010-1234-5678");
        return dto;
    }

    private UserResponse.KakaoProfile kakaoProfile(long kakaoId) {
        UserResponse.KakaoAccount account = new UserResponse.KakaoAccount();
        account.setName("홍길동");
        account.setPhoneNumber("+82 10-1234-5678");
        UserResponse.KakaoProfile profile = new UserResponse.KakaoProfile();
        profile.setId(kakaoId);
        profile.setKakaoAccount(account);
        return profile;
    }
}
