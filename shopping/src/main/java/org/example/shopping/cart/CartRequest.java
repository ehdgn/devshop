package org.example.shopping.cart;

import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.example.shopping._core.errors.exception.Exception400;

public class CartRequest {

    @Data
    public static class AddDTO {
        private Long productId;
        private Integer quantity;

        public void validate() {
            if (productId == null || quantity == null || quantity <= 0)
                throw new Exception400("상품은 1개 이상이어야 합니다.");
        }
    }

    @Data
    public static class UpdateOptionDTO {
        @NotNull(message = "수량을 입력해 주세요.")
        private Integer quantity;
    }

    @Data
    public static class ToggleAllChecksDTO {
        @NotNull(message = "선택 여부를 보내 주세요.")
        private Boolean isChecked;
    }
}
