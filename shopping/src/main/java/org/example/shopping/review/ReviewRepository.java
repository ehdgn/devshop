package org.example.shopping.review;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ReviewRepository extends JpaRepository<Review, Long> {


    // 리뷰 작성자 포함 리스트 조회
    @Query("SELECT r FROM Review r JOIN FETCH r.user u LEFT JOIN FETCH u.role ORDER BY r.createdAt DESC")
    List<Review> findAllWithUserOrderByCreatedAtDesc();

    @Query("SELECT r FROM Review r JOIN FETCH r.user u LEFT JOIN FETCH u.role WHERE r.id = :id")
    Optional<Review> findByIdWithUser(@Param("id") Long id);

    @Query("SELECT r FROM Review r " +
            "JOIN FETCH r.user u LEFT JOIN FETCH u.role " +
            "JOIN FETCH r.product " +
            "WHERE r.product.id = :productId")
    List<Review> findByProductIdWithUserAndProduct(@Param("productId") Long productId);


    @Query("SELECT r FROM Review r " +
            "JOIN FETCH r.product " + // 상품 정보도 한 번에 가져옴
            "WHERE r.user.id = :userId " +
            "ORDER BY r.createdAt DESC")
    List<Review> findByUserIdWithProduct(@Param("userId") Long userId);

    @Query("SELECT count(r) from Review r where  r.product.id = :productId")
    long countReviewByProductId(@Param("productId") Long productId);

    @Query("SELECT r.rating, COUNT(r) FROM Review r WHERE r.product.id = :productId GROUP BY r.rating")
    List<Object[]> countGroupByRating(@Param("productId") Long productId);

    boolean existsByUser_IdAndProduct_Id(Long userId, Long productId);
}
