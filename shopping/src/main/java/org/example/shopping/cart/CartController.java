package org.example.shopping.cart;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.example.shopping._core.interceptor.SessionInterceptor;
import org.example.shopping.product.ProductService;
import org.example.shopping.users.User;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RequiredArgsConstructor
@Controller
public class CartController {
    private final CartService cartService;
    private final ProductService productService;

    // 장바구니 조회
    @GetMapping("/cart")
    public String cartItemList(Model model, HttpSession session, HttpServletResponse response) {
        // 수량 변경·삭제 후 뒤로가기 시 캐시된 예전 상태가 보이지 않도록
        response.setHeader("Cache-Control", "no-store");
        User sessionUser = (User) session.getAttribute("sessionUser");

        CartResponse.CartDTO cart = cartService.getCartByUserId(sessionUser.getId());

        model.addAttribute("cart", cart);
        if (!cart.isHasItems()) model.addAttribute("newArrivals", productService.findNewArrivals());

        return "cart/list";
    }

    // 아이템 추가
    @PostMapping("/cart/items")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> addProc(@RequestBody CartRequest.AddDTO addDTO, HttpSession session) {
        User sessionUser = (User) session.getAttribute("sessionUser");

        cartService.addCartItem(sessionUser.getId(), addDTO);

        // 헤더 배지를 새로고침 없이 바꾸도록 담은 뒤의 개수를 돌려준다
        return ResponseEntity.ok(countBody(sessionUser.getId()));
    }

    // 지금 장바구니 개수: 뒤로가기로 예전 화면이 되살아났을 때 헤더 배지를 맞추는 데 쓴다
    @GetMapping("/cart/count")
    @ResponseBody
    public Map<String, Object> count(HttpSession session) {
        User sessionUser = (User) session.getAttribute("sessionUser");
        return countBody(sessionUser.getId());
    }

    private Map<String, Object> countBody(Long userId) {
        long count = cartService.countItems(userId);
        return Map.of("cartCountLabel", SessionInterceptor.cartCountLabel(count), "hasCartItems", count > 0);
    }

    // 선택된 아이템 제거
    @DeleteMapping("/cart/items/checked")
    public String deleteCheckedItem(HttpSession session) {
        User sessionUser = (User) session.getAttribute("sessionUser");

        cartService.removeCheckedCartItem(sessionUser.getId());
        return "redirect:/cart";
    }

    // 아이템 단건 삭제
    @DeleteMapping("/cart/items/{cartItemId}")
    public String deleteItem(@PathVariable Long cartItemId, HttpSession session) {
        User sessionUser = (User) session.getAttribute("sessionUser");

        cartService.removeCartItem(sessionUser.getId(), cartItemId);
        return "redirect:/cart";
    }

    // 아이템 선택
    @PatchMapping("/cart/items/{cartItemId}/checked")
    @ResponseBody
    public CartResponse.AmountDTO updateCheck(@PathVariable Long cartItemId, HttpSession session) {
        User sessionUser = (User) session.getAttribute("sessionUser");

        return cartService.toggleItem(sessionUser.getId(), cartItemId);
    }

    // 전체 선택/해제
    @PatchMapping("/cart/items/checked")
    @ResponseBody
    public CartResponse.ToggleAllChecksDTO toggleAllChecks(
            HttpSession session,
            @Valid @RequestBody CartRequest.ToggleAllChecksDTO reqDTO
    ) {
        User sessionUser = (User) session.getAttribute("sessionUser");

        return cartService.toggleAllChecks(sessionUser.getId(), reqDTO);
    }


    // 아이템 개수/옵션 변경
    @PatchMapping("/cart/items/{cartItemId}/quantity")
    @ResponseBody
    public CartResponse.CartUpdateDTO updateOption(@PathVariable Long cartItemId,
                               @Valid @RequestBody CartRequest.UpdateOptionDTO updateOptionDTO,
                               HttpSession session) {
        User sessionUser = (User) session.getAttribute("sessionUser");

        return cartService.updateOption(cartItemId, updateOptionDTO, sessionUser.getId());
    }
}