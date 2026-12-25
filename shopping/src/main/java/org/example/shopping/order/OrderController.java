package org.example.shopping.order;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.example.shopping.product.ProductService;
import org.example.shopping.users.User;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Controller
@RequiredArgsConstructor
public class OrderController {
    private final OrderService orderService;
    private final ProductService productService;

    @GetMapping("/orders")
    public String list(Model model, HttpSession session, @RequestParam(required = false) String keyword, HttpServletResponse response){
        // 환불·구매확정 후 뒤로가기 시 캐시된 예전 상태가 보이지 않도록
        response.setHeader("Cache-Control", "no-store");
        User sessionUser = (User) session.getAttribute("sessionUser");

        List<OrderResponse.OrderListDTO> orderList = orderService.orderList(sessionUser.getId(), keyword);

        model.addAttribute("orderList", orderList);
        model.addAttribute("keyword", keyword);
        // 검색 결과가 없는 것과 주문이 아예 없는 것은 다르다: 추천은 주문이 없을 때만
        boolean noOrders = orderList.isEmpty() && (keyword == null || keyword.isBlank());
        if (noOrders) model.addAttribute("newArrivals", productService.findNewArrivals());

        return "/user/mypage-orderList";
    }

    @GetMapping("/orders/{orderId}")
    public String detail(Model model, HttpSession session, @PathVariable Long orderId) {
        User sessionUser = (User) session.getAttribute("sessionUser");

        OrderResponse.OrderDetailDTO order = orderService.orderDetail(orderId, sessionUser.getId());

        model.addAttribute("order", order);

        return "user/mypage-orderDetail";
    }
}
