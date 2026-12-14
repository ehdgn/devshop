package org.example.shopping.payment;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.shopping._core.errors.exception.Exception400;
import org.example.shopping._core.errors.exception.Exception403;
import org.example.shopping._core.errors.exception.Exception404;
import org.example.shopping._core.errors.exception.Exception500;
import org.example.shopping.payment.dto.PaymentRequest;
import org.example.shopping.payment.dto.PaymentResponse;
import org.example.shopping.payment.service.PaymentService;
import org.example.shopping.users.User;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@Slf4j
@RequiredArgsConstructor
@Controller
public class PaymentController {


    private final PaymentService paymentService;
    private final Environment env;

    // 결제 생성
    @GetMapping("/checkout")
    public String createPaymentForm(
            HttpSession session,
            Long cartId,
            Model model
    ) {
        User sessionUser = (User) session.getAttribute("sessionUser");
        // 결제 화면은 장바구니에서만 들어온다: 번호 없이 오면 화면이 그려지지 않아 500 이 났다
        if (cartId == null) {
            return "redirect:/cart";
        }
        PaymentResponse.CartPaymentDTO cartPayment = paymentService.getCartInfo(cartId, sessionUser.getId());
        model.addAttribute("cartPayment", cartPayment);
        model.addAttribute("cartId", cartId);
        String clientKey = env.getProperty("payment.toss.client-key");
        // 토스가 결제 후 돌아올 주소: 지금 요청이 들어온 주소 기준 (localhost:8080 으로 고정하면 다른 포트·서버에서 깨진다)
        String baseUrl = ServletUriComponentsBuilder.fromCurrentContextPath().toUriString();
        model.addAttribute("tossClientKey", clientKey);
        model.addAttribute("baseUrl", baseUrl);
        model.addAttribute("mockEnabled", paymentService.isMockEnabled());
        return "payment/payment-form";
    }
    // ============================================================================================================

    // MOCK 결제
    @PostMapping("/payments")
    public String createPayment(PaymentRequest.CreateDTO createDTO, HttpSession session, @RequestParam Long cartId) {
        User sessionUser = (User) session.getAttribute("sessionUser");
        paymentService.createPayment(createDTO, sessionUser, cartId);
        return "redirect:/orders"; // 모의 결제도 결과를 바로 볼 수 있게 주문 내역으로

    }

    // ============================================================================================================

    // TOSS 결제
    @GetMapping("/payment/cart/{cartId}/approve")
    public String approvePaymentProc(HttpSession session, @PathVariable Long cartId, PaymentRequest.CreateDTO createDTO, Model model) {
        User sessionUser = (User) session.getAttribute("sessionUser");
        try {
            PaymentResponse.PaymentResultDTO result = paymentService.approvePayment(sessionUser, cartId, createDTO);
            model.addAttribute("orderId", createDTO.getOrderId());
            model.addAttribute("amount", createDTO.getAmount());
            model.addAttribute("method", createDTO.getMethod());
            model.addAttribute("paymentKey", createDTO.getPaymentKey());
            model.addAttribute("items", result.getItems());
            return "payment/payment-success";

        } catch (Exception400 | Exception403 | Exception404 | Exception500 e) {
            log.warn("[결제] 승인 거절 cartId={} 사유={}", cartId, e.getMessage());
            model.addAttribute("message", e.getMessage());
            return "payment/payment-fail";
        } catch (RuntimeException e) {
            // 예상하지 못한 예외의 문구에는 SQL 같은 내부 정보가 있을 수 있어 화면에 내보내지 않는다
            log.error("[결제] 승인 처리 중 오류 cartId={}", cartId, e);
            model.addAttribute("message", "결제를 처리하지 못했어요. 잠시 후 다시 시도해 주세요.");
            return "payment/payment-fail";
        }
    }

    @GetMapping("/payment/cart/{cartId}/fail")
    public String failPaymentForm(@PathVariable Long cartId, String code, String message, Model model) {
        model.addAttribute("message", message);
        model.addAttribute("code", code);
        model.addAttribute("cartId", cartId);
        return "payment/payment-fail";

    }

    //==============================================================================================================================

    // 주문 상품 단위 환불 (결제는 부분취소)
    @PostMapping("/order-items/{id}/refunds")
    @ResponseBody
    public ResponseEntity<PaymentResponse.SingleRefundDTO> refund(@PathVariable(name = "id") Long orderItemId,
                                                                  HttpSession session,
                                                                  @RequestBody PaymentRequest.RefundDTO req) {
        User sessionUser = (User) session.getAttribute("sessionUser");
        return ResponseEntity.ok().body(paymentService.refund(orderItemId, sessionUser.getId(), req));
    }

    @PutMapping("/order-items/{id}/confirmation")
    @ResponseBody
    public ResponseEntity<Void> confirmPurchase(@PathVariable(name = "id") Long orderItemId,
                                             HttpSession session) {
        User sessionUser = (User) session.getAttribute("sessionUser");
        paymentService.confirmPurchase(orderItemId, sessionUser.getId());
        return ResponseEntity.ok().build();
    }

}
