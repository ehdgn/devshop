package org.example.shopping.users.user;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.shopping._core.errors.exception.Exception400;
import org.example.shopping._core.errors.exception.Exception401;
import org.example.shopping._core.errors.exception.Exception403;
import org.example.shopping._core.errors.exception.Exception404;
import org.example.shopping._core.utils.SocialUtils;
import org.example.shopping._core.utils.ValidationUtils;
import org.example.shopping.cart.CartRepository;
import org.example.shopping.cart.CartService;
import org.example.shopping.users.User;
import org.example.shopping.users.dto.UserRequest;
import org.example.shopping.users.dto.UserResponse;
import org.example.shopping.users.enums.OAuthProvider;
import org.example.shopping.users.enums.RoleType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserService {
    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final PasswordEncoder passwordEncoder;
    private final CartRepository cartRepository;
    private final CartService cartService;
    private final EntityManager entityManager;

    private static final int TOP_USERS_COUNT = 3;



    @Transactional
    public User signUp(@Valid UserRequest.SignUpDTO signUpDTO) {
        // 중복확인 버튼을 건너뛰고 보내도 DB 오류 대신 알맞은 안내가 나가도록 서버에서 다시 확인한다
        if (userRepository.findByUsername(signUpDTO.getUsername()).isPresent()) {
            throw new Exception400("이미 사용 중인 아이디입니다.");
        }
        if (userRepository.findByEmail(signUpDTO.getEmail()).isPresent()) {
            throw new Exception400("이미 가입된 이메일입니다.");
        }

        User user = signUpDTO.toEntity();
        user.setPassword(passwordEncoder.encode(signUpDTO.getPassword()));
        UserRole userRole = new UserRole(user, RoleType.USER);
        user.setRole(userRole);
        userRepository.save(user);
        // 회원과 같은 트랜잭션에서 만든다: 따로 저장하면 중간에 실패했을 때 장바구니 없는 회원이 남는다
        cartService.createCart(user);
        return user;
    }

    @Transactional
    public boolean usernameIsExist(String username) {
        return userRepository.findByUsername(username).isPresent();
    }

    // 로그인 실패를 예외로 알리지만 틀린 횟수는 저장돼야 하므로 되돌리지 않는다
    @Transactional(noRollbackFor = Exception401.class)
    public User login(@Valid UserRequest.LoginDTO loginDTO) {
        User userEntity = userRepository
                .findByUsername(loginDTO.getUsername())
                .orElseThrow(() -> new Exception401("아이디 또는 비밀번호가 일치하지 않아요"));

        if (userEntity == null) {
            throw new Exception400("회원이 아닙니다.");
        }

        // 비밀번호 검증
        if (!passwordMatches(userEntity, loginDTO.getPassword())) {
            throw new Exception401("아이디 또는 비밀번호가 일치하지 않습니다.");
        }

        return userEntity;
    }

    // 비밀번호를 확인하는 곳은 모두 여기를 거친다: 한 곳이라도 횟수를 세지 않으면 그쪽으로 계속 맞혀 볼 수 있다
    private boolean passwordMatches(User user, String rawPassword) {
        // 동시에 여러 번 시도하면 횟수를 서로 덮어쓰므로, 잠그고 최신 값을 다시 읽는다
        entityManager.refresh(user, LockModeType.PESSIMISTIC_WRITE);
        if (user.isLocked()) {
            throw new Exception400("비밀번호를 여러 번 틀려 잠시 잠겼습니다. 5분 뒤에 다시 시도해 주세요.");
        }
        if (passwordEncoder.matches(rawPassword, user.getPassword())) {
            user.passwordMatched();
            return true;
        }
        user.passwordFailed();
        if (user.isLocked()) {
            log.warn("비밀번호를 여러 번 틀려 잠금 userId={}", user.getId());
        }
        return false;
    }

    public User userUpdateView(Long userSessionId) {
        return userRepository.findById(userSessionId)
                .orElseThrow(() -> new Exception404("사용자를 못찾아요"));
    }

    @Transactional(noRollbackFor = Exception400.class) // 틀린 횟수를 저장한다
    public User userUpdate(@Valid UserRequest.UpdateDTO updateDTO, Long userId) {
        User userEntity = userRepository
                .findById(userId).orElseThrow(() -> new Exception404("사용자를 찾지 못하겠어요"));

        if (userEntity.isLocal()) {
            String currentPassword = updateDTO.getCurrentPassword();
            if (currentPassword == null || currentPassword.isBlank()) {
                throw new Exception400("현재 비밀번호를 입력해 주세요.");
            }
            if (!passwordMatches(userEntity, currentPassword)) {
                throw new Exception400("현재 비밀번호가 일치하지 않습니다.");
            }
            String newPassword = updateDTO.getNewPassword();
            if (newPassword != null && !newPassword.isEmpty()) {
                userEntity.setPassword(passwordEncoder.encode(newPassword));
            }
        }
        userEntity.update(updateDTO);

        return userEntity;
    }

    @Transactional
    public User findOrCreateKakaoUser(UserResponse.KakaoProfile profile) {
        // 카카오 회원번호로 찾는다: username 으로 찾으면 같은 이름으로 먼저 가입한 일반 계정에 로그인될 수 있음
        String kakaoId = String.valueOf(profile.getId());
        User userOrigin = userRepository.findByProviderAndProviderId(OAuthProvider.KAKAO, kakaoId).orElse(null);

        if (userOrigin != null) {
            return userOrigin;
        }

        String email = profile.getKakaoAccount().getEmail();
        if (email != null && userRepository.findByEmail(email).isPresent()) {
            throw new Exception400("같은 이메일로 가입된 계정이 있습니다. 아이디로 로그인해주세요.");
        }

        User newUser = User.builder()
                .username(uniqueUsername("kakao_" + kakaoId))
                .password(passwordEncoder.encode(UUID.randomUUID().toString())) // 비밀번호 로그인 불가: 카카오로만 로그인
                .provider(OAuthProvider.KAKAO)
                .providerId(kakaoId)
                .nickname(profile.getKakaoAccount().getName())
                .email(profile.getKakaoAccount().getEmail())
                .phoneNumber(profile.getKakaoAccount().getPhoneNumber().replace("+82 ", "0"))
                .gender(SocialUtils.convertGender(profile.getKakaoAccount().getGender()))
                .birthday(SocialUtils.convertBirthday(profile.getKakaoAccount().getBirthyear(), profile.getKakaoAccount().getBirthday()))
                .build();

        UserRole userRole = new UserRole(newUser, RoleType.USER);
        newUser.setRole(userRole);
        userRepository.save(newUser);
        cartService.createCart(newUser);
        return newUser;
    }

    // 일반 회원이 같은 아이디를 이미 쓰고 있으면 뒤에 무작위 문자를 붙인다
    private String uniqueUsername(String base) {
        String username = base;
        while (userRepository.findByUsername(username).isPresent()) {
            username = base + "_" + UUID.randomUUID().toString().substring(0, 4);
        }
        return username;
    }


    // 회원정보 조회

    // 로그인용 사용자 조회

    // 유저 전체 조회(권한 포함)
    public List<UserResponse.UserList> userList () {
        List<User> userList = userRepository.findAll();

        return userList.stream()
                .map(UserResponse.UserList::new).toList();
    }

    public long countUsers() {
        return userRepository.count();
    }

    public List<UserResponse.UserList> topTenList() {
        List<User> userList = userRepository.findTopUsers(TOP_USERS_COUNT);

        return userList.stream()
                .map(UserResponse.UserList::new).toList();
    }


    @Transactional
    public void deleteUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new Exception404("사용자 없음"));
        if (user.isAdmin()) {
            throw new Exception403("관리자 계정은 삭제할 수 없습니다");
        }
        cartRepository.deleteByUserId(user.getId());
        userRepository.deleteUserById(user.getId());
    }



    // 유저 권한 회수
}
