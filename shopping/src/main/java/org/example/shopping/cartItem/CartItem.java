package org.example.shopping.cartItem;

import jakarta.persistence.*;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.example.shopping._core.errors.exception.Exception400;
import org.example.shopping.cart.Cart;
import org.example.shopping.product.Product;

@Data
@NoArgsConstructor
@Table(name = "cart_item_tb")
@Entity
public class CartItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cart_id")
    private Cart cart;

    @ManyToOne
    private Product product;

    private Boolean isChecked;

    private Integer quantity;

    @Builder
    public CartItem(Cart cart ,Product product, Integer quantity) {
        this.cart = cart;
        this.product = product;
        this.quantity = quantity;
        this.isChecked = true;
    }

    public boolean isItemChecked() {
        return this.isChecked;
    }

    public void toggleItem() {
        this.isChecked = !this.isChecked;
    }

    // 바꿀 값을 먼저 검사한다 (전에는 값을 넣은 뒤 그 값을 두 번 더해 검사했다)
    public void updateQuantity(Integer quantity) {
        if (quantity == null || quantity <= 0) {
            throw new Exception400("상품은 1개 이상이어야 합니다.");
        }
        this.quantity = quantity;
    }

    // 저장하지 않고 지금 가격으로 계산한다: 담아 둔 뒤 판매자가 가격을 바꾸면 결제액과 주문 상품 금액(환불액)이 달라졌다
    public Long getTotalPrice() {
        return this.quantity * this.product.getPrice();
    }
}
