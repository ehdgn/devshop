package org.example.shopping.product;

import lombok.Data;
import org.example.shopping._core.utils.MoneyUtils;
import org.example.shopping._core.utils.MyDateUtil;
import org.example.shopping.product.productEnum.ProductStatus;

public class ProductResponse {

    // 이미지 경로 처리 공통 메서드
    private static String getImagePath(String thumbnailUrl) {
        if (thumbnailUrl == null || thumbnailUrl.isEmpty()) {
            return "/img/no-image.png";
        }

        if (thumbnailUrl.startsWith("http://") || thumbnailUrl.startsWith("https://") || thumbnailUrl.startsWith("/img/")) {
            return thumbnailUrl;
        }

        return "/images/" + thumbnailUrl;
    }

    private static String statusLabel(ProductStatus status) {
        return switch (status) {
            case ACTIVE -> "판매중";
            case INACTIVE -> "판매 중지";
            case SOLD_OUT -> "품절";
        };
    }

    @Data
    public static class MainCardDTO {
        private Long id;
        private String name;
        private String thumbnailUrl;
        private String price;
        private String ownerName;
        private Long categoryId;
        private String categoryName;

        public MainCardDTO(Product product) {
            this.id = product.getId();
            this.name = product.getProductName();
            this.thumbnailUrl = getImagePath(product.getThumbnailUrl());
            this.price = MoneyUtils.format(product.getPrice());
            this.ownerName = product.getOwner().getName();


            if (product.getCategory() != null) {
                this.categoryId = product.getCategory().getId();
                this.categoryName = product.getCategory().getCategoryName();
            }
        }
    }

    @Data
    public static class UserDetailDTO {
        private Long id;
        private String name;
        private String thumbnailUrl;
        private long price;
        private String priceText; // 화면 표시용 (118,000)
        private String description;
        private Long categoryId;
        private String categoryName;
        private String ownerName;
        private int stockQuantity;
        private boolean soldOut;

        public UserDetailDTO(Product product) {
            this.id = product.getId();
            this.name = product.getProductName();
            this.thumbnailUrl = getImagePath(product.getThumbnailUrl());
            this.price = product.getPrice().intValue();
            this.priceText = MoneyUtils.format(product.getPrice());
            this.description = product.getDescription();
            this.categoryId = product.getCategory().getId();
            this.categoryName = product.getCategory().getCategoryName();
            this.ownerName = product.getOwner().getName();
            this.stockQuantity = product.getStockQuantity();
            this.soldOut = product.getStockQuantity() <= 0;
        }
    }

    @Data
    public static class ListDTO {
        private Long id;
        private String productName;
        private String categoryName;
        private int price;
        private int stockQuantity;
        private int minusQuantity;
        private String status;
        private String createdAt;
        private String thumbnailUrl;
        private String priceText;
        private String statusLabel;
        private boolean soldOut;

        public ListDTO(Product product) {
            this.id = product.getId();
            this.productName = product.getProductName();
            this.price = product.getPrice().intValue();
            this.priceText = MoneyUtils.format(product.getPrice());
            this.status = product.getDisplayStatus().name();
            this.statusLabel = statusLabel(product.getDisplayStatus());
            this.soldOut = product.getDisplayStatus() == ProductStatus.SOLD_OUT;
            this.thumbnailUrl = getImagePath(product.getThumbnailUrl());
            this.stockQuantity = product.getStockQuantity();
            this.minusQuantity = product.getMinusQuantity();

            if (product.getCategory() != null) {
                this.categoryName = product.getCategory().getCategoryName();
            }

            if (product.getCreatedAt() != null) {
                this.createdAt = MyDateUtil.timestampFormat(product.getCreatedAt());
            }
        }
    }

    @Data
    public static class DetailDTO {
        private Long id;
        private String productName;
        private String productCode;
        private int price;
        private int stockQuantity;
        private int minusQuantity;
        private String description;
        private String thumbnailUrl;
        private String categoryName;
        private String status;
        private String createdAt;
        private String priceText;
        private String statusLabel;
        private boolean soldOut;

        public DetailDTO(Product product) {
            this.id = product.getId();
            this.productName = product.getProductName();
            this.productCode = product.getProductCode();
            this.price = product.getPrice().intValue();
            this.priceText = MoneyUtils.format(product.getPrice());
            this.statusLabel = statusLabel(product.getDisplayStatus());
            this.soldOut = product.getDisplayStatus() == ProductStatus.SOLD_OUT;
            this.stockQuantity = product.getStockQuantity();
            this.minusQuantity = product.getMinusQuantity();
            this.description = product.getDescription();
            this.thumbnailUrl = getImagePath(product.getThumbnailUrl());
            this.status = product.getDisplayStatus().name();

            if (product.getCategory() != null) {
                this.categoryName = product.getCategory().getCategoryName();
            }

            if (product.getCreatedAt() != null) {
                this.createdAt = MyDateUtil.timestampFormat(product.getCreatedAt());
            }
        }
    }

    @Data
    public static class UpdateFormDTO {
        private Long id;
        private String productName;
        private String productCode;
        private int price;
        private int stockQuantity;
        private String description;
        private String thumbnailUrl;  // 수정 폼에서는 원본 경로 필요
        private Long categoryId;
        private String status;
        private boolean active;
        private boolean soldOut;

        public UpdateFormDTO(Product product) {
            this.id = product.getId();
            this.productName = product.getProductName();
            this.productCode = product.getProductCode();
            this.price = product.getPrice().intValue();
            this.stockQuantity = product.getStockQuantity();
            this.description = product.getDescription();
            this.thumbnailUrl = product.getThumbnailUrl();
            this.status = product.getStatus().name();

            if (product.getStatus() == ProductStatus.ACTIVE) {
                this.active = true;
            }
            if (product.getStatus() == ProductStatus.SOLD_OUT) {
                this.soldOut = true;
            }

            if (product.getCategory() != null) {
                this.categoryId = product.getCategory().getId();
            }
        }


        public String getThumbnailDisplayUrl() {
            return getImagePath(this.thumbnailUrl);
        }
    }


    @Data
    public static class AdminListDTO {
        private Long id;
        private String productName;
        private String ownerName;
        private String categoryName;
        private int price;
        private int stockQuantity;
        private String status;
        private String priceText;
        private String statusLabel;
        private String thumbnailUrl;
        private int minusQuantity;

        public AdminListDTO(Product product) {
            this.id = product.getId();
            this.productName = product.getProductName();
            this.price = product.getPrice().intValue();
            this.priceText = MoneyUtils.format(product.getPrice());
            this.status = product.getDisplayStatus().name();
            this.statusLabel = statusLabel(product.getDisplayStatus());
            this.thumbnailUrl = getImagePath(product.getThumbnailUrl());
            this.stockQuantity = product.getStockQuantity();
            this.minusQuantity = product.getMinusQuantity();

            if (product.getOwner() != null) {
                this.ownerName = product.getOwner().getName();
            }

            if (product.getCategory() != null) {
                this.categoryName = product.getCategory().getCategoryName();
            }
        }
    }

    @Data
    public static class AdminDetailDTO {
        private Long id;
        private String productName;
        private String productCode;
        private int price;
        private int stockQuantity;
        private int minusQuantity;
        private String description;
        private String thumbnailUrl;
        private String ownerName;
        private String categoryName;
        private String status;
        private String createdAt;
        private String priceText;
        private String statusLabel;

        public AdminDetailDTO(Product product) {
            this.id = product.getId();
            this.productName = product.getProductName();
            this.productCode = product.getProductCode();
            this.price = product.getPrice().intValue();
            this.priceText = MoneyUtils.format(product.getPrice());
            this.statusLabel = statusLabel(product.getDisplayStatus());
            this.stockQuantity = product.getStockQuantity();
            this.minusQuantity = product.getMinusQuantity();
            this.description = product.getDescription();
            this.thumbnailUrl = getImagePath(product.getThumbnailUrl());
            this.status = product.getDisplayStatus().name();

            if (product.getOwner() != null) {
                this.ownerName = product.getOwner().getName();
            }

            if (product.getCategory() != null) {
                this.categoryName = product.getCategory().getCategoryName();
            }

            if (product.getCreatedAt() != null) {
                this.createdAt = MyDateUtil.timestampFormat(product.getCreatedAt());
            }
        }
    }
}
