package org.example.shopping.users.owner;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.shopping._core.utils.ValidationGroups;
import org.example.shopping._core.utils.ValidationUtils;
import org.example.shopping.cart.CartService;
import org.example.shopping.users.MailService;
import org.springframework.validation.BindingResult;
import org.example.shopping.product.ProductResponse;
import org.example.shopping.product.ProductService;
import org.example.shopping.product.productEnum.ProductStatus;
import org.example.shopping.users.User;
import org.example.shopping.users.dto.UserRequest;
import org.example.shopping.users.owner.dto.OwnerRequest;
import org.example.shopping.users.user.UserService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

import java.util.List;
import java.util.stream.Collectors;

@Controller
@RequiredArgsConstructor
public class OwnerController {

    private final UserService userService;
    private final OwnerService ownerService;
    private final ProductService productService;
    private final CartService cartService;
    private final MailService mailService;
    private final ValidationUtils validationUtils;


    // 로그아웃
    @GetMapping("/owner/logout")
    public String logout(HttpSession session) {
        session.invalidate();
        return "redirect:/";
    }

    // ---------------------------------------- //

    // 회원가입 화면 요청

    @GetMapping("/owner/join")
    public String JoinForm() {
        return "user/owner/join-form";
    }

    @PostMapping("/owner/join")
    public String signUp(
            @Validated(ValidationGroups.OwnerSignUpOrderGroup.class) @ModelAttribute OwnerRequest.OwnerSignUpDTO ownerSignUpDTO,
            BindingResult bindingResult
    ) {
        validationUtils.validationChecker(bindingResult);
        mailService.requireVerified(ownerSignUpDTO.getEmail());

        User user = ownerService.ownerSignUp(ownerSignUpDTO);
        // 판매자도 다른 상점의 상품을 살 수 있어 장바구니가 필요하다 (없으면 장바구니 화면이 404)
        cartService.createCart(user);

        return "redirect:/user/login";
    }

    // ---------------------------------------- //

    // 판매자도 회원과 같은 내 정보 수정 화면을 쓴다 (판매자 전용 화면은 없다)
    @GetMapping("/owner/update")
    public String userUpdateView() {
        return "redirect:/user/update";
    }

    @GetMapping("/owner/dashboard")
    public String dashboard(HttpSession session, Model model) {
        User sessionUser = (User) session.getAttribute("sessionUser");

        List<ProductResponse.ListDTO> allProducts = productService.findAll(sessionUser.getId());

        long totalCount = allProducts.size();

        long  activeCount = productService.findByStatus(ProductStatus.ACTIVE, sessionUser.getId()).size();

        long soldOutCount = productService.findByStatus(ProductStatus.SOLD_OUT, sessionUser.getId()).size();

        List<ProductResponse.ListDTO> recentProducts =  allProducts.stream().limit(5).collect(Collectors.toList());

        model.addAttribute("totalCount", totalCount);
        model.addAttribute("activeCount", activeCount);
        model.addAttribute("soldOutCount", soldOutCount);
        model.addAttribute("recentProducts", recentProducts);
        model.addAttribute("sessionUser", sessionUser);

        return "user/owner/main";
    }
}
