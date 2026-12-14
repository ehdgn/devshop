package org.example.shopping.review;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.shopping._core.errors.exception.Exception400;
import org.example.shopping._core.errors.exception.Exception403;
import org.example.shopping._core.errors.exception.Exception404;
import org.example.shopping._core.errors.exception.Exception500;
import org.example.shopping._core.utils.FileUtil;
import org.example.shopping.orderItem.OrderItemRepository;
import org.example.shopping.orderItem.OrderItemStatus;
import org.example.shopping.product.Product;
import org.example.shopping.product.ProductRepository;
import org.example.shopping.users.User;
import org.example.shopping.users.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final ProductRepository productRepository;
    private final OrderItemRepository orderItemRepository;


    @Transactional
    public void createReview(Long productId, ReviewRequest.SaveDTO saveDTO, User sessionUser) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new Exception404("상품이 없습니다"));

        // 산 사람만, 상품마다 한 번만 쓸 수 있다 (안 그러면 아무나 별점을 몇 번이고 남길 수 있었다)
        if (!orderItemRepository.existsByOrder_User_IdAndProduct_IdAndStatusIn(
                sessionUser.getId(), productId, List.of(OrderItemStatus.PAID, OrderItemStatus.CONFIRMED))) {
            throw new Exception403("구매한 상품에만 리뷰를 쓸 수 있습니다.");
        }
        if (reviewRepository.existsByUser_IdAndProduct_Id(sessionUser.getId(), productId)) {
            throw new Exception400("이미 리뷰를 쓴 상품입니다. 내 리뷰에서 수정해 주세요.");
        }

        String reviewImageFileName = null;

        if (saveDTO.getReviewImage() != null && !saveDTO.getReviewImage().isEmpty()) {
            // 이미지가 아니면 400 으로 알려야 해서 검사는 아래 try 밖에서 한다 (try 안에서는 500 으로 바뀌었다)
            if (!FileUtil.isImageFile(saveDTO.getReviewImage())) {
                throw new Exception400("이미지 파일만 업로드 가능합니다.");
            }
            try {
                reviewImageFileName = FileUtil.saveFile(saveDTO.getReviewImage());
            } catch (java.io.IOException e) {
                log.error("리뷰 이미지 저장 실패 productId={}", productId, e);
                throw new Exception500("이미지 저장에 실패했습니다.");
            }
        }

        Review newReview = saveDTO.toEntity(sessionUser, product, reviewImageFileName);
        reviewRepository.save(newReview);
    }

    public List<ReviewResponse.ListDTO> getReviews(Long sessionUserId) {
        List<Review> reviewList = reviewRepository.findByUserIdWithProduct(sessionUserId);
        return reviewList.stream()
                .map(ReviewResponse.ListDTO::new)
                .collect(Collectors.toList());
    }


    // 특정 상품의 리뷰 조회
    public List<ReviewResponse.InProductReviewDTO> reviewInProduct(Long productId) {
        List<Review> inProductReview = reviewRepository.findByProductIdWithUserAndProduct(productId);
        return inProductReview.stream()
                .map(ReviewResponse.InProductReviewDTO::new)
                .collect(Collectors.toList());
    }

    public ReviewResponse.DetailDTO getDetailView(Long reviewId) {
        Review review = reviewRepository.findByIdWithUser(reviewId)
                .orElseThrow(() -> new Exception404("리뷰를 찾을 수 없습니다."));

        return new ReviewResponse.DetailDTO(review);
    }

    public ReviewResponse.UpdateFormDTO updateReviewView(Long reviewId, Long sessionUserId) {
        Review reviewEntity = reviewRepository.findByIdWithUser(reviewId)
                .orElseThrow(() -> new Exception404("리뷰를 찾을 수 없습니다"));

        if (!reviewEntity.isOwner(sessionUserId)) {
            throw new Exception403("본인이 작성한 리뷰만 수정할 수 있습니다.");
        }

        return new ReviewResponse.UpdateFormDTO(reviewEntity);
    }

    /**
     * 리뷰 수정로직
     */
    @Transactional
    public Review updateReview(ReviewRequest.UpdateDTO updateDTO, Long reviewId, Long sessionUserId) {
        Review reviewEntity = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new Exception404("리뷰를 찾을 수 없습니다."));

        if (!reviewEntity.isOwner(sessionUserId)) {
            throw new Exception403("본인이 작성한 리뷰만 수정할 수 있습니다.");
        }

        String oldImage = reviewEntity.getReviewImage();
        MultipartFile image = updateDTO.getReviewImage();
        if (image != null && !image.isEmpty()) {
            String savedFileName;
            try {
                savedFileName = FileUtil.saveFile(image); // 이미지가 아니면 400 예외가 그대로 나간다
            } catch (java.io.IOException e) {
                log.error("리뷰 이미지 저장 실패 reviewId={}", reviewId, e);
                throw new Exception500("이미지 저장에 실패했습니다.");
            }
            updateDTO.setProfileImageFilename(savedFileName);
        }

        reviewEntity.update(updateDTO);
        // 사진을 바꿨으면 예전 파일은 지운다 (안 지우면 업로드 폴더에 계속 쌓인다)
        if (oldImage != null && !oldImage.equals(reviewEntity.getReviewImage())) {
            deleteImageQuietly(oldImage);
        }
        return reviewEntity;
    }

    /**
     * 리뷰 삭제
     */
    @Transactional
    public void deleteReview(Long reviewId, Long sessionUserId) {
        Review reviewEntity = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new Exception404("삭제할 리뷰를 찾을 수 없습니다."));

        if (!reviewEntity.isOwner(sessionUserId)) {
            throw new Exception403("본인이 작성한 리뷰만 삭제할 수 있습니다.");
        }

        reviewRepository.deleteById(reviewId);
        deleteImageQuietly(reviewEntity.getReviewImage());
    }

    // 파일 정리는 실패해도 리뷰 처리 자체를 막지 않는다
    private void deleteImageQuietly(String filename) {
        if (filename == null || filename.isEmpty()) {
            return;
        }
        try {
            FileUtil.deleteFile(filename);
        } catch (Exception e) {
            log.error("리뷰 이미지 파일 삭제 실패: {}", filename, e);
        }
    }

    @Transactional
    public Review deleteReviewImage(Long reviewId, Long sessionUserId) {
        Review reviewEntity = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new Exception404("리뷰를 찾을 수 없습니다."));

        if (!reviewEntity.isOwner(sessionUserId)) {
            throw new Exception403("본인이 작성한 리뷰만 삭제할 수 있습니다.");
        }

        String reviewImage = reviewEntity.getReviewImage();
        if (reviewImage != null && !reviewImage.isEmpty()) {
            try {
                FileUtil.deleteFile(reviewImage);
            } catch (Exception e) {
                log.error("리뷰 이미지 삭제 실패: {}", reviewImage, e);
                throw new Exception500("리뷰 이미지 삭제 실패");
            }
        }

        // 객체 상태값 변경 (트랜잭션 끝나는 시점 / 더티 체킹)
        reviewEntity.setReviewImage(null);
        return reviewEntity;

    }


    public ReviewResponse.RatingStatisticsDTO findByGetRating(Long productId) {
        productRepository.findById(productId)
                .orElseThrow(() -> new Exception404("상품을 찾을 수 없어요"));

        // 별점별 개수를 한 번의 쿼리로 센다 (전에는 전체 1번 + 별점마다 1번씩 6번)
        long[] counts = new long[6];
        for (Object[] row : reviewRepository.countGroupByRating(productId)) {
            int rating = ((Number) row[0]).intValue();
            if (rating >= 1 && rating <= 5) {
                counts[rating] = ((Number) row[1]).longValue();
            }
        }
        long totalReviews = counts[1] + counts[2] + counts[3] + counts[4] + counts[5];

        if (totalReviews == 0) {
            return new ReviewResponse.RatingStatisticsDTO(0L, 0L, 0L, 0L, 0L);
        }

        long[] p = new long[6];
        for (int i = 1; i <= 5; i++) {
            p[i] = Math.round((double) counts[i] / totalReviews * 100);
        }

        return new ReviewResponse.RatingStatisticsDTO(p[1], p[2], p[3], p[4], p[5]);
    }
}