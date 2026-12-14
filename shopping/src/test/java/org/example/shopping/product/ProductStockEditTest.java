package org.example.shopping.product;

import org.example.shopping._core.errors.exception.Exception400;
import org.example.shopping.product.productEnum.ProductStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

// 판매자가 수정 화면을 열어 둔 사이에 상품이 팔린 경우 (데모 데이터: 상품 1번은 판매자 user id 2 의 것)
@SpringBootTest
@ActiveProfiles("test")
@Transactional // 끝나면 되돌린다
class ProductStockEditTest {

    static final long PRODUCT_ID = 1L;
    static final long SELLER_ID = 2L;

    @Autowired ProductRepository productRepository;
    @Autowired ProductService productService;
    @Autowired JdbcTemplate jdbc;

    @Test
    void 수정하는_사이에_팔린_수량을_덮어쓰지_않는다() {
        int opened = stock();
        productRepository.decreaseStock(PRODUCT_ID, 3);

        productService.updateById(PRODUCT_ID, SELLER_ID, form(opened, opened), null); // 재고는 건드리지 않고 저장

        assertEquals(opened - 3, stock());
        assertEquals("새 이름", productRepository.findById(PRODUCT_ID).orElseThrow().getProductName());
    }

    @Test
    void 재고를_바꾸면_바뀐_만큼만_반영한다() {
        int opened = stock();
        productRepository.decreaseStock(PRODUCT_ID, 3);

        productService.updateById(PRODUCT_ID, SELLER_ID, form(opened, opened + 10), null);

        assertEquals(opened - 3 + 10, stock());
    }

    @Test
    void 남은_재고보다_많이_줄일_수_없다() {
        int opened = stock();
        productRepository.decreaseStock(PRODUCT_ID, 3);

        assertThrows(Exception400.class,
                () -> productService.updateById(PRODUCT_ID, SELLER_ID, form(opened, 0), null));
        assertEquals(opened - 3, stock());
    }

    private ProductRequest.UpdateDTO form(int originalStock, int stock) {
        ProductRequest.UpdateDTO dto = new ProductRequest.UpdateDTO();
        dto.setCategoryId(1L);
        dto.setProductName("새 이름");
        dto.setPrice(1_000L);
        dto.setStatus(ProductStatus.ACTIVE);
        dto.setOriginalStock(originalStock);
        dto.setStockQuantity(stock);
        return dto;
    }

    private int stock() {
        productRepository.flush();
        return jdbc.queryForObject("SELECT stock_quantity FROM product_tb WHERE id = ?", Integer.class, PRODUCT_ID);
    }
}
