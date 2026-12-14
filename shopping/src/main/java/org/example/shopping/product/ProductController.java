package org.example.shopping.product;

import jakarta.validation.Valid;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.example.shopping._core.errors.exception.Exception403;
import org.example.shopping._core.errors.exception.Exception404;
import org.example.shopping.category.CategoryResponse;
import org.example.shopping.category.CategoryService;
import org.example.shopping.product.productEnum.ProductStatus;
import org.example.shopping.users.User;
import org.example.shopping.users.owner.Owner;
import org.example.shopping.users.owner.OwnerRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@RequiredArgsConstructor
@Controller
public class ProductController {

    private final ProductService productService;
    private final CategoryService categoryService;
    private final OwnerRepository ownerRepository;

    // ==================== USER 영역 ====================

    @GetMapping("/")
    public String home(Model model) {
        List<ProductResponse.MainCardDTO> products = productService.findAllForMain();
        List<CategoryResponse.ListDTO> categoryList = categoryService.findAll();
        model.addAttribute("products", products);
        model.addAttribute("category", categoryList);
        return "layout/index";
    }

    @GetMapping("/categories/{categoryId}")
    public String categoryMain(@PathVariable Long categoryId, Model model) {
        List<ProductResponse.MainCardDTO> products = productService.findByCategoryIdForMain(categoryId);
        CategoryResponse.DetailDTO category = categoryService.findById(categoryId);
        model.addAttribute("products", products);
        model.addAttribute("category", category);
        model.addAttribute("productCount", products.size());
        return "category/main";
    }

    @GetMapping("/products/{productId}")
    public String userProductDetail(@PathVariable Long productId, Model model, HttpSession session) {
        User sessionUser = (User) session.getAttribute("sessionUser");
        ProductResponse.UserDetailDTO product = productService.findByIdForUser(productId);
        model.addAttribute("product", product);
        model.addAttribute("sessionUser", sessionUser);
        return "product/user-detail";
    }

    // ==================== OWNER 영역 ====================

    @GetMapping("/owner/products")
    public String ownerList(Model model, HttpSession session) {
        User sessionUser = getOwnerUser(session);
        List<ProductResponse.ListDTO> list = productService.findAll(sessionUser.getId());
        model.addAttribute("products", list);
        model.addAttribute("hasProducts", !list.isEmpty()); // 머스태치는 0 을 거짓으로 보지 않는다
        return "user/owner/product-list";
    }

    @GetMapping("/owner/products/new")
    public String saveForm(Model model, HttpSession session) {
        getOwnerUser(session);
        List<CategoryResponse.ListDTO> categoryList = categoryService.findAll();
        model.addAttribute("category", categoryList);
        return "user/owner/product-save";
    }

    @PostMapping("/owner/products")
    public String save(
            @Valid ProductRequest.SaveDTO dto,
            @RequestParam("thumbnail") MultipartFile thumbnail,
            HttpSession session
    ) {
        User sessionUser = getOwnerUser(session);
        productService.save(dto, sessionUser.getId(), thumbnail);
        return "redirect:/owner/products";
    }

    @GetMapping(value = "/owner/products", params = "keyword") // 검색어가 있으면 검색 결과
    public String ownerSearch(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) ProductStatus status,
            @RequestParam(value = "categoryId", required = false) Long categoryId,
            Model model,
            HttpSession session
    ) {
        User sessionUser = getOwnerUser(session);

        if (keyword == null || keyword.trim().isEmpty()) {
            return "redirect:/owner/products";
        }

        Owner owner = ownerRepository.findByUserId(sessionUser.getId())
                .orElseThrow(() -> new Exception404("판매자 정보를 찾을 수 없습니다"));

        List<ProductResponse.ListDTO> products;

        if (status != null) {
            products = productService.searchByOwnerAndProductNameAndStatus(owner.getId(), keyword, status);
        } else if (categoryId != null) {
            products = productService.searchByOwnerAndProductNameAndCategory(owner.getId(), keyword, categoryId);
        } else {
            products = productService.searchByOwnerAndProductName(owner.getId(), keyword);
        }

        model.addAttribute("products", products);
        model.addAttribute("hasProducts", !products.isEmpty());
        model.addAttribute("keyword", keyword);
        return "user/owner/product-list";
    }

    @GetMapping("/owner/products/{id}/edit")
    public String editForm(@PathVariable Long id, Model model, HttpSession session) {
        User sessionUser = getOwnerUser(session);
        ProductResponse.UpdateFormDTO product = productService.findByIdForUpdate(id, sessionUser.getId());
        List<CategoryResponse.ListDTO> categoryList = categoryService.findAll();
        model.addAttribute("product", product);
        model.addAttribute("category", categoryList);
        return "product/edit-form";
    }

    @PutMapping("/owner/products/{id}")
    public String edit(
            @PathVariable Long id,
            @Valid ProductRequest.UpdateDTO dto,
            @RequestParam(value = "thumbnail", required = false) MultipartFile thumbnail,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {
        User sessionUser = getOwnerUser(session);
        productService.updateById(id, sessionUser.getId(), dto, thumbnail);
        redirectAttributes.addFlashAttribute("message", "상품이 성공적으로 수정되었습니다.");
        return "redirect:/owner/products/" + id;
    }

    @DeleteMapping("/owner/products/{id}")
    public String delete(@PathVariable Long id, HttpSession session, RedirectAttributes redirectAttributes) {
        User sessionUser = getOwnerUser(session);
        productService.deleteById(id, sessionUser.getId());
        redirectAttributes.addFlashAttribute("message", "상품이 삭제되었습니다.");
        return "redirect:/owner/products";
    }

    @GetMapping("/owner/products/{id}")
    public String ownerDetail(@PathVariable Long id, Model model, HttpSession session) {
        User sessionUser = getOwnerUser(session);
        ProductResponse.DetailDTO product = productService.findById(id, sessionUser.getId());
        model.addAttribute("product", product);
        return "product/detail";
    }


    // ==================== ADMIN 영역 ====================

    @GetMapping("/admin/products")
    public String adminList(Model model, HttpSession session) {
        validateAdmin(session);
        List<ProductResponse.AdminListDTO> products = productService.findAllForAdmin();
        model.addAttribute("products", products);
        model.addAttribute("hasProducts", !products.isEmpty());
        return "user/admin/product-list";
    }


    @GetMapping(value = "/admin/products", params = "keyword") // 검색어가 있으면 검색 결과
    public String adminSearch(
            @RequestParam(value = "keyword", required = false) String keyword,
            Model model,
            HttpSession session
    ) {
        validateAdmin(session);

        if (keyword == null || keyword.trim().isEmpty()) {
            return "redirect:/admin/products";
        }

        List<ProductResponse.AdminListDTO> products = productService.searchByProductName(keyword);
        model.addAttribute("products", products);
        model.addAttribute("hasProducts", !products.isEmpty());
        model.addAttribute("keyword", keyword);
        return "user/admin/product-list";
    }

    @GetMapping("/admin/products/{id}")
    public String adminDetail(@PathVariable Long id, Model model, HttpSession session) {
        validateAdmin(session);
        ProductResponse.AdminDetailDTO product = productService.findByIdForAdmin(id);
        model.addAttribute("product", product);
        return "user/admin/product-detail";
    }

    // ==================== 공통 메서드 ====================

    private User getOwnerUser(HttpSession session) {
        User sessionUser = (User) session.getAttribute("sessionUser");
        if (sessionUser == null || !sessionUser.isOwner()) {
            throw new Exception403("판매자만 접근할 수 있습니다");
        }
        return sessionUser;
    }

    private void validateAdmin(HttpSession session) {
        User sessionUser = (User) session.getAttribute("sessionUser");
        if (sessionUser == null || !sessionUser.isAdmin()) {
            throw new Exception403("관리자만 접근할 수 있습니다");
        }
    }
}