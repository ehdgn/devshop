package org.example.shopping.users;

import jakarta.persistence.*;
import jakarta.validation.Valid;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.example.shopping._core.utils.BaseTimeEntity;
import org.example.shopping.users.dto.UserRequest;
import org.example.shopping.users.enums.Gender;
import org.example.shopping.users.enums.OAuthProvider;
import org.example.shopping.users.enums.RoleType;
import org.example.shopping.users.user.Address;
import org.example.shopping.users.user.UserRole;
import org.hibernate.annotations.ColumnDefault;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "user_tb")
@NoArgsConstructor
@Data
public class User extends BaseTimeEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;


    // 동시에 가입하면 서비스의 중복 확인을 둘 다 통과하므로 DB 가 마지막으로 막는다
    @Column(unique = true)
    private String username;


    private String password;


    private String nickname;

    @Column(unique = true)
    private String email;

    @Embedded
    private Address address;


    private String phoneNumber;

    @Enumerated(EnumType.STRING)
    private Gender gender;

    private LocalDate birthday;

    @OneToOne(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER, mappedBy = "user")
    private UserRole role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false) @ColumnDefault("'LOCAL'")
    private OAuthProvider provider;

    // 소셜 로그인 계정의 고유 ID (카카오 회원번호). 소셜 회원은 username 이 아니라 이 값으로 찾는다
    @Column(unique = true)
    private String providerId;

    private static final int MAX_LOGIN_FAILURES = 5;
    private static final int LOCK_MINUTES = 5;

    // 연속으로 비밀번호를 틀린 횟수. 서버를 늘리거나 다시 켜도 유지되게 DB 에 둔다
    @Column(nullable = false) @ColumnDefault("0")
    private int loginFailCount;

    private LocalDateTime lockedUntil;

    @Builder
    public User(Long id, String username, String password, String nickname, String  email, Address address, String phoneNumber, Gender gender, LocalDate birthday, OAuthProvider provider, String providerId) {
        this.providerId = providerId;
        this.id = id;
        this.username = username;
        this.password = password;
        this.nickname = nickname;
        this.email = email;
        this.address = address;
        this.phoneNumber = phoneNumber;
        this.gender = gender;
        this.birthday = birthday;
        this.provider = (provider == null) ? OAuthProvider.LOCAL : provider;
    }



    public boolean isWriter(Long userId) {
        return this.id.equals(userId);
    }

    public void update(@Valid UserRequest.UpdateDTO updateDTO) {
        this.address = updateDTO.getAddress();
        this.nickname = updateDTO.getNickname();
        this.gender = updateDTO.getGender();
    }

    public boolean isLocked() {
        return this.lockedUntil != null && this.lockedUntil.isAfter(LocalDateTime.now());
    }

    public void passwordFailed() {
        this.loginFailCount++;
        if (this.loginFailCount >= MAX_LOGIN_FAILURES) {
            this.lockedUntil = LocalDateTime.now().plusMinutes(LOCK_MINUTES);
            this.loginFailCount = 0; // 잠금이 풀리면 다시 처음부터 센다
        }
    }

    public void passwordMatched() {
        this.loginFailCount = 0;
        this.lockedUntil = null;
    }

    // 소셜 회원은 비밀번호가 무작위 값이라 본인도 모른다
    public boolean isLocal() {
        return this.provider == OAuthProvider.LOCAL;
    }

    public boolean isMale() {
        return Gender.M.equals(this.gender);
    }

    public boolean isFemale() {
        return Gender.F.equals(this.gender);
    }

    public boolean isNone() {
        return Gender.N.equals(this.gender) || this.gender == null;
    }

    public void setRole(UserRole role) {
        this.role = role;
    }

    public boolean hasRole(RoleType roleType) {
        return this.role != null && this.role.getRole() == roleType;
    }

    public boolean isAdmin() {
        return hasRole(RoleType.ADMIN);
    }

    public String getRoleDisplay() {
        return isAdmin() ? "ADMIN" : (isOwner() ? "OWNER": "USER");
    }

    public boolean isOwner() {
        return hasRole(RoleType.OWNER);
    }

    public boolean isUser() {
        return hasRole(RoleType.USER);
    }

    public boolean getIsAdmin() {
        return isAdmin();
    }

    public boolean getIsOwner() {
        return isOwner();
    }

    public boolean getIsUser() {
        return isUser();
    }





}
