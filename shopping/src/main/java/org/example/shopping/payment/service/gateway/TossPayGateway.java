package org.example.shopping.payment.service.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.shopping.payment.dto.PaymentRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

import java.net.ConnectException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;


@Component
@RequiredArgsConstructor
@Slf4j
public class TossPayGateway implements PaymentGateway {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final RestTemplate restTemplate;

    @Value("${payment.toss.secret-key}")
    private String secretKey;

    @Value("${payment.toss.base-url}")
    private String baseUrl;

    @Override
    public PaymentResult approve(PaymentRequest.CreateDTO createDTO) {
        try{
            String url = baseUrl + "/v1/payments/confirm";
            String auth = Base64.getEncoder()
                    .encodeToString((secretKey + ":").getBytes(StandardCharsets.UTF_8));

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("Authorization", "Basic " + auth);

            Map<String, Object> body = Map.of(
                    "paymentKey", createDTO.getPaymentKey(),
                    "orderId", createDTO.getOrderId(),
                    "amount", createDTO.getAmount()
            );

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);
            restTemplate.postForObject(url, entity, String.class);
            log.info("[TossPay] 승인 완료 orderId={}", createDTO.getOrderId()); // 응답 원문에는 결제 정보가 있어 남기지 않는다

            return PaymentResult.ok(createDTO.getPaymentKey());

        } catch (Exception e){
            log.error("[TossPay] ERROR", e);
            return failure(e, "TOSS_ERROR");
        }
    }

    // 예외 메시지에는 결제사 주소와 응답 원문이 들어 있어 화면에 내보내지 않는다.
    // 토스가 돌려준 오류 응답이면 그 안의 code·message(사용자용 문구)만 쓴다.
    private PaymentResult failure(Exception e, String defaultCode) {
        if (e instanceof RestClientResponseException ex) {
            try {
                Map<?, ?> body = JSON.readValue(ex.getResponseBodyAsString(StandardCharsets.UTF_8), Map.class);
                if (body != null && body.get("message") != null) {
                    return PaymentResult.fail(String.valueOf(body.get("code")), String.valueOf(body.get("message")));
                }
            } catch (Exception parseError) {
                log.warn("[TossPay] 오류 응답이 JSON 이 아니라 기본 문구를 쓴다", parseError);
            }
        }
        PaymentResult result = PaymentResult.fail(defaultCode, "결제사와 통신하지 못했어요. 잠시 후 다시 시도해 주세요.");
        // 연결조차 안 된 경우만 확실한 실패다
        result.setUnknown(!(e.getCause() instanceof ConnectException));
        return result;
    }

    @Override
    public PaymentResult refund(PaymentRequest.RefundDTO refundDTO) {
        try {
            String url = baseUrl + "/v1/payments/" + refundDTO.getPaymentKey() + "/cancel";
            String auth = Base64.getEncoder()
                    .encodeToString((secretKey + ":").getBytes(StandardCharsets.UTF_8));

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("Authorization", "Basic " + auth);
            headers.set("Content-Type", "application/json");

            Map<String, Object> body = Map.of(
                    "paymentKey", refundDTO.getPaymentKey(),
                    "cancelReason" ,  refundDTO.getReason(),
                    "cancelAmount", refundDTO.getAmount()
            );

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);
            restTemplate.postForObject(url, entity, String.class);
            log.info("[TossPay] 취소 완료 amount={}", refundDTO.getAmount());

            return PaymentResult.ok(refundDTO.getPaymentKey());

        } catch (Exception e) {
            log.error("[TossPay] Refund ERROR", e);
            return failure(e, "TOSS_REFUND_ERROR");

        }
    }
}
