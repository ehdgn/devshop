package org.example.shopping.cartItem;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;


public interface CartItemRepository extends JpaRepository<CartItem, Long> {
   List<CartItem> findByCartId(Long cartId);

   // 헤더 장바구니 배지용: 담긴 상품 줄 수 (같은 상품 여러 개는 1)
   long countByCart_User_Id(Long userId);
}
