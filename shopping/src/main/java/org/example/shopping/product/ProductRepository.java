package org.example.shopping.product;

import org.example.shopping.product.productEnum.ProductStatus;
import org.example.shopping.users.enums.OwnerStatus;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

    // 재고 확인과 차감을 쿼리 하나로: 동시에 결제해도 재고가 음수가 되지 않는다 (0이면 재고 부족)
    @Modifying(flushAutomatically = true)
    @Query("UPDATE Product p SET p.stockQuantity = p.stockQuantity - :quantity, " +
            "p.minusQuantity = p.minusQuantity + :quantity " +
            "WHERE p.id = :id AND p.stockQuantity >= :quantity")
    int decreaseStock(@Param("id") Long id, @Param("quantity") int quantity);

    // 환불·결제 취소로 재고를 되돌린다. 엔티티를 읽어 더하면 그사이 다른 결제의 차감을 덮어쓸 수 있어 이것도 쿼리 하나로
    @Modifying(flushAutomatically = true)
    @Query("UPDATE Product p SET p.stockQuantity = p.stockQuantity + :quantity, " +
            "p.minusQuantity = p.minusQuantity - :quantity WHERE p.id = :id")
    int increaseStock(@Param("id") Long id, @Param("quantity") int quantity);

    // 판매자의 재고 수정: 바뀐 만큼만 더하고 뺀다. 재고보다 많이 줄이려 하면 0행
    // 뒤이어 다시 읽는 상품이 최신 재고를 갖도록 영속성 컨텍스트를 비운다
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Product p SET p.stockQuantity = p.stockQuantity + :delta " +
            "WHERE p.id = :id AND p.stockQuantity + :delta >= 0")
    int adjustStock(@Param("id") Long id, @Param("delta") int delta);


    @Query("SELECT p FROM Product p JOIN FETCH p.owner o LEFT JOIN FETCH p.category WHERE o.id = :id ORDER BY p.createdAt DESC")
    List<Product> findAllWithUser(@Param("id") Long ownerId);


    // 상태별 조회
    @Query("SELECT p FROM Product p JOIN FETCH p.category WHERE p.status = :status")
    List<Product> findByStatusWithCategory(@Param("status") ProductStatus status);

    // 카테고리별 조회
    @Query("SELECT p FROM Product p JOIN FETCH p.category WHERE p.category.id = :categoryId")
    List<Product> findByCategoryIdWithCategory(@Param("categoryId") Long categoryId);

    // Owner별 상품명 검색
    @Query("SELECT p FROM Product p JOIN FETCH p.category JOIN FETCH p.owner o " +
            "WHERE o.id = :ownerId AND p.productName LIKE %:keyword% ORDER BY p.createdAt DESC")
    List<Product> searchByOwnerAndProductName(@Param("ownerId") Long ownerId, @Param("keyword") String keyword);

    // Owner별 상품명 + 상태 검색
    @Query("SELECT p FROM Product p JOIN FETCH p.category JOIN FETCH p.owner o " +
            "WHERE o.id = :ownerId AND p.productName LIKE %:keyword% AND p.status = :status ORDER BY p.createdAt DESC")
    List<Product> searchByOwnerAndProductNameAndStatus(@Param("ownerId") Long ownerId,
                                                       @Param("keyword") String keyword,
                                                       @Param("status") ProductStatus status);

    // Owner별 상품명 + 카테고리 검색
    @Query("SELECT p FROM Product p JOIN FETCH p.category JOIN FETCH p.owner o " +
            "WHERE o.id = :ownerId AND p.productName LIKE %:keyword% AND p.category.id = :categoryId ORDER BY p.createdAt DESC")
    List<Product> searchByOwnerAndProductNameAndCategory(@Param("ownerId") Long ownerId,
                                                         @Param("keyword") String keyword,
                                                         @Param("categoryId") Long categoryId);

    // 손님에게 보이는 카테고리 상품: 승인된 입점사의 판매중 상품만, 카드에 쓰는 카테고리·입점사를 한 번에 가져온다
    @Query("SELECT p FROM Product p JOIN FETCH p.category c JOIN FETCH p.owner o " +
            "WHERE p.status = :status AND c.id = :categoryId AND o.status = :ownerStatus ORDER BY p.createdAt DESC")
    List<Product> findOnSaleByCategory(@Param("status") ProductStatus status,
                                       @Param("categoryId") Long categoryId,
                                       @Param("ownerStatus") OwnerStatus ownerStatus);

    long countByOwnerId(Long ownerId);

    // 입점사별 상품 수를 한 번에 센다 (입점사마다 count 쿼리를 따로 날리지 않게)
    @Query("SELECT p.owner.id, COUNT(p) FROM Product p GROUP BY p.owner.id")
    List<Object[]> countGroupByOwner();

    // 입점사는 상품이 여러 개라 목록으로 받는다 (Optional 이면 2개 이상일 때 오류)
    @EntityGraph(attributePaths = {"category", "owner"})
    List<Product> findByOwnerId(Long ownerId);

    @Query("SELECT p FROM Product p JOIN FETCH p.owner LEFT JOIN FETCH p.category WHERE p.status = :status AND p.owner.id = :id")
    List<Product> findByStatusWithUser(@Param("status") ProductStatus status, @Param("id") Long ownerId);


    // 손님에게 보이는 전체 상품: 승인된 입점사의 판매중 상품만 (정지·승인 대기 입점사 상품은 숨긴다)
    // 등록 시각이 같으면 id 순: 개수를 제한해도 홈과 같은 상품이 나오게 순서를 고정한다
    @Query("SELECT p FROM Product p JOIN FETCH p.category JOIN FETCH p.owner o " +
            "WHERE p.status = :status AND o.status = :ownerStatus ORDER BY p.createdAt DESC, p.id")
    List<Product> findOnSale(@Param("status") ProductStatus status, @Param("ownerStatus") OwnerStatus ownerStatus, Limit limit);



    // ==================== ADMIN 쿼리 ====================

    /**
     * 관리자 - 전체 상품 조회 (카테고리, Owner 포함)
     */
    @Query("SELECT p FROM Product p " +
            "JOIN FETCH p.category " +
            "JOIN FETCH p.owner o " +
            "JOIN FETCH o.user u LEFT JOIN FETCH u.role " +
            "ORDER BY p.createdAt DESC")
    List<Product> findAllWithCategoryAndOwner();


    // 관리자 - 상품명 검색 (카테고리, Owner 포함)

    @Query("SELECT p FROM Product p " +
            "JOIN FETCH p.category " +
            "JOIN FETCH p.owner o " +
            "JOIN FETCH o.user u LEFT JOIN FETCH u.role " +
            "WHERE p.productName LIKE %:keyword% " +
            "ORDER BY p.createdAt DESC")
    List<Product> searchByProductNameWithCategoryAndOwner(@Param("keyword") String keyword);


     // 관리자 - 상품 단건 조회 (카테고리, Owner 포함)

    @Query("SELECT p FROM Product p " +
            "JOIN FETCH p.category " +
            "JOIN FETCH p.owner o " +
            "JOIN FETCH o.user u LEFT JOIN FETCH u.role " +
            "WHERE p.id = :id")
    Optional<Product> findByIdWithCategoryAndOwner(@Param("id") Long id);
}


