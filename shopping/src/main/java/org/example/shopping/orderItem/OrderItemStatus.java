package org.example.shopping.orderItem;

/**
 * 주문 상품 상태
 *
 *      PAID => (구매확정) => CONFIRMED
 *      PAID => (환불 요청) => REFUNDING => (결제사 취소 완료) => REFUNDED
 *                                       => (결제사 취소 실패) => PAID
 */
public enum OrderItemStatus {
    PAID,
    CONFIRMED,
    REFUNDING,
    REFUNDED
}
