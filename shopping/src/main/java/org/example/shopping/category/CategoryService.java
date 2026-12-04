package org.example.shopping.category;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.shopping._core.errors.exception.Exception400;
import org.example.shopping._core.errors.exception.Exception404;
import org.example.shopping._core.errors.exception.Exception500;
import org.example.shopping._core.utils.FileUtil;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CategoryService {

    private final CategoryRepository categoryRepository;

    /**
     * 카테고리 전체 조회 (부모 카테고리 포함)
     */
    public List<CategoryResponse.ListDTO> findAll() {
        List<Category> categories = categoryRepository.findAll();

        return categories.stream()
                .map(CategoryResponse.ListDTO::new)
                .toList();
    }
    public List<CategoryResponse.ListDTO> findAllByDepth() {
        List<Category> categories = categoryRepository.findByDepth(2);
        return categories.stream()
                .map(CategoryResponse.ListDTO::new)
                .toList();
    }



    /**
     * 카테고리 단건 조회
     */
    public CategoryResponse.DetailDTO findById(Long id) {
        Category category = categoryRepository.findByIdWithParent(id)
                .orElseThrow(() -> new Exception404("카테고리를 찾을 수 없습니다"));

        return new CategoryResponse.DetailDTO(category);
    }

    /**
     * 부모 카테고리 기준 하위 카테고리 조회
     */
    public List<CategoryResponse.ListDTO> findByParentId(Long parentId) {
        return categoryRepository.findByParentId(parentId)
                .stream()
                .map(CategoryResponse.ListDTO::new)
                .toList();
    }

    /**
     * 최상위 카테고리 조회
     */
    public List<CategoryResponse.ListDTO> findRootCategories() {
        return categoryRepository.findRootCategories()
                .stream()
                .map(CategoryResponse.ListDTO::new)
                .toList();
    }

    /**
     * 카테고리 등록
     */
    @Transactional
    @CacheEvict(value = "categoryTree", allEntries = true)
    public void parentSave(CategoryRequest.SaveParentDTO parentDTO, MultipartFile imageUrl) {

        String savedFileName = null;
        if(imageUrl != null && !imageUrl.isEmpty())
        {
            if (!FileUtil.isImageFile(imageUrl)) {
                throw new Exception400("이미지 파일만 업로드 가능합니다.");
            }
            try {
                savedFileName = FileUtil.saveFile(imageUrl);
                if (savedFileName == null) {
                    log.warn("파일 저장 결과가 null입니다. 파일이 비어있거나 이미지가 아닙니다.");
                } else {
                    log.info("파일 저장 완료: {}", savedFileName);
                }
            } catch (Exception e) {
                log.error("파일 저장 실패: {}", e.getMessage());
                throw new Exception500("썸네일 저장 실패");
            }
        }
        Category parent = parentDTO.toEntity(savedFileName);
        categoryRepository.save(parent);
    }

    @Transactional
    @CacheEvict(value = "categoryTree", allEntries = true)
    public void childSave(CategoryRequest.SaveChildDTO childDTO, MultipartFile imageUrl) {
        Category parents = categoryRepository.findById(childDTO.getParentId())
                .orElseThrow(() -> new Exception404("부모 카테고리를 찾을 수 없어요"));

        if (parents.getDepth() != 1) {
            throw new Exception400("대분류 카테고리 안에만 하위카테고리를 추가 가능함");
        }
        String savedFileName = null;
        if(imageUrl != null && !imageUrl.isEmpty())
        {
            if (!FileUtil.isImageFile(imageUrl)) {
                throw new Exception400("이미지 파일만 업로드 가능합니다.");
            }
            try {
                savedFileName = FileUtil.saveFile(imageUrl);
                if (savedFileName == null) {
                    log.warn("파일 저장 결과가 null입니다. 파일이 비어있거나 이미지가 아닙니다.");
                } else {
                    log.info("파일 저장 완료: {}", savedFileName);
                }
            } catch (Exception e) {
                log.error("파일 저장 실패: {}", e.getMessage());
                throw new Exception500("썸네일 저장 실패");
            }
        }

        Category child = childDTO.toEntity(parents, savedFileName);
        categoryRepository.save(child);

    }

    /**
     * 카테고리 수정
     */
    @Transactional
    @CacheEvict(value = "categoryTree", allEntries = true)
    public void updateById(Long id, CategoryRequest.UpdateDTO dto) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new Exception404("카테고리를 찾을 수 없습니다"));

        category.setCategoryName(dto.getCategoryName());
        category.setDisplayOrder(dto.getDisplayOrder());


    }

    /**
     * 카테고리 삭제
     */
    @Transactional
    @CacheEvict(value = "categoryTree", allEntries = true)
    public void deleteById(Long id) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new Exception404("카테고리를 찾을 수 없습니다"));

        categoryRepository.delete(category);
    }


    // 헤더 메뉴용이라 모든 화면에서 불린다: 카테고리가 바뀔 때만 다시 읽도록 캐시한다
    @Cacheable("categoryTree")
    public List<CategoryResponse.NavbarDTO> getCategoryTree() {
        List<Category> allCategories = categoryRepository.findAllWithParent();
        return allCategories.stream()
                .filter(category -> category.getDepth() == 1)
                .map(parent -> {
                    List<CategoryResponse.NavbarDTO> children = allCategories.stream()
                            .filter(child -> child.getParent() != null && child.getParent().getId().equals(parent.getId()))
                            .map(CategoryResponse.NavbarDTO::new)
                            .toList();

                    return new CategoryResponse.NavbarDTO(parent, children);
                })
                .toList();
    }
}