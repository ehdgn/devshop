package org.example.shopping.chat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.converter.CompositeMessageConverter;
import org.springframework.messaging.converter.StringMessageConverter;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.lang.reflect.Type;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

// 실제 WebSocket 으로 접속해, 화면을 거치지 않은 구독·전송을 확인한다
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DirtiesContext
class ChatChannelTest {

    @LocalServerPort int port;
    @Autowired ChatService chatService;

    @Test
    void 로그인하지_않으면_어떤_주소로도_상담을_엿볼_수_없다() throws Exception {
        long roomId = chatService.findMyChatRoom(4L).getChatRoomId();

        for (String destination : List.of("/sub/chat/" + roomId, "/sub/**", "/sub/*/" + roomId, "/sub/chat/*")) {
            BlockingQueue<String> received = subscribe(connect(null), destination);
            chatService.saveAndBroadcast("비밀 상담", roomId, SenderRole.OWNER);
            assertNull(received.poll(500, TimeUnit.MILLISECONDS), destination);
        }
    }

    @Test
    void 방_주인은_대화할_수_있고_검사를_건너뛴_메시지는_받지_않는다() throws Exception {
        long roomId = chatService.findMyChatRoom(2L).getChatRoomId();
        StompSession owner = connect("user02");
        BlockingQueue<String> received = subscribe(owner, "/sub/chat/" + roomId);

        owner.send("/pub/chat/message", Map.of("message", "안녕하세요", "chatRoomId", roomId));
        assertEquals("OWNER:안녕하세요", received.poll(3, TimeUnit.SECONDS));

        // 브로커로 바로 보내 관리자인 척하기
        connect(null).send("/sub/chat/" + roomId, "ADMIN:가짜 공지");
        assertNull(received.poll(500, TimeUnit.MILLISECONDS));

        // 저장할 수 없는 길이는 거절하고, 저장할 수 있는 가장 긴 메시지는 받는다
        owner.send("/pub/chat/message", Map.of("message", "가".repeat(256), "chatRoomId", roomId));
        owner.send("/pub/chat/message", Map.of("message", "가".repeat(255), "chatRoomId", roomId));
        assertEquals("OWNER:" + "가".repeat(255), received.poll(3, TimeUnit.SECONDS));
    }

    private StompSession connect(String username) throws Exception {
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        if (username != null) {
            HttpRequest login = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/user/login"))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString("username=" + username + "&password=12341234")).build();
            headers.add("Cookie", HttpClient.newHttpClient().send(login, HttpResponse.BodyHandlers.discarding())
                    .headers().firstValue("Set-Cookie").orElseThrow().split(";")[0]);
        }
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new CompositeMessageConverter(
                List.of(new StringMessageConverter(), new MappingJackson2MessageConverter())));
        return client.connectAsync("ws://localhost:" + port + "/ws-stomp/websocket", headers,
                new StompSessionHandlerAdapter() {}).get(5, TimeUnit.SECONDS);
    }

    private BlockingQueue<String> subscribe(StompSession session, String destination) throws InterruptedException {
        BlockingQueue<String> received = new LinkedBlockingQueue<>();
        session.subscribe(destination, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return String.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                received.add((String) payload);
            }
        });
        Thread.sleep(300); // 구독이 서버에 등록될 시간
        return received;
    }
}
