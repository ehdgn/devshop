package org.example.shopping.chat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional // 끝나면 되돌려 다른 테스트에 채팅방이 남지 않게 한다
class ChatForeignKeyTest {

    @Autowired ChatService chatService;
    @Autowired ChatRepository chatRepository;
    @Autowired JdbcTemplate jdbc;

    @Test
    void 방을_만들어_대화하고_지우면_메시지도_함께_지워진다() {
        Long roomId = chatService.findMyChatRoom(2L).getChatRoomId();
        chatService.saveAndBroadcast("안녕하세요", roomId, SenderRole.OWNER);
        assertEquals(1, chatService.enterChatRoom(roomId).getChatList().size());

        chatService.deleteChatRoom(2L);
        chatRepository.flush();
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM chat_tb WHERE chat_room_id = ?", Integer.class, roomId));
    }

    @Test
    void 없는_방의_메시지는_DB_가_거절한다() {
        assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.update("INSERT INTO chat_tb (chat_room_id, message, sender) VALUES (9999, 'x', 'OWNER')"));
    }
}
