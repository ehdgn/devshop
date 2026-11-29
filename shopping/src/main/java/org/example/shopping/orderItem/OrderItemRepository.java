package org.example.shopping.orderItem;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    // 리뷰 작성 자격: 이 회원이 이 상품을 사서 환불하지 않았는지
    boolean existsByOrder_User_IdAndProduct_IdAndStatusIn(Long userId, Long productId, Collection<OrderItemStatus> statuses);
}
