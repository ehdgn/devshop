package org.example.shopping.users.user;

import org.example.shopping.users.User;
import org.example.shopping.users.enums.OAuthProvider;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

    // 권한(role)은 mappedBy 쪽 1:1 이라 함께 읽지 않으면 회원마다 조회된다
    @Override
    @EntityGraph(attributePaths = "role")
    List<User> findAll();

    Optional<User> findByProviderAndProviderId(OAuthProvider provider, String providerId);

    void deleteUserById(Long id);

    @Query("SELECT u FROM User u LEFT JOIN FETCH u.role ORDER BY u.createdAt DESC LIMIT :limit")
    List<User> findTopUsers(@Param("limit") int limit);

    Optional<User> findByEmail(String email);


}
