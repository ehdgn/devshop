package org.example.shopping.cartItem;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;


public interface CartItemRepository extends JpaRepository<CartItem, Long> {
   // 결제 직전에 상품마다 입점사 상태까지 확인하므로 함께 읽는다
   @EntityGraph(attributePaths = {"product", "product.owner"})
   List<CartItem> findByCartId(Long cartId);

   // 헤더 장바구니 배지용: 담긴 상품 줄 수 (같은 상품 여러 개는 1)
   long countByCart_User_Id(Long userId);
}
