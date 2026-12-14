package org.example.shopping.chatRoom;

import org.example.shopping.users.User;
import jakarta.persistence.*;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.example.shopping._core.utils.BaseTimeEntity;

@NoArgsConstructor
@Getter
@Table(name = "chat_room_tb")
@Entity
public class ChatRoom extends BaseTimeEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 입점사 회원마다 상담방 하나
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "admin_id", nullable = false)
    private User admin;

    @Builder
    public ChatRoom(Long id, User user, User admin) {
        this.id = id;
        this.user = user;
        this.admin = admin;
    }

 }
