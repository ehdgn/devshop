package org.example.shopping.product;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.shopping._core.errors.exception.Exception400;
import org.example.shopping._core.errors.exception.Exception403;
import org.example.shopping._core.errors.exception.Exception404;
import org.example.shopping._core.errors.exception.Exception500;
import org.example.shopping._core.utils.FileUtil;
import org.example.shopping.category.Category;
import org.example.shopping.category.CategoryRepository;
import org.example.shopping.product.productEnum.ProductStatus;
import org.example.shopping.users.enums.OwnerStatus;
import org.example.shopping.users.owner.Owner;
import org.example.shopping.users.owner.OwnerRepository;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final OwnerRepository ownerRepository;



    // 조회
    public List<ProductResponse.ListDTO> findAll(Long userId) {
        Owner owner = ownerRepository.findByUserId(userId).orElseThrow(() -> new Exception404("찾을수 없음"));
        return productRepository.findAllWithUser(owner.getId())
                .stream()
                .map(ProductResponse.ListDTO::new)
                .toList();
    }

    public ProductResponse.DetailDTO findById(Long id, Long userId) {
        return new ProductResponse.DetailDTO(getOwnedProduct(id, userId));
    }

    public List<ProductResponse.ListDTO> findByStatus(ProductStatus status, Long userId) {
        Owner owner = ownerRepository.findByUserId(userId).orElseThrow(() -> new Exception404("없음"));
        return productRepository.findByStatusWithUser(status, owner.getId())
                .stream()
                .map(ProductResponse.ListDTO::new)
                .toList();
    }

    public List<ProductResponse.ListDTO> findByCategoryId(Long categoryId) {
        return productRepository.findByCategoryIdWithCategory(categoryId)
                .stream()
                .map(ProductResponse.ListDTO::new)
                .toList();
    }


    // 등록
    @Transactional
    public void save(ProductRequest.SaveDTO dto, Long userId, MultipartFile thumbnail) {

        Category category = categoryRepository.findById(dto.getCategoryId())
                .orElseThrow(() -> new Exception404("카테고리를 찾을 수 없습니다"));

        Owner owner = ownerRepository.findByUserId(userId)
                .orElseThrow(() -> new Exception404("판매자 정보를 찾을 수 없습니다"));

        String savedFileName = null;

        if (thumbnail != null && !thumbnail.isEmpty()) {
            if (!FileUtil.isImageFile(thumbnail)) {
                throw new Exception400("이미지 파일만 업로드 가능합니다.");
            }
            try {
                savedFileName = FileUtil.saveFile(thumbnail);
                if (savedFileName == null) {
                    log.warn("파일 저장 결과가 null입니다. 파일이 비어있거나 이미지가 아닙니다.");
                } else {
                    log.info("파일 저장 완료: {}", savedFileName);
                }
            } catch (Exception e) {
                log.error("파일 저장 실패", e);
                throw new Exception500("썸네일 저장 실패");
            }
        }

        Product product = dto.toEntity(category, savedFileName, owner);
        productRepository.save(product);
    }

    // 수정
    @Transactional
    public void updateById(Long id, Long userId, ProductRequest.UpdateDTO dto, MultipartFile thumbnail) {
        log.info("=== 상품 수정 시작 ===");
        log.info("상품 ID: {}", id);
        log.info("DTO: {}", dto);

        Product product = getOwnedProduct(id, userId);

        log.info("수정 전 상품명: {}", product.getProductName());
        log.info("수정 전 가격: {}", product.getPrice());
        log.info("수정 전 썸네일: {}", product.getThumbnailUrl());
        log.info("수정 전 상품코드: {}", product.getProductCode());

        Category category = null;
        if (dto.getCategoryId() != null) {
            category = categoryRepository.findById(dto.getCategoryId())
                    .orElseThrow(() -> new Exception404("카테고리를 찾을 수 없습니다"));
        }

        // 썸네일 처리: 새 파일이 있으면 저장, 없으면 기존 유지
        if (thumbnail != null && !thumbnail.isEmpty()) {
            if (!FileUtil.isImageFile(thumbnail)) {
                throw new Exception400("이미지 파일만 업로드 가능합니다.");
            }
            try {
                String savedFileName = FileUtil.saveFile(thumbnail);
                if (savedFileName != null) {
                    dto.setThumbnailUrl(savedFileName);
                    log.info("새 썸네일 저장 완료: {}", savedFileName);
                }
            } catch (Exception e) {
                log.error("썸네일 저장 실패", e);
                throw new Exception500("썸네일 저장 실패");
            }
        } else {
            // 새 파일이 없으면 기존 썸네일 유지
            if (dto.getExistingThumbnail() != null) {
                dto.setThumbnailUrl(dto.getExistingThumbnail());
                log.info("기존 썸네일 유지: {}", dto.getExistingThumbnail());
            } else {
                dto.setThumbnailUrl(product.getThumbnailUrl());
                log.info("DB의 기존 썸네일 유지: {}", product.getThumbnailUrl());
            }
        }

        // 상품 코드는 수정하지 않고 기존 값 유지
        if (dto.getProductCode() == null || dto.getProductCode().isEmpty()) {
            dto.setProductCode(product.getProductCode());
            log.info("기존 상품 코드 유지: {}", product.getProductCode());
        }

        // 바뀐 게 없어도(0) 실행한다: 행을 잠가, 아래에서 상품을 저장할 때 동시에 일어난 재고 차감을 덮어쓰지 않는다
        if (productRepository.adjustStock(id, dto.getStockQuantity() - dto.getOriginalStock()) == 0) {
            throw new Exception400("그사이 상품이 팔려 재고를 그만큼 줄일 수 없어요. 수정 화면을 다시 열어 주세요.");
        }
        product = getOwnedProduct(id, userId);
        product.update(dto, category);

        log.info("수정 후 상품명: {}", product.getProductName());
        log.info("수정 후 가격: {}", product.getPrice());
        log.info("수정 후 썸네일: {}", product.getThumbnailUrl());
        log.info("수정 후 상품코드: {}", product.getProductCode());
        log.info("=== 상품 수정 완료 ===");
    }

    // 삭제
    @Transactional
    public void deleteById(Long id, Long userId) {
        Product product = getOwnedProduct(id, userId);
        productRepository.delete(product);
    }

    public ProductResponse.UpdateFormDTO findByIdForUpdate(Long id, Long userId) {
        return new ProductResponse.UpdateFormDTO(getOwnedProduct(id, userId));
    }

    // 판매자는 자기 상품만 보고 수정·삭제할 수 있다
    private Product getOwnedProduct(Long id, Long userId) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new Exception404("상품을 찾을 수 없습니다"));
        if (!product.isOwner(userId)) {
            throw new Exception403("본인이 등록한 상품만 보고 수정·삭제할 수 있습니다.");
        }
        return product;
    }


    public List<ProductResponse.MainCardDTO> findAllForMain() {
        return findOnSale(Limit.unlimited());
    }

    // 빈 장바구니·주문 내역에 보여 줄 최근 상품
    public List<ProductResponse.MainCardDTO> findNewArrivals() {
        return findOnSale(Limit.of(4));
    }

    private List<ProductResponse.MainCardDTO> findOnSale(Limit limit) {
        return productRepository.findOnSale(ProductStatus.ACTIVE, OwnerStatus.APPROVED, limit)
                .stream()
                .map(ProductResponse.MainCardDTO::new)
                .toList();
    }

    public long getOwnerProductCount(Long ownerId) {
        return productRepository.countByOwnerId(ownerId);
    }

    public List<ProductResponse.MainCardDTO> findByCategoryIdForMain(Long categoryId) {
        return productRepository.findOnSaleByCategory(ProductStatus.ACTIVE, categoryId, OwnerStatus.APPROVED)
                .stream()
                .map(ProductResponse.MainCardDTO::new)
                .toList();
    }

    public ProductResponse.UserDetailDTO findByIdForUser(Long id) {

        Product product = productRepository.findByIdWithCategoryAndOwner(id)
                .orElseThrow(() -> new Exception404("상품을 찾을 수 없습니다"));
        // 판매중지했거나 입점사가 정지·승인 대기면 주소를 알아도 열리지 않게 한다
        if (!product.isVisibleToBuyers()) {
            throw new Exception404("상품을 찾을 수 없습니다");
        }

        return new ProductResponse.UserDetailDTO(product);
    }

    // Owner별 상품명 검색
    public List<ProductResponse.ListDTO> searchByOwnerAndProductName(Long ownerId, String keyword) {
        return productRepository.searchByOwnerAndProductName(ownerId, keyword)
                .stream()
                .map(ProductResponse.ListDTO::new)
                .toList();
    }

    // Owner별 상품명 + 상태 검색
    public List<ProductResponse.ListDTO> searchByOwnerAndProductNameAndStatus(Long ownerId, String keyword, ProductStatus status) {
        return productRepository.searchByOwnerAndProductNameAndStatus(ownerId, keyword, status)
                .stream()
                .map(ProductResponse.ListDTO::new)
                .toList();
    }

    // Owner별 상품명 + 카테고리 검색
    public List<ProductResponse.ListDTO> searchByOwnerAndProductNameAndCategory(Long ownerId, String keyword, Long categoryId) {
        return productRepository.searchByOwnerAndProductNameAndCategory(ownerId, keyword, categoryId)
                .stream()
                .map(ProductResponse.ListDTO::new)
                .toList();
    }


    // ==================== ADMIN 영역 ====================

    /**
     * 관리자 - 전체 상품 목록 조회
     */
    public List<ProductResponse.AdminListDTO> findAllForAdmin() {
        return productRepository.findAllWithCategoryAndOwner()
                .stream()
                .map(ProductResponse.AdminListDTO::new)
                .toList();
    }

    public long countProducts() {
        return productRepository.count();
    }

    /**
     * 관리자 - 상품명 검색
     */
    public List<ProductResponse.AdminListDTO> searchByProductName(String keyword) {
        return productRepository.searchByProductNameWithCategoryAndOwner(keyword)
                .stream()
                .map(ProductResponse.AdminListDTO::new)
                .toList();
    }

    /**
     * 관리자 - 상품 상세 조회
     */
    public ProductResponse.AdminDetailDTO findByIdForAdmin(Long id) {
        Product product = productRepository.findByIdWithCategoryAndOwner(id)
                .orElseThrow(() -> new Exception404("상품을 찾을 수 없습니다"));

        return new ProductResponse.AdminDetailDTO(product);
    }
}

