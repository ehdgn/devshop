package org.example.shopping.payment.service;

import org.example.shopping.cart.CartRequest;
import org.example.shopping.cart.CartService;
import org.example.shopping.payment.PaymentRepository;
import org.example.shopping.payment.dto.PaymentRequest;
import org.example.shopping.payment.paymentEnum.PaymentMethod;
import org.example.shopping.payment.service.gateway.PaymentResult;
import org.example.shopping.payment.service.gateway.TossPayGateway;
import org.example.shopping.users.MailService;
import org.example.shopping.users.User;
import org.example.shopping.users.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

// 커밋 뒤에 난 예외는 호출한 쪽까지 올라간다: 잡지 않으면 저장된 주문의 결제가 자동 취소된다
@SpringBootTest
@ActiveProfiles("test")
@DirtiesContext
class PaymentMailTest {

    @Autowired PaymentService paymentService;
    @Autowired PaymentRepository paymentRepository;
    @Autowired CartService cartService;
    @Autowired UserRepository userRepository;
    @MockitoBean MailService mailService;
    @MockitoBean TossPayGateway tossPayGateway;

    @Test
    void 메일_요청이_실패해도_주문은_남고_결제는_취소되지_않는다() {
        User buyer = userRepository.findByUsername("user03").orElseThrow();
        CartRequest.AddDTO add = new CartRequest.AddDTO();
        add.setProductId(1L);
        add.setQuantity(1);
        cartService.addCartItem(buyer.getId(), add);
        long before = paymentRepository.count();

        PaymentRequest.CreateDTO dto = new PaymentRequest.CreateDTO();
        dto.setMethod(PaymentMethod.TOSS_PAY);
        dto.setPaymentKey("pk-mail");
        dto.setOrderId("order-mail");
        dto.setAmount(paymentService.getCartInfo(3L, buyer.getId()).getTotalAmount());
        when(tossPayGateway.approve(any())).thenReturn(PaymentResult.ok("pk-mail"));
        doThrow(new TaskRejectedException("대기열이 가득 참")).when(mailService).sendPayInfo(any(), any());

        paymentService.approvePayment(buyer, 3L, dto);

        verify(mailService).sendPayInfo(any(), any());
        verify(tossPayGateway, never()).refund(any());
        assertEquals(before + 1, paymentRepository.count());
    }
}
