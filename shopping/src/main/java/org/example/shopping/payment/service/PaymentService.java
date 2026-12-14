package org.example.shopping.payment.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.shopping._core.errors.exception.Exception400;
import org.example.shopping._core.errors.exception.Exception403;
import org.example.shopping._core.errors.exception.Exception404;
import org.example.shopping._core.errors.exception.Exception500;
import org.example.shopping._core.errors.exception.Exception502;
import org.example.shopping.cart.Cart;
import org.example.shopping.cart.CartRepository;
import org.example.shopping.cartItem.CartItem;
import org.example.shopping.cartItem.CartItemRepository;
import org.example.shopping.order.Order;
import org.example.shopping.order.OrderService;
import org.example.shopping.orderItem.OrderItem;
import org.example.shopping.orderItem.OrderItemRepository;
import org.example.shopping.orderItem.OrderItemStatus;
import org.example.shopping.payment.Payment;
import org.example.shopping.payment.PaymentRefund;
import org.example.shopping.payment.PaymentRefundRepository;
import org.example.shopping.payment.PaymentRepository;
import org.example.shopping.payment.dto.PaymentRequest;
import org.example.shopping.payment.dto.PaymentResponse;
import org.example.shopping.payment.log.History;
import org.example.shopping.payment.log.HistoryRepository;
import org.example.shopping.payment.paymentEnum.PaymentMethod;
import org.example.shopping.payment.paymentEnum.RefundStatus;
import org.example.shopping.payment.service.gateway.PaymentGateway;
import org.example.shopping.payment.service.gateway.PaymentGatewayResolver;
import org.example.shopping.payment.service.gateway.PaymentResult;
import org.example.shopping.product.Product;
import org.example.shopping.product.ProductRepository;
import org.example.shopping.users.MailService;
import org.example.shopping.users.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PaymentService {
    private final PaymentRefundRepository refundRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentGatewayResolver gatewayResolver;
    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final OrderService orderService;
    private final OrderItemRepository orderItemRepository;
    private final HistoryRepository historyRepository;
    private final ProductRepository productRepository;
    private final MailService mailService;
    private final TransactionTemplate tx;
    private final EntityManager entityManager;

    // 모의 결제는 돈 없이 주문이 완료되므로 설정으로 켠 환경(local, dev)에서만 받는다
    @Value("${payment.mock-enabled:false}")
    private boolean mockEnabled;

    public boolean isMockEnabled() {
        return mockEnabled;
    }

    // ================== 카트 정보 가져오기 ================

    public PaymentResponse.CartPaymentDTO getCartInfo(Long cartId, Long userId) {
        List<CartItem> checkItem = getChecked(cartId, userId);
        List<PaymentResponse.CartItemPaymentDTO> itemsInfo = checkItem.stream()
                .map(item -> new PaymentResponse.CartItemPaymentDTO(
                        item.getId(),
                        item.getProduct().getId(),
                        item.getProduct().getProductCode(),
                        item.getProduct().getProductName(),
                        item.getQuantity(),
                        item.getProduct().getPrice(),
                        item.getTotalPrice()
                ))
                .toList();

        return new PaymentResponse.CartPaymentDTO(cartId, itemsInfo, totalOf(checkItem));
    }

    // cartCheck 검증 편의
    private List<CartItem> getChecked(Long cartId, Long userId) {
        Cart cart = cartRepository.findById(cartId)
                .orElseThrow(() -> new Exception404("장바구니를 찾을 수 없습니다."));
        if (!cart.getUser().getId().equals(userId)) {
            throw new Exception403("본인의 장바구니만 결제할 수 있습니다.");
        }
        List<CartItem> cartItems = cartItemRepository.findByCartId(cartId);
        List<CartItem> checkItem = cartItems.stream()
                .filter(CartItem::isItemChecked)
                .toList();
        if (checkItem.isEmpty()) {
            throw new Exception400("결제할 상품을 선택해 주세요");
        }
        // 담아 둔 뒤에 판매중지·입점사 정지가 됐을 수 있어 결제 직전에 다시 확인한다
        for (CartItem item : checkItem) {
            if (!item.getProduct().isPurchasable()) {
                throw new Exception400("지금은 살 수 없는 상품이 있어요: " + item.getProduct().getProductName());
            }
        }
        return checkItem;
    }

    private long totalOf(List<CartItem> items) {
        return items.stream().mapToLong(CartItem::getTotalPrice).sum();
    }

    // ===================== 결제 후 수량 증가 감소 메서드 =====================
    private void reserveStock(List<CartItem> items) {
        for (CartItem item : items) {
            Product product = item.getProduct();
            if (productRepository.decreaseStock(product.getId(), item.getQuantity()) == 0) {
                throw new Exception400("재고가 부족합니다: " + product.getProductName());
            }
        }
    }

    // 승인 실패·주문 저장 실패 때 확보했던 재고를 되돌린다
    private void restoreStock(List<CartItem> items) {
        tx.executeWithoutResult(status -> items.forEach(item ->
                productRepository.increaseStock(item.getProduct().getId(), item.getQuantity())));
    }

    // ===================== 결제 =====================

    // 목 결제
    @Transactional
    public void createPayment(PaymentRequest.CreateDTO createDTO, User user, Long cartId) {
        if (createDTO.getMethod() != PaymentMethod.MOCK) {
            throw new Exception400("지원하지 않는 결제 방식입니다.");
        }
        if (!mockEnabled) {
            throw new Exception403("모의 결제를 사용할 수 없습니다.");
        }
        List<CartItem> checkItem = getChecked(cartId, user.getId());
        reserveStock(checkItem);
        placeOrder(user, checkItem, PaymentMethod.MOCK, "ORD-" + UUID.randomUUID(), "MOCK-" + UUID.randomUUID());
    }

    // toss 결제: 결제사 승인(HTTP)은 트랜잭션 밖에서 부른다. 안에서 부르면 응답을 기다리는 동안 재고 행 잠금이 풀리지 않는다.
    // 같은 클래스 안의 @Transactional 메서드 호출은 프록시를 거치지 않아 적용되지 않으므로 TransactionTemplate 으로 구간을 나눈다.
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public PaymentResponse.PaymentResultDTO approvePayment(User sessionUser, Long cartId, PaymentRequest.CreateDTO createDTO) {
        // 결제 방식도 브라우저가 보낸 값이다: MOCK 을 받으면 모의 결제를 꺼 둔 환경에서도 돈 없이 주문이 완료된다
        if (createDTO.getMethod() != PaymentMethod.TOSS_PAY) {
            throw new Exception400("지원하지 않는 결제 방식입니다.");
        }
        // 1) 검증과 재고 확보만 짧게 커밋한다. 재고 확보를 승인보다 먼저 하는 건 승인 후 재고가 없으면 돈만 빠져나가기 때문
        //    (상품 여러 개 중 하나라도 부족하면 이 트랜잭션이 롤백돼 앞서 뺀 재고도 돌아온다)
        List<CartItem> checkItem = tx.execute(status -> {
            List<CartItem> items = getChecked(cartId, sessionUser.getId());
            // 금액은 브라우저가 보낸 값이라 승인 전에 서버 계산값과 맞춰본다
            if (createDTO.getAmount() == null || createDTO.getAmount() != totalOf(items)) {
                throw new Exception400("결제 금액이 주문 금액과 일치하지 않습니다.");
            }
            reserveStock(items);
            return items;
        });

        // 2) 승인 (트랜잭션 밖): 실패하면 확보한 재고를 되돌린다
        PaymentGateway gateway = gatewayResolver.resolve(createDTO.getMethod());
        PaymentResult paymentResult = gateway.approve(createDTO);
        if (paymentResult.isUnknown()) {
            // 응답만 못 받았을 뿐 돈은 빠져나갔을 수 있어 취소까지 요청한다
            log.error("[결제] 승인 결과를 알 수 없음 paymentKey={}", createDTO.getPaymentKey());
            throw compensate(gateway, createDTO, checkItem);
        }
        if (!paymentResult.isSuccess()) {
            restoreStock(checkItem);
            throw new Exception400("결제 승인에 실패했습니다: " + paymentResult.getFailureMessage());
        }

        // 3) 주문 저장: 실패하면 돈만 빠져나간 상태가 되므로 결제를 취소하고 재고를 되돌린다 (보상 처리)
        Order order;
        try {
            order = tx.execute(status -> placeOrder(sessionUser, checkItem, createDTO.getMethod(),
                    createDTO.getOrderId(), createDTO.getPaymentKey()));
        } catch (RuntimeException e) {
            log.error("[결제] 승인 후 주문 저장 실패 paymentKey={}", createDTO.getPaymentKey(), e);
            throw compensate(gateway, createDTO, checkItem);
        }

        List<PaymentResponse.PaymentResultDTO.PaymentItemDTO> items = order.getOrderItems().stream()
                .map(item -> {
                    PaymentResponse.PaymentResultDTO.PaymentItemDTO dto =
                            new PaymentResponse.PaymentResultDTO.PaymentItemDTO();
                    dto.setProductName(item.getProductName());
                    dto.setProductCode(item.getProductCode());
                    dto.setTotalPrice(item.getAmount());
                    return dto;
                })
                .toList();
        PaymentResponse.PaymentResultDTO result = new PaymentResponse.PaymentResultDTO();
        result.setItems(items);
        return result;
    }

    // 승인은 됐는데 주문을 저장하지 못했을 때: 결제 전액을 취소하고 재고를 되돌린 뒤, 사용자에게 보여 줄 예외를 만든다
    private RuntimeException compensate(PaymentGateway gateway, PaymentRequest.CreateDTO createDTO, List<CartItem> checkItem) {
        PaymentRequest.RefundDTO cancel = new PaymentRequest.RefundDTO();
        cancel.setPaymentKey(createDTO.getPaymentKey());
        cancel.setAmount(createDTO.getAmount());
        cancel.setReason("주문 저장 실패로 자동 취소");
        PaymentResult cancelResult = gateway.refund(cancel);
        restoreStock(checkItem);

        if (!cancelResult.isSuccess()) {
            // shortcut: 로그로만 남긴다. 운영한다면 관리자 알림이나 결제사 조회로 맞춰 보는 작업(대사)이 필요하다
            log.error("[결제] 자동 취소 실패 paymentKey={} code={} message={}", createDTO.getPaymentKey(),
                    cancelResult.getFailureCode(), cancelResult.getFailureMessage());
            return new Exception500("주문을 저장하지 못했고 결제가 자동 취소되지 않았을 수 있어요. 고객센터로 문의해 주세요.");
        }
        return new Exception500("주문을 저장하지 못해 결제를 취소했어요. 잠시 후 다시 시도해 주세요.");
    }

    // 승인된 결제로 주문 1건 + 주문상품 N개 + 결제 1건을 만든다
    private Order placeOrder(User user, List<CartItem> checkItem, PaymentMethod method, String pgOrderId, String paymentKey) {
        Order order = orderService.createOrder(user.getId());
        for (CartItem cartItem : checkItem) {
            order.addItem(new OrderItem(order, cartItem.getProduct(), cartItem.getQuantity()));
        }

        Payment payment = Payment.builder()
                .user(order.getUser())
                .order(order)
                .pgOrderId(pgOrderId)
                .paymentKey(paymentKey)
                .amount(totalOf(checkItem))
                .method(method)
                .build();
        payment.paySuccess();
        paymentRepository.save(payment);
        order.setPayment(payment);

        orderItemRepository.saveAll(order.getOrderItems());
        order.getOrderItems().forEach(item -> historyRepository.save(new History(item, payment)));

        Cart cart = cartRepository.findByUserId(user.getId())
                .orElseThrow(() -> new Exception404("장바구니를 찾을 수 없습니다."));
        cart.removeCheckedItem();
        cart.updateAmount();

        // 메일은 주문이 저장된 뒤에 보낸다: 트랜잭션 안에서 보내면 메일 서버가 느린 동안 재고 행 잠금이 풀리지 않는다
        User buyer = order.getUser();
        Long orderId = order.getId();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                // 여기서 난 예외는 호출한 쪽까지 올라가, 이미 저장된 주문의 결제를 자동 취소시킨다
                try {
                    mailService.sendPayInfo(buyer, orderId);
                } catch (RuntimeException e) {
                    log.error("결제 안내 메일 요청 실패 orderId={}", orderId, e);
                }
            }
        });
        return order;
    }

    // ===================== 환불 / 구매확정 (주문상품 단위) =====================

    // 승인과 같은 이유로 결제사 호출(HTTP)은 트랜잭션 밖에서 한다.
    // 먼저 REFUNDING 으로 바꿔 커밋해 두어, 결제사를 기다리는 동안 같은 상품이 또 환불되거나 구매확정되지 않게 한다
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public PaymentResponse.SingleRefundDTO refund(Long orderItemId, Long userId, PaymentRequest.RefundDTO req) {
        String reason = (req.getReason() != null) ? req.getReason() : "고객요청";

        // 1) 환불 중으로 표시하고 요청 기록을 남긴다
        PaymentRefund requested = tx.execute(status -> {
            OrderItem item = claimPaidItem(orderItemId, userId, OrderItemStatus.REFUNDING);
            Payment payment = item.getOrder().getPayment();
            return refundRepository.save(PaymentRefund.builder()
                    .user(payment.getUser())
                    .payment(payment)
                    .orderItem(item)
                    .amount(item.getAmount())
                    .reason(reason)
                    .status(RefundStatus.REQUESTED)
                    .requestedAt(LocalDateTime.now())
                    .build());
        });

        // 2) 결제사 취소 (트랜잭션 밖). 상품 1개만 부분취소: 금액은 주문 당시 이 상품의 금액
        PaymentRequest.RefundDTO refundDTO = new PaymentRequest.RefundDTO();
        refundDTO.setPaymentKey(requested.getPayment().getPaymentKey());
        refundDTO.setAmount(requested.getAmount());
        refundDTO.setReason(reason);
        PaymentResult result = gatewayResolver.resolve(requested.getPayment().getMethod()).refund(refundDTO);

        if (result.isUnknown()) {
            // shortcut: 이미 환불됐을 수 있어 REFUNDING 으로 남긴다. 운영한다면 결제사 조회로 맞춰 보는 작업(대사)이 필요하다
            log.error("[환불] 결과를 알 수 없음 refundId={}", requested.getId());
            throw new Exception502("환불 결과를 확인하지 못했어요. 고객센터로 문의해 주세요.");
        }

        // 3) 결과 저장
        PaymentResponse.SingleRefundDTO response;
        try {
            response = tx.execute(status -> finishRefund(requested.getId(), result));
        } catch (RuntimeException e) {
            // shortcut: 상품은 REFUNDING 으로 남아 두 번 환불되지는 않는다. 운영한다면 결제사 조회로 맞춰 보는 작업(대사)이 필요하다
            log.error("[환불] 결과 저장 실패 refundId={} 결제사 취소 성공={}", requested.getId(), result.isSuccess(), e);
            throw new Exception500("환불 결과를 저장하지 못했어요. 고객센터로 문의해 주세요.");
        }
        if (!result.isSuccess()) {
            throw new Exception502("환불하지 못했어요: " + result.getFailureMessage());
        }
        return response;
    }

    private PaymentResponse.SingleRefundDTO finishRefund(Long refundId, PaymentResult result) {
        PaymentRefund refund = refundRepository.findById(refundId).orElseThrow();
        OrderItem item = refund.getOrderItem();
        if (result.isSuccess()) {
            Payment payment = refund.getPayment();
            // 같은 결제의 다른 상품이 동시에 환불되면 누적 환불액을 서로 덮어쓰므로, 잠그고 최신 값을 다시 읽는다
            entityManager.refresh(payment, LockModeType.PESSIMISTIC_WRITE);
            payment.refund(refund.getAmount());
            refund.refundCompleted();
            item.refund();
            productRepository.increaseStock(item.getProduct().getId(), item.getQuantity());
            recordStatus(item, refund.getReason());
        } else {
            refund.refundFailed(result.getFailureCode(), result.getFailureMessage());
            item.refundRejected();
        }
        return new PaymentResponse.SingleRefundDTO(refund);
    }

    @Transactional
    public void confirmPurchase(Long orderItemId, Long userId) {
        OrderItem item = claimPaidItem(orderItemId, userId, OrderItemStatus.CONFIRMED);
        item.confirm();
        recordStatus(item, null);
    }

    // 본인 주문이고, 아직 환불·구매확정 전(PAID)일 때만 상태를 바꿀 수 있다
    private OrderItem claimPaidItem(Long orderItemId, Long userId, OrderItemStatus to) {
        OrderItem item = orderItemRepository.findById(orderItemId)
                .orElseThrow(() -> new Exception404("주문 상품을 찾을 수 없습니다."));
        if (!item.isOrderedBy(userId)) {
            throw new Exception403("본인의 주문만 처리할 수 있습니다.");
        }
        if (orderItemRepository.changeFromPaid(orderItemId, to) == 0) {
            throw new Exception400("이미 처리된 주문 상품입니다.");
        }
        return orderItemRepository.findById(orderItemId).orElseThrow();
    }

    private void recordStatus(OrderItem item, String reason) {
        historyRepository.findByOrderItemId(item.getId())
                .ifPresent(history -> history.changeStatus(item.getStatus().name(), reason));
    }
}
