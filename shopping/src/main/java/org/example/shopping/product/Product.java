package org.example.shopping.product;

import org.example.shopping._core.utils.HtmlSanitizer;
import jakarta.persistence.*;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.example.shopping.category.Category;
import org.example.shopping.product.productEnum.ProductStatus;
import org.example.shopping.users.owner.Owner;
import org.hibernate.annotations.CreationTimestamp;

import java.sql.Timestamp;

@Entity
@Table(name = "product_tb")
@Data
@NoArgsConstructor
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id")
    private Owner owner;

    private String productName;
    private String productCode;
    private Long price;
    private int stockQuantity;

    private int minusQuantity;

    @Column(columnDefinition = "TEXT")
    private String thumbnailUrl;

    @Lob
    @Column(columnDefinition = "LONGTEXT")
    private String description;


    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProductStatus status;

    // N : 1
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;

    @CreationTimestamp
    private Timestamp createdAt;

    @Builder
    public Product(Long id, Owner owner, String productName, String productCode, Long price, int stockQuantity, int minusQuantity, String thumbnailUrl, String description, ProductStatus status, Category category, Timestamp createdAt) {
        this.id = id;
        this.owner = owner;
        this.productName = productName;
        this.productCode = productCode;
        this.price = price;
        this.stockQuantity = stockQuantity;
        this.minusQuantity = minusQuantity;
        this.thumbnailUrl = thumbnailUrl;
        this.description = HtmlSanitizer.clean(description);
        this.status = status;
        this.category = category;
        this.createdAt = createdAt;
    }

    // 상품 수정
    public void update(ProductRequest.UpdateDTO dto, Category category) {
        this.productName = dto.getProductName();
        this.price = dto.getPrice();
        // 재고는 여기서 바꾸지 않는다 (ProductRepository.adjustStock)
        this.description = HtmlSanitizer.clean(dto.getDescription());
        this.category = category;
        this.status = dto.getStatus();


        // 썸네일 URL이 있는 경우에만 업데이트
        if (dto.getThumbnailUrl() != null && !dto.getThumbnailUrl().isEmpty()) {
            this.thumbnailUrl = dto.getThumbnailUrl();
        }


        // 재고가 0 이하면 자동으로 품절 상태로 변경
        if (this.stockQuantity <= 0) {
            this.status = ProductStatus.SOLD_OUT;
        }
    }

    // 상태 변경
    public void updateStatus(ProductStatus status) {
        this.status = status;
    }


    public boolean isOwner(Long sessionUserId) {
        return this.owner.getUser().getId().equals(sessionUserId);
    }

    // 손님에게 보여도 되는 상품: 승인된 입점사가 판매중지하지 않은 상품 (품절은 보이되 살 수 없다)
    public boolean isVisibleToBuyers() {
        return this.status != ProductStatus.INACTIVE && this.owner.isAPPROVED();
    }

    // 다 팔려도 저장된 상태는 판매중으로 남는다(환불되면 다시 팔 수 있게). 재고까지 보고 품절인지 정한다
    public ProductStatus getDisplayStatus() {
        return this.status == ProductStatus.ACTIVE && this.stockQuantity <= 0 ? ProductStatus.SOLD_OUT : this.status;
    }

    // 지금 살 수 있는 상품
    public boolean isPurchasable() {
        return getDisplayStatus() == ProductStatus.ACTIVE && this.owner.isAPPROVED();
    }
}