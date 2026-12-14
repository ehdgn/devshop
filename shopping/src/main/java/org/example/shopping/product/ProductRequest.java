package org.example.shopping.product;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.example.shopping._core.errors.exception.Exception400;
import org.example.shopping.category.Category;
import org.example.shopping.product.productEnum.ProductStatus;
import org.example.shopping.users.owner.Owner;

public class ProductRequest {

    // 상품 등록
    @Data
    public static class SaveDTO {
        @NotNull(message = "카테고리를 선택해 주세요.")
        private Long categoryId;
        @NotBlank(message = "상품명은 필수입니다.")
        private String productName;
        @NotBlank(message = "상품 코드는 필수입니다.")
        private String productCode;
        @NotNull(message = "가격은 필수입니다.")
        @Min(value = 1, message = "가격은 0보다 커야 합니다.")
        private Long price;
        @Min(value = 0, message = "재고는 0보다 작을 수 없습니다.")
        private int stockQuantity;
        private String description;

        public Product toEntity(Category category, String savedFileName, Owner owner) {
            return Product.builder()
                    .category(category)
                    .owner(owner)
                    .productName(productName)
                    .productCode(owner.getId() + "-" + category.getId() + "-" + productCode)
                    .price(price)
                    .stockQuantity(stockQuantity)
                    .description(description)
                    .thumbnailUrl(savedFileName)
                    .status(ProductStatus.ACTIVE)
                    .build();
        }
    }

    // 상품 수정
    @Data
    public static class UpdateDTO {
        @NotNull(message = "카테고리를 선택해 주세요.")
        private Long categoryId;
        @NotBlank(message = "상품명은 필수입니다.")
        private String productName;
        private String productCode;
        @NotNull(message = "가격은 필수입니다.")
        @Min(value = 1, message = "가격은 0보다 커야 합니다.")
        private Long price;
        @NotNull(message = "재고는 필수입니다.")
        @Min(value = 0, message = "재고는 0보다 작을 수 없습니다.")
        private Integer stockQuantity;
        // 수정 화면을 열었을 때의 재고: 그사이 팔린 수량을 덮어쓰지 않도록 바뀐 만큼만 더하고 뺀다
        @NotNull(message = "수정 화면을 다시 열어 주세요.")
        @Min(value = 0, message = "수정 화면을 다시 열어 주세요.")
        private Integer originalStock;
        private String description;
        private String thumbnailUrl;  // 새로 업로드된 썸네일 또는 기존 썸네일
        private String existingThumbnail;  // 폼에서 전달받은 기존 썸네일
        @NotNull(message = "상품 상태는 필수입니다.")
        private ProductStatus status;
    }

    // 재고 수정
    @Data
    public static class UpdateStockDTO {
        private int stockQuantity;

        public void validate() {
            if (stockQuantity < 0) {
                throw new Exception400("재고는 0보다 작을 수 없습니다.");
            }
        }
    }

    // 상태 변경
    @Data
    public static class UpdateStatusDTO {
        private ProductStatus status;

        public void validate() {
            if (status == null) {
                throw new Exception400("상품 상태는 필수입니다.");
            }
        }
    }
}