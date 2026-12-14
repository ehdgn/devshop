package org.example.shopping.orderItem;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    // 상태 확인과 변경을 한 번에: 환불 두 번, 환불과 구매확정이 겹쳐도 먼저 온 하나만 1행이 된다
    // 뒤이어 다시 읽는 주문 상품이 바뀐 상태를 갖도록 영속성 컨텍스트를 비운다
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE OrderItem i SET i.status = :to WHERE i.id = :id AND i.status = org.example.shopping.orderItem.OrderItemStatus.PAID")
    int changeFromPaid(@Param("id") Long id, @Param("to") OrderItemStatus to);

    // 리뷰 작성 자격: 이 회원이 이 상품을 사서 환불하지 않았는지
    boolean existsByOrder_User_IdAndProduct_IdAndStatusIn(Long userId, Long productId, Collection<OrderItemStatus> statuses);
}
