package org.example.shopping.users.user;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.shopping._core.errors.exception.Exception400;
import org.example.shopping._core.utils.ValidationGroups;
import org.example.shopping._core.utils.ValidationUtils;
import org.example.shopping.cart.CartService;
import org.example.shopping.users.OAuthService;
import org.example.shopping.users.User;
import org.example.shopping.users.dto.UserRequest;
import org.example.shopping.users.dto.UserResponse;
import org.example.shopping.users.enums.Gender;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;


@Controller
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final CartService cartService;
    private final OAuthService oAuthService;
    private final ValidationUtils validationUtils;
    private final org.example.shopping.users.MailService mailService;

    @Value("${address.juso.key}")
    private String jusoKey;

    @GetMapping("/kakao")
    public String kakaoCallback(@RequestParam("code") String code, HttpServletRequest request, HttpSession session) {
        User loginUser = oAuthService.loginWithKakao(code);
        request.changeSessionId(); // 로그인 전에 알려진 세션 ID 를 그대로 쓰지 않게 (세션 고정 공격 방지)
        session.setAttribute("sessionUser", loginUser);
        return "redirect:/";
    }



    // 로그인 화면 요청
    // http://localhost:8080/user/login
    @GetMapping("/user/login")
    public String loginForm() {
        return "user/login-form";
    }

    // 로그인 기능 요청
    @PostMapping("/user/login")
    public String login(
            @Validated(ValidationGroups.LoginOrderGroup.class) @ModelAttribute UserRequest.LoginDTO loginDTO,
            BindingResult bindingResult, HttpServletRequest request, HttpSession session
    ) {
        validationUtils.validationChecker(bindingResult);
        User userEntity = userService.login(loginDTO);

        request.changeSessionId(); // 로그인 전에 알려진 세션 ID 를 그대로 쓰지 않게 (세션 고정 공격 방지)
        session.setAttribute("sessionUser", userEntity);

        return "redirect:/";
    }

    // ---------------------------------------- //

    // 로그아웃
    @PostMapping("/user/logout") // 링크(GET)만으로 로그아웃되지 않게
    public String logout(HttpSession session) {
        session.invalidate();
        return "redirect:/";
    }

    // ---------------------------------------- //

    // 회원가입 화면 요청
    // http://localhost:8080/join
    @GetMapping("/user/join")
    public String JoinForm() {
        return "user/join-form";
    }

    @PostMapping("/users")
    public String signUp(
            @Validated(ValidationGroups.SignUpOrderGroup.class) @ModelAttribute UserRequest.SignUpDTO signUpDTO, BindingResult bindingResult
    ) {
        validationUtils.validationChecker(bindingResult);
        mailService.requireVerified(signUpDTO.getEmail());

        User user = userService.signUp(signUpDTO);

        cartService.createCart(user);

        return "redirect:/user/login";
    }

    @GetMapping("/username-check")
    @ResponseBody
    public ResponseEntity<?> usernameCheck(@RequestParam("username") String username) {
        boolean isExist  = userService.usernameIsExist(username);

        if (isExist) {
            return ResponseEntity.badRequest().body("이미 사용중인 아이디");
        }

        return ResponseEntity.ok("사용 가능한 아이디");
    }

    @GetMapping("/popup/juso")
    public String jusoPopupGet(Model model, HttpServletRequest request) {
        model.addAttribute("confmKey", jusoKey);
        model.addAttribute("returnUrl", request.getRequestURL());
        return "user/popup/juso-popup";
    }


    // POST: 주소 API에서 데이터를 받아서 GET으로 리다이렉트
    @PostMapping("/popup/juso")
    public String jusoPopupPost(UserResponse.JusoResponseDTO jusoResponse)
            throws UnsupportedEncodingException {


        // DTO 내부 메서드로 URL 생성
        return jusoResponse.buildRedirectUrl();
    }

    // ---------------------------------------- //

    // 회원정보 수정 화면 요청
    @GetMapping("/user/edit")
    public String userUpdateView(
            HttpSession session,
            Model model
    ) {

        User sessionUser = (User) session.getAttribute("sessionUser");

        if (sessionUser == null) {
            return "redirect:/user/login";
        }
        User user = userService.userUpdateView(sessionUser.getId());
        model.addAttribute("sessionUser", user);

        if (user.getGender() != null) {
            model.addAttribute("isMale", user.getGender() == Gender.M);
            model.addAttribute("isFeMale", user.getGender() == Gender.F);
        }
        model.addAttribute("isNone", user.getGender() == null || user.getGender() == Gender.N);

        return "user/mypage-update";
    }

    // 회원정보 수정 기능 요청
    @PutMapping("/user")
    public String userUpdate(
            @Validated(ValidationGroups.UpdateOrderGroup.class) @ModelAttribute UserRequest.UpdateDTO updateDTO,
            BindingResult bindingResult, HttpSession session
    ) {

        User sessionUser = (User) session.getAttribute("sessionUser");
        validationUtils.validationChecker(bindingResult);
        User updateUser = userService.userUpdate(updateDTO, sessionUser.getId());

        session.setAttribute("sessionUser", updateUser);
        return "redirect:/";
    }

    // ---------------------------------------- //

    // 로그인용 사용자 조회

    // 유저 전체 조회(권한 포함)

    // 유저 권한 부여

    // 유저 권한 회수
}
