package org.example.shopping.payment.service;

import org.example.shopping._core.errors.exception.Exception400;
import org.example.shopping.cart.CartRequest;
import org.example.shopping.cart.CartService;
import org.example.shopping.payment.dto.PaymentRequest;
import org.example.shopping.payment.paymentEnum.PaymentMethod;
import org.example.shopping.product.ProductService;
import org.example.shopping.users.MailService;
import org.example.shopping.users.User;
import org.example.shopping.users.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.junit.jupiter.api.Assertions.*;

// 장바구니에 담은 뒤 상품이 바뀌는 경우 (실제 DB)
@SpringBootTest
@ActiveProfiles("test")
@DirtiesContext
class CartPriceAndStockTest {

    @Autowired PaymentService paymentService;
    @Autowired CartService cartService;
    @Autowired ProductService productService;
    @Autowired UserRepository userRepository;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean MailService mailService;

    @Test
    void 담은_뒤_가격이_바뀌면_결제액과_환불액_모두_새_가격이다() {
        User buyer = userRepository.findByUsername("user03").orElseThrow();
        add(buyer, 1L);
        jdbc.update("UPDATE product_tb SET price = 50000 WHERE id = 1");

        assertEquals("50,000", cartService.getCartByUserId(buyer.getId()).getAmount());
        pay(buyer);
        Long itemId = jdbc.queryForObject("SELECT MAX(id) FROM order_item_tb", Long.class);
        paymentService.refund(itemId, buyer.getId(), new PaymentRequest.RefundDTO());

        var payment = jdbc.queryForMap("SELECT amount, refunded_amount FROM payments_tb ORDER BY id DESC LIMIT 1");
        assertEquals(50_000L, payment.get("amount"));
        assertEquals(50_000L, payment.get("refunded_amount"));
    }

    @Test
    void 마지막_재고가_팔리면_품절이고_환불되면_다시_살_수_있다() {
        User buyer = userRepository.findByUsername("user03").orElseThrow();
        jdbc.update("UPDATE product_tb SET stock_quantity = 1 WHERE id = 3");
        add(buyer, 3L);
        pay(buyer);

        assertThrows(Exception400.class, () -> add(buyer, 3L));
        assertFalse(onSale(3L));
        Long sellerId = jdbc.queryForObject("SELECT o.user_id FROM product_tb p JOIN user_owner_tb o ON o.id = p.owner_id WHERE p.id = 3", Long.class);
        assertEquals("SOLD_OUT", productService.findById(3L, sellerId).getStatus());

        Long itemId = jdbc.queryForObject("SELECT MAX(id) FROM order_item_tb", Long.class);
        paymentService.refund(itemId, buyer.getId(), new PaymentRequest.RefundDTO());
        assertTrue(onSale(3L));
    }

    private boolean onSale(Long productId) {
        return productService.findAllForMain().stream().anyMatch(p -> p.getId().equals(productId));
    }

    private void add(User buyer, Long productId) {
        CartRequest.AddDTO dto = new CartRequest.AddDTO();
        dto.setProductId(productId);
        dto.setQuantity(1);
        cartService.addCartItem(buyer.getId(), dto);
    }

    private void pay(User buyer) {
        PaymentRequest.CreateDTO dto = new PaymentRequest.CreateDTO();
        dto.setMethod(PaymentMethod.MOCK);
        paymentService.createPayment(dto, buyer, 3L);
    }
}
