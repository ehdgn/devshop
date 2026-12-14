package org.example.shopping.payment.service;

import org.example.shopping._core.errors.exception.Exception400;
import org.example.shopping._core.errors.exception.Exception403;
import org.example.shopping._core.errors.exception.Exception500;
import org.example.shopping.order.OrderService;
import org.example.shopping.cart.Cart;
import org.example.shopping.cart.CartRepository;
import org.example.shopping.cartItem.CartItem;
import org.example.shopping.cartItem.CartItemRepository;
import org.example.shopping.order.Order;
import org.example.shopping.orderItem.OrderItem;
import org.example.shopping.orderItem.OrderItemRepository;
import org.example.shopping.orderItem.OrderItemStatus;
import org.example.shopping.payment.Payment;
import org.example.shopping.payment.PaymentRefundRepository;
import org.example.shopping.payment.dto.PaymentRequest;
import org.example.shopping.payment.log.HistoryRepository;
import org.example.shopping.payment.paymentEnum.PaymentMethod;
import org.example.shopping.payment.paymentEnum.PaymentStatus;
import org.example.shopping.payment.service.gateway.PaymentGateway;
import org.example.shopping.payment.service.gateway.PaymentGatewayResolver;
import org.example.shopping.payment.service.gateway.PaymentResult;
import org.example.shopping.product.Product;
import org.example.shopping.product.ProductRepository;
import org.example.shopping.users.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock OrderItemRepository orderItemRepository;
    @Mock PaymentRefundRepository refundRepository;
    @Mock HistoryRepository historyRepository;
    @Mock ProductRepository productRepository;
    @Mock CartRepository cartRepository;
    @Mock CartItemRepository cartItemRepository;
    @Mock PaymentGatewayResolver gatewayResolver;
    @Mock PaymentGateway gateway;
    @Mock OrderService orderService;
    @Mock TransactionTemplate tx;
    @Mock EntityManager entityManager;
    @InjectMocks PaymentService paymentService;

    User owner = User.builder().id(1L).username("buyer").build();

    // 테스트에서는 트랜잭션 없이 구간 안의 코드만 그대로 실행한다
    @BeforeEach
    void runTransactionBlocksDirectly() {
        lenient().when(tx.execute(any())).thenAnswer(inv -> inv.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
        lenient().doAnswer(inv -> {
            inv.<Consumer<TransactionStatus>>getArgument(0).accept(null);
            return null;
        }).when(tx).executeWithoutResult(any());
    }

    // 상품 2개(10,000원 x1, 5,000원 x2)를 20,000원에 결제한 주문의 첫 번째 상품
    private OrderItem paidItem() {
        Order order = Order.builder().user(owner).build();
        OrderItem first = new OrderItem(order, product(10_000L), 1);
        order.addItem(first);
        order.addItem(new OrderItem(order, product(5_000L), 2));
        Payment payment = Payment.builder().user(owner).order(order).amount(20_000L)
                .paymentKey("pk").method(PaymentMethod.TOSS_PAY).build();
        payment.paySuccess();
        order.setPayment(payment);
        return first;
    }

    private Product product(Long price) {
        Product product = mock(Product.class);
        lenient().when(product.getPrice()).thenReturn(price);
        lenient().when(product.isPurchasable()).thenReturn(true); // 판매중·승인된 입점사 상품
        return product;
    }

    @Test
    void 남의_주문상품은_환불할_수_없다() {
        OrderItem item = paidItem();
        when(orderItemRepository.findById(10L)).thenReturn(Optional.of(item));

        assertThrows(Exception403.class,
                () -> paymentService.refund(10L, 2L, new PaymentRequest.RefundDTO()));
        verifyNoInteractions(gatewayResolver);
    }

    @Test
    void 이미_환불된_상품은_다시_환불할_수_없다() {
        OrderItem item = paidItem();
        item.refund();
        when(orderItemRepository.findById(10L)).thenReturn(Optional.of(item));

        assertThrows(Exception400.class,
                () -> paymentService.refund(10L, 1L, new PaymentRequest.RefundDTO()));
        verifyNoInteractions(gatewayResolver);
    }

    @Test
    void 상품_하나를_환불하면_그_금액만_부분취소된다() {
        OrderItem item = paidItem();
        when(orderItemRepository.findById(10L)).thenReturn(Optional.of(item));
        when(gatewayResolver.resolve(PaymentMethod.TOSS_PAY)).thenReturn(gateway);
        when(gateway.refund(any())).thenReturn(PaymentResult.ok("pk"));
        when(orderItemRepository.changeFromPaid(10L, OrderItemStatus.REFUNDING)).thenReturn(1);
        when(refundRepository.save(any())).thenAnswer(inv -> {
            when(refundRepository.findById(any())).thenReturn(Optional.of(inv.getArgument(0)));
            return inv.getArgument(0);
        });

        paymentService.refund(10L, 1L, new PaymentRequest.RefundDTO());

        ArgumentCaptor<PaymentRequest.RefundDTO> sent = ArgumentCaptor.forClass(PaymentRequest.RefundDTO.class);
        verify(gateway).refund(sent.capture());
        assertEquals(10_000L, sent.getValue().getAmount());
        assertEquals(OrderItemStatus.REFUNDED, item.getStatus());
        Payment payment = item.getOrder().getPayment();
        assertEquals(PaymentStatus.PARTIAL_REFUNDED, payment.getStatus());
        assertEquals(10_000L, payment.getRemainingAmount());
        verify(productRepository).increaseStock(item.getProduct().getId(), 1);
    }

    @Test
    void 남의_주문상품은_구매확정할_수_없다() {
        OrderItem item = paidItem();
        when(orderItemRepository.findById(10L)).thenReturn(Optional.of(item));

        assertThrows(Exception403.class, () -> paymentService.confirmPurchase(10L, 2L));
    }

    @Test
    void 남의_장바구니로는_결제할_수_없다() {
        when(cartRepository.findById(7L)).thenReturn(Optional.of(new Cart(owner)));

        assertThrows(Exception403.class, () -> paymentService.getCartInfo(7L, 2L));
    }

    @Test
    void 조작된_금액이면_토스_승인을_요청하지_않는다() {
        Product product = product(10_000L);
        when(cartRepository.findById(7L)).thenReturn(Optional.of(new Cart(owner)));
        CartItem item = CartItem.builder().product(product).quantity(2).build();
        when(cartItemRepository.findByCartId(7L)).thenReturn(List.of(item));

        PaymentRequest.CreateDTO dto = new PaymentRequest.CreateDTO();
        dto.setMethod(PaymentMethod.TOSS_PAY);
        dto.setAmount(1_000L); // 실제 합계는 20,000원

        assertThrows(Exception400.class, () -> paymentService.approvePayment(owner, 7L, dto));
        verify(gatewayResolver, never()).resolve(any());
    }

    // 승인 주소에 method=MOCK 을 넣으면 모의 결제를 꺼 둔 환경에서도 돈 없이 주문됐고, 값을 빼면 확보한 재고가 돌아오지 않았다
    @Test
    void 승인_주소로는_토스_결제만_받고_재고를_건드리지_않는다() {
        for (PaymentMethod method : new PaymentMethod[]{PaymentMethod.MOCK, null}) {
            PaymentRequest.CreateDTO dto = new PaymentRequest.CreateDTO();
            dto.setMethod(method);
            dto.setAmount(20_000L);

            assertThrows(Exception400.class, () -> paymentService.approvePayment(owner, 7L, dto));
        }
        verifyNoInteractions(productRepository, gatewayResolver, orderService);
    }

    @Test
    void 재고가_부족하면_토스_승인을_요청하지_않는다() {
        Product product = product(10_000L);
        when(product.getId()).thenReturn(5L);
        when(cartRepository.findById(7L)).thenReturn(Optional.of(new Cart(owner)));
        CartItem item = CartItem.builder().product(product).quantity(2).build();
        when(cartItemRepository.findByCartId(7L)).thenReturn(List.of(item));
        when(productRepository.decreaseStock(5L, 2)).thenReturn(0); // 조건(재고 >= 수량)에 맞는 행 없음

        PaymentRequest.CreateDTO dto = new PaymentRequest.CreateDTO();
        dto.setMethod(PaymentMethod.TOSS_PAY);
        dto.setAmount(20_000L);

        assertThrows(Exception400.class, () -> paymentService.approvePayment(owner, 7L, dto));
        verify(gatewayResolver, never()).resolve(any());
    }

    @Test
    void 판매중지나_정지된_입점사_상품이면_토스_승인을_요청하지_않는다() {
        Product product = product(10_000L);
        when(product.isPurchasable()).thenReturn(false); // 장바구니에 담은 뒤 판매중지·입점사 정지
        when(cartRepository.findById(7L)).thenReturn(Optional.of(new Cart(owner)));
        CartItem item = CartItem.builder().product(product).quantity(2).build();
        when(cartItemRepository.findByCartId(7L)).thenReturn(List.of(item));

        PaymentRequest.CreateDTO dto = new PaymentRequest.CreateDTO();
        dto.setMethod(PaymentMethod.TOSS_PAY);
        dto.setAmount(20_000L);

        assertThrows(Exception400.class, () -> paymentService.approvePayment(owner, 7L, dto));
        verify(productRepository, never()).decreaseStock(any(), anyInt());
        verify(gatewayResolver, never()).resolve(any());
    }

    // 재고 1개(상품 5번, 2개)를 확보하고 20,000원 승인을 요청하는 결제
    private PaymentRequest.CreateDTO approvable() {
        Product product = product(10_000L);
        when(product.getId()).thenReturn(5L);
        when(cartRepository.findById(7L)).thenReturn(Optional.of(new Cart(owner)));
        CartItem item = CartItem.builder().product(product).quantity(2).build();
        when(cartItemRepository.findByCartId(7L)).thenReturn(List.of(item));
        when(productRepository.decreaseStock(5L, 2)).thenReturn(1);
        when(gatewayResolver.resolve(PaymentMethod.TOSS_PAY)).thenReturn(gateway);

        PaymentRequest.CreateDTO dto = new PaymentRequest.CreateDTO();
        dto.setMethod(PaymentMethod.TOSS_PAY);
        dto.setAmount(20_000L);
        dto.setPaymentKey("pk");
        return dto;
    }

    @Test
    void 결제사_승인이_실패하면_확보한_재고를_되돌린다() {
        PaymentRequest.CreateDTO dto = approvable();
        when(gateway.approve(dto)).thenReturn(PaymentResult.fail("REJECT", "한도 초과"));

        assertThrows(Exception400.class, () -> paymentService.approvePayment(owner, 7L, dto));
        verify(productRepository).increaseStock(5L, 2);
        verify(orderService, never()).createOrder(any());
        verify(gateway, never()).refund(any());
    }

    @Test
    void 승인_응답을_못_받으면_빠져나갔을_수_있는_돈을_취소한다() {
        PaymentRequest.CreateDTO dto = approvable();
        PaymentResult unknown = PaymentResult.fail("TOSS_ERROR", "timeout");
        unknown.setUnknown(true);
        when(gateway.approve(dto)).thenReturn(unknown);
        when(gateway.refund(any())).thenReturn(PaymentResult.ok("pk"));

        assertThrows(Exception500.class, () -> paymentService.approvePayment(owner, 7L, dto));
        verify(gateway).refund(any());
        verify(productRepository).increaseStock(5L, 2);
        verify(orderService, never()).createOrder(any());
    }

    @Test
    void 승인_후_주문_저장이_실패하면_결제를_전액_취소하고_재고를_되돌린다() {
        PaymentRequest.CreateDTO dto = approvable();
        when(gateway.approve(dto)).thenReturn(PaymentResult.ok("pk"));
        when(orderService.createOrder(1L)).thenThrow(new RuntimeException("DB 연결 끊김"));
        when(gateway.refund(any())).thenReturn(PaymentResult.ok("pk"));

        Exception500 e = assertThrows(Exception500.class, () -> paymentService.approvePayment(owner, 7L, dto));

        ArgumentCaptor<PaymentRequest.RefundDTO> cancel = ArgumentCaptor.forClass(PaymentRequest.RefundDTO.class);
        verify(gateway).refund(cancel.capture());
        assertEquals("pk", cancel.getValue().getPaymentKey());
        assertEquals(20_000L, cancel.getValue().getAmount());
        verify(productRepository).increaseStock(5L, 2);
        assertTrue(e.getMessage().contains("결제를 취소했어요"));
    }

    @Test
    void 자동_취소까지_실패하면_고객센터_안내를_보여준다() {
        PaymentRequest.CreateDTO dto = approvable();
        when(gateway.approve(dto)).thenReturn(PaymentResult.ok("pk"));
        when(orderService.createOrder(1L)).thenThrow(new RuntimeException("DB 연결 끊김"));
        when(gateway.refund(any())).thenReturn(PaymentResult.fail("TOSS_ERROR", "timeout"));

        Exception500 e = assertThrows(Exception500.class, () -> paymentService.approvePayment(owner, 7L, dto));
        assertTrue(e.getMessage().contains("고객센터"));
        verify(productRepository).increaseStock(5L, 2);
    }
}
