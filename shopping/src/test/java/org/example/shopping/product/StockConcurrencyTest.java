package org.example.shopping.product;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

// 실제 DB(H2)에 여러 스레드가 동시에 재고 차감을 보내, 조건부 UPDATE 가 재고보다 많이 팔지 않는지 확인한다.
// 결제 승인 전 재고 확보(PaymentService.reserveStock)가 쓰는 쿼리와 같은 것
@SpringBootTest
@ActiveProfiles("test")
class StockConcurrencyTest {

    static final long PRODUCT_ID = 1L;
    static final int STOCK = 3;
    static final int BUYERS = 20;

    @Autowired ProductRepository productRepository;
    @Autowired TransactionTemplate tx;
    @Autowired JdbcTemplate jdbc;

    int originalStock;
    int originalMinus;

    @BeforeEach
    void setStock() {
        originalStock = stock();
        originalMinus = jdbc.queryForObject("SELECT minus_quantity FROM product_tb WHERE id = ?", Integer.class, PRODUCT_ID);
        jdbc.update("UPDATE product_tb SET stock_quantity = ? WHERE id = ?", STOCK, PRODUCT_ID);
    }

    @AfterEach
    void restoreStock() {
        jdbc.update("UPDATE product_tb SET stock_quantity = ?, minus_quantity = ? WHERE id = ?",
                originalStock, originalMinus, PRODUCT_ID);
    }

    @Test
    void 재고_3개에_20명이_동시에_사면_3명만_성공하고_재고는_0() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(BUYERS);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < BUYERS; i++) {
            results.add(pool.submit(() -> {
                start.await(); // 모든 스레드가 준비된 뒤 한꺼번에 출발
                return tx.execute(status -> productRepository.decreaseStock(PRODUCT_ID, 1));
            }));
        }
        start.countDown();

        int success = 0;
        for (Future<Integer> r : results) {
            success += r.get(10, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertEquals(STOCK, success);
        assertEquals(0, stock());
    }

    private int stock() {
        return jdbc.queryForObject("SELECT stock_quantity FROM product_tb WHERE id = ?", Integer.class, PRODUCT_ID);
    }
}
