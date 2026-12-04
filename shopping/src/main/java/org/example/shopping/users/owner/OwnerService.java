package org.example.shopping.users.owner;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.shopping._core.errors.exception.Exception400;
import org.example.shopping._core.errors.exception.Exception404;
import org.example.shopping.product.ProductRepository;
import org.example.shopping.product.ProductResponse;
import org.example.shopping.product.ProductService;
import org.example.shopping.users.User;
import org.example.shopping.users.dto.UserRequest;
import org.example.shopping.users.enums.OwnerStatus;
import org.example.shopping.users.enums.RoleType;
import org.example.shopping.users.owner.dto.OwnerRequest;
import org.example.shopping.users.owner.dto.OwnerResponse;
import org.example.shopping.users.user.UserRepository;
import org.example.shopping.users.user.UserRole;
import org.example.shopping.users.user.UserRoleRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OwnerService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserRoleRepository userRoleRepository;
    private final OwnerRepository ownerRepository;
    private final ProductRepository productRepository;

    public User login(UserRequest.@Valid LoginDTO loginDTO) {
        User userEntity = userRepository
                .findByUsername(loginDTO.getUsername())
                .orElse(null);

        if (userEntity == null) {
            throw new Exception400("아이디 또는 비밀번호가 일치하지 않습니다.");
        }

        // 비밀번호 검증
        if (!passwordEncoder.matches(loginDTO.getPassword(), userEntity.getPassword())) {
            throw new Exception400("아이디 또는 비밀번호가 일치하지 않습니다.");
        }

        return userEntity;
    }

    @Transactional
    public User ownerSignUp(@Valid OwnerRequest.OwnerSignUpDTO ownerSignUpDTO) {
        if (userRepository.findByUsername(ownerSignUpDTO.getUsername()).isPresent()) {
            throw new Exception400("이미 사용 중인 아이디입니다.");
        }
        if (userRepository.findByEmail(ownerSignUpDTO.getEmail()).isPresent()) {
            throw new Exception400("이미 가입된 이메일입니다.");
        }
        User user = ownerSignUpDTO.toEntity();
        user.setPassword(passwordEncoder.encode(ownerSignUpDTO.getPassword()));
        userRepository.save(user);

        UserRole userRole = new UserRole(user, RoleType.OWNER);
        userRoleRepository.save(userRole);

        Owner newOwner = Owner.builder()
                .user(user)
                .name(ownerSignUpDTO.getOwnerName())
                .status(OwnerStatus.WAIT)
                .build();

        ownerRepository.save(newOwner);

        return user;
    }

    public List<OwnerResponse.OwnerList> ownerList() {
        List<Owner> owners = ownerRepository.findAll();

        // 상품 수는 한 번의 쿼리로 세어 두고 꺼내 쓴다 (입점사마다 count 쿼리를 날리지 않게)
        java.util.Map<Long, Long> productCounts = new java.util.HashMap<>();
        for (Object[] row : productRepository.countGroupByOwner()) {
            productCounts.put((Long) row[0], (Long) row[1]);
        }

        return owners.stream()
                .map(owner -> new OwnerResponse.OwnerList(owner, productCounts.getOrDefault(owner.getId(), 0L)))
                .toList();
    }

    @Transactional
    public void approveStatus(Long ownerId) {
        Owner targetOwner = ownerRepository.findById(ownerId)
                .orElseThrow(() -> new Exception404("사용자 없음"));

        if (targetOwner.isWAIT() || targetOwner.isSUSPENSION()) {
            targetOwner.setStatus(OwnerStatus.APPROVED);
        }

        ownerRepository.save(targetOwner);

    }

    @Transactional
    public void suspensionStatus(Long ownerId) {
        Owner targetOwner = ownerRepository.findById(ownerId)
                .orElseThrow(() -> new Exception404("사용자 없음"));

        if (targetOwner.isAPPROVED()) {
            targetOwner.setStatus(OwnerStatus.SUSPENSION);
        }

        ownerRepository.save(targetOwner);
    }

    public OwnerResponse.OwnerDetail ownerDetail(Long ownerId) {
        Owner targetOwner = ownerRepository.findById(ownerId)
                .orElseThrow(() -> new Exception404("사용자 없음"));

        List<ProductResponse.ListDTO> productList = productRepository.findByOwnerId(ownerId)
                .stream()
                .map(ProductResponse.ListDTO::new)
                .toList();

        return new OwnerResponse.OwnerDetail(targetOwner.getUser(), targetOwner, productList);
    }
}
