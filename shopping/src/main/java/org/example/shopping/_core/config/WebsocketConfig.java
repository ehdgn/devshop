package org.example.shopping._core.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.shopping.chatRoom.ChatRoomGuard;
import org.example.shopping.users.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.server.support.HttpSessionHandshakeInterceptor;

import java.util.Map;

@Slf4j
@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class WebsocketConfig implements WebSocketMessageBrokerConfigurer {

    private static final String CHAT_TOPIC = "/sub/chat/";

    private final ChatRoomGuard chatRoomGuard;

    // 배포 시 실제 도메인을 쉼표로 추가 (예: https://devshop.example.com)
    @Value("${app.allowed-origins:http://localhost:8080}")
    private String[] allowedOrigins;

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws-stomp")
                .addInterceptors(new HttpSessionHandshakeInterceptor())
                .setAllowedOriginPatterns(allowedOrigins)
                .withSockJS();
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/sub");
        registry.setApplicationDestinationPrefixes("/pub");
    }

    // 구독은 접근할 수 있는 채팅방 하나씩만, 전송은 서버가 검사하는 /pub 으로만 받는다.
    // 브로커는 /sub/** 같은 패턴 구독과 /sub 로 직접 보낸 메시지도 처리하므로, 막을 주소가 아니라 허용할 주소를 정한다
    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                StompHeaderAccessor accessor = StompHeaderAccessor.wrap(message);
                String destination = accessor.getDestination();

                if (accessor.getMessageType() == SimpMessageType.MESSAGE
                        && (destination == null || !destination.startsWith("/pub/"))) {
                    throw new MessagingException("보낼 수 없는 주소입니다.");
                }
                if (accessor.getMessageType() == SimpMessageType.SUBSCRIBE) {
                    Map<String, Object> attrs = accessor.getSessionAttributes();
                    User user = attrs == null ? null : (User) attrs.get("sessionUser");
                    if (!chatRoomGuard.canAccess(user, parseRoomId(destination))) {
                        throw new MessagingException("채팅방에 접근할 수 없습니다.");
                    }
                }
                return message;
            }
        });
    }

    private static Long parseRoomId(String destination) {
        if (destination == null || !destination.startsWith(CHAT_TOPIC)) {
            return null;
        }
        try {
            return Long.valueOf(destination.substring(CHAT_TOPIC.length()));
        } catch (NumberFormatException e) {
            log.warn("채팅방 번호가 아닌 구독 주소: {}", destination);
            return null;
        }
    }
}
