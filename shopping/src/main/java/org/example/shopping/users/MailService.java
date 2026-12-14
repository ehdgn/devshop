package org.example.shopping.users;

import jakarta.mail.internet.MimeMessage;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.shopping._core.errors.exception.Exception400;
import org.example.shopping._core.errors.exception.Exception404;
import org.example.shopping._core.errors.exception.Exception500;
import org.example.shopping._core.utils.MailUtils;
import org.example.shopping.order.Order;
import org.example.shopping.order.OrderRepository;
import org.example.shopping.orderItem.OrderItem;
import org.example.shopping.payment.Payment;
import org.example.shopping.payment.PaymentRepository;
import org.example.shopping.users.user.UserRepository;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class MailService {

    private final JavaMailSender javaMailSender;
    private final HttpSession session;
    private final UserRepository userRepository;
    private final OrderRepository orderRepository;

    public void sendAuthCode(String email) {

        boolean isExistEmail = userRepository.findByEmail(email).isPresent();
        if (isExistEmail) {
            throw new Exception400("이미 가입된 이메일입니다.");
        }

        String code = MailUtils.generatedRandomCode();
        MimeMessage message = javaMailSender.createMimeMessage();

        try {
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            helper.setTo(email);
            helper.setSubject("[DEV-SHOP] 회원가입 이메일 전송");
            helper.setText("<h3>인증 번호는 [" + code + "] 입니다.</h3>", true);

            javaMailSender.send(message);

            session.setAttribute("code_" + email, code);
            session.removeAttribute("tries_" + email);

        } catch (Exception e) {
            log.error("인증 메일 발송 실패", e);
            throw new Exception500("서버 문제입니다.");
        }
    }

    // 6자리 번호는 계속 넣어 보면 맞힐 수 있어서, 몇 번 틀리면 번호를 버리고 새로 받게 한다
    private static final int MAX_TRIES = 5;

    public boolean verifyAuthCode(String email, String code) {
        String savedCode = (String) session.getAttribute("code_" + email);
        if (savedCode == null) {
            return false;
        }

        if (savedCode.equals(code)) {
            session.removeAttribute("code_" + email);
            session.removeAttribute("tries_" + email);
            session.setAttribute("verified_" + email, true);
            return true;
        }

        Integer tries = (Integer) session.getAttribute("tries_" + email);
        tries = tries == null ? 1 : tries + 1;
        if (tries >= MAX_TRIES) {
            session.removeAttribute("code_" + email);
            session.removeAttribute("tries_" + email);
            throw new Exception400("인증번호를 " + MAX_TRIES + "번 틀렸어요. 인증번호를 다시 받아 주세요.");
        }
        session.setAttribute("tries_" + email, tries);
        return false;
    }

    // 회원가입 직전에 부른다: 화면의 '인증 완료' 표시는 브라우저가 바꿀 수 있어서 서버에 남긴 기록으로 확인한다
    public void requireVerified(String email) {
        if (email == null || session.getAttribute("verified_" + email) == null) {
            throw new Exception400("이메일 인증을 먼저 완료해 주세요.");
        }
    }

    // 결제 응답이 메일 서버를 기다리지 않도록 별도 스레드에서 보낸다.
    // 결제 트랜잭션이 끝난 뒤(afterCommit) 불리므로 주문을 읽을 새 트랜잭션을 따로 연다
    @Async("mailExecutor")
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void sendPayInfo(User user,Long orderId) {
        Order order = orderRepository.findById(orderId).orElseThrow(() -> new Exception404("없음"));
        List<OrderItem> items = order.getOrderItems();
        Payment payment = order.getPayment();
        MimeMessage message  = javaMailSender.createMimeMessage();

        try {
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setTo(user.getEmail());
            helper.setSubject("[DEV-SHOP 결제 내역]");

            StringBuilder emailBody = new StringBuilder();
            emailBody.append("<h2>주문 상품 정보</h2>");
            emailBody.append("<table border='1' style='border-collapse: collapse; width: 100%;'>");
            emailBody.append("<tr><th>상품명</th><th>수량</th><th>금액</th><th>주문번호</th></tr>");

            for (OrderItem item : items) {
                emailBody.append("<tr>");
                // 상품명은 판매자가 입력한 값이라 HTML 메일에 그대로 넣으면 태그가 끼어들 수 있다
                emailBody.append("<td>").append(HtmlUtils.htmlEscape(item.getProductName())).append("</td>");
                emailBody.append("<td>").append(item.getQuantity()).append("</td>");
                emailBody.append("<td>").append(item.getAmount()).append("원</td>");
                emailBody.append("<td>").append(order.getOrderNumber()).append("</td>");
                emailBody.append("</tr>");
            }

            emailBody.append("</table>");
            emailBody.append("<h3>총 결제 금액: ").append(payment.getAmount()).append("원</h3>");
            emailBody.append("<p>결제 방법: ").append(payment.getMethod()).append("</p>");
            emailBody.append("<p>주문 번호: ").append(order.getId()).append("</p>");

            helper.setText(emailBody.toString(), true);
            javaMailSender.send(message);

        } catch (Exception e) {
            // 결제는 이미 승인됨: 메일 실패로 주문 기록까지 롤백되면 안 됨
            log.error("결제 안내 메일 발송 실패 orderId={}", orderId, e);
        }
    }
}
