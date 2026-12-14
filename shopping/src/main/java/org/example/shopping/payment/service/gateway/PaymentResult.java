package org.example.shopping.payment.service.gateway;

import lombok.Builder;
import lombok.Data;

@Builder
@Data
public class PaymentResult {
    private boolean success;
    private String paymentKey;
    private String failureCode;
    private String failureMessage;
    // 응답을 받지 못해 결제사에서 처리됐는지 알 수 없음 (시간 초과 등). 실패로 보고 다시 요청하면 두 번 처리될 수 있다
    private boolean unknown;

    public static PaymentResult ok(String paymentKey){
        return PaymentResult.builder()
                .success(true)
                .paymentKey(paymentKey)
                .build();
    }

    public static PaymentResult fail(String failureCode, String failureMessage) {
        return PaymentResult.builder()
                .success(false)
                .failureCode(failureCode)
                .failureMessage(failureMessage)
                .build();
    }

}
