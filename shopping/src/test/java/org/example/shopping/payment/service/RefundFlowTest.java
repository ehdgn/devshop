package org.example.shopping.payment.service;

import jakarta.persistence.EntityManagerFactory;
import org.example.shopping._core.errors.exception.Exception400;
import org.example.shopping._core.errors.exception.Exception502;
import org.example.shopping.cart.CartRequest;
import org.example.shopping.cart.CartService;
import org.example.shopping.order.OrderService;
import org.example.shopping.payment.dto.PaymentRequest;
import org.example.shopping.payment.paymentEnum.PaymentMethod;
import org.example.shopping.payment.service.gateway.PaymentResult;
import org.example.shopping.payment.service.gateway.TossPayGateway;
import org.example.shopping.users.MailService;
import org.example.shopping.users.User;
import org.example.shopping.users.user.UserRepository;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

// 실제 DB(H2)로 주문을 만들고, 결제사 호출 사이에 끼어드는 요청까지 확인한다
@SpringBootTest
@ActiveProfiles("test")
@DirtiesContext
class RefundFlowTest {

    @Autowired PaymentService paymentService;
    @Autowired OrderService orderService;
    @Autowired CartService cartService;
    @Autowired UserRepository userRepository;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManagerFactory emf;
    @MockitoBean MailService mailService;
    @MockitoBean TossPayGateway toss;

    User buyer;
    long orderId;
    List<Long> itemIds;

    @BeforeEach
    void 상품_두_개를_산다() {
        buyer = userRepository.findByUsername("user03").orElseThrow();
        when(toss.approve(any())).thenReturn(PaymentResult.ok("pk"));
        order();
    }

    private void order() {
        for (long productId : new long[]{1L, 2L}) {
            CartRequest.AddDTO add = new CartRequest.AddDTO();
            add.setProductId(productId);
            add.setQuantity(1);
            cartService.addCartItem(buyer.getId(), add);
        }
        PaymentRequest.CreateDTO dto = new PaymentRequest.CreateDTO();
        dto.setMethod(PaymentMethod.TOSS_PAY);
        dto.setPaymentKey("pk-" + UUID.randomUUID());
        dto.setOrderId("order-" + UUID.randomUUID());
        dto.setAmount(paymentService.getCartInfo(3L, buyer.getId()).getTotalAmount());
        paymentService.approvePayment(buyer, 3L, dto);
        orderId = jdbc.queryForObject("SELECT MAX(order_id) FROM order_item_tb", Long.class);
        itemIds = jdbc.queryForList("SELECT id FROM order_item_tb WHERE order_id = ? ORDER BY id", Long.class, orderId);
    }

    private void refund(long itemId) {
        paymentService.refund(itemId, buyer.getId(), new PaymentRequest.RefundDTO());
    }

    private String status(long itemId) {
        return jdbc.queryForObject("SELECT status FROM order_item_tb WHERE id = ?", String.class, itemId);
    }

    @Test
    void 결제사를_기다리는_동안_같은_상품은_환불도_구매확정도_되지_않는다() {
        long item = itemIds.get(0);
        when(toss.refund(any())).thenAnswer(inv -> {
            assertFalse(TransactionSynchronizationManager.isActualTransactionActive(), "결제사 호출은 트랜잭션 밖이어야 한다");
            assertEquals("REFUNDING", status(item));
            assertThrows(Exception400.class, () -> refund(item));
            assertThrows(Exception400.class, () -> paymentService.confirmPurchase(item, buyer.getId()));
            return PaymentResult.ok("pk");
        });

        refund(item);

        verify(toss, times(1)).refund(any());
        assertEquals("REFUNDED", status(item));
    }

    @Test
    void 결제사가_거절하면_다시_환불할_수_있고_결과를_모르면_막아_둔다() {
        long item = itemIds.get(0);
        PaymentResult unknown = PaymentResult.fail("TOSS_REFUND_ERROR", "timeout");
        unknown.setUnknown(true);
        when(toss.refund(any())).thenReturn(PaymentResult.fail("REJECT", "거절"), unknown);

        assertThrows(Exception502.class, () -> refund(item));
        assertEquals("PAID", status(item));

        assertThrows(Exception502.class, () -> refund(item));
        assertEquals("REFUNDING", status(item));
        assertThrows(Exception400.class, () -> refund(item));
    }

    @Test
    void 한_결제의_두_상품을_동시에_환불해도_환불액이_모두_더해진다() throws Exception {
        CyclicBarrier bothWaiting = new CyclicBarrier(2); // 둘 다 결제사 응답까지 온 뒤 함께 결과를 저장하게 한다
        when(toss.refund(any())).thenAnswer(inv -> {
            bothWaiting.await(10, TimeUnit.SECONDS);
            return PaymentResult.ok("pk");
        });
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Future<?>> results = new ArrayList<>();
        itemIds.forEach(id -> results.add(pool.submit(() -> refund(id))));
        for (Future<?> r : results) r.get(20, TimeUnit.SECONDS);
        pool.shutdown();

        assertEquals("REFUNDED", jdbc.queryForObject("SELECT status FROM payments_tb WHERE order_id = ?", String.class, orderId));
        assertEquals(jdbc.queryForObject("SELECT amount FROM payments_tb WHERE order_id = ?", Long.class, orderId),
                jdbc.queryForObject("SELECT refunded_amount FROM payments_tb WHERE order_id = ?", Long.class, orderId));
    }

    @Test
    void 주문과_회원이_늘어도_조회_쿼리_수는_늘지_않는다() {
        Statistics stats = emf.unwrap(SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true);
        order(); // 주문 두 건 이상

        stats.clear();
        assertTrue(orderService.orderList(buyer.getId(), null).size() >= 2);
        assertEquals(2, stats.getPrepareStatementCount(), "주문 목록: 주문 1번 + 주문자 1번");

        stats.clear();
        assertTrue(userRepository.findAll().size() >= 2);
        assertEquals(1, stats.getPrepareStatementCount(), "회원 목록");
    }
}
