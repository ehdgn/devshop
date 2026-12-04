package org.example.shopping.users.admin;


import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.example.shopping.chat.ChatService;
import org.example.shopping.payment.log.HistoryResponse;
import org.example.shopping.product.ProductService;
import org.example.shopping.payment.log.HistoryService;
import org.example.shopping.users.User;
import org.example.shopping.users.dto.UserResponse;
import org.example.shopping.users.owner.OwnerService;
import org.example.shopping.users.owner.dto.OwnerResponse;
import org.example.shopping.users.user.UserService;
import org.example.shopping._core.errors.exception.Exception400;
import org.example.shopping.users.enums.OwnerStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Controller
@RequiredArgsConstructor
public class AdminController {

    private final UserService userService;
    private final OwnerService ownerService;
    private final HistoryService historyService;
    private final ProductService productService;
    private final ChatService chatService;

    @GetMapping("/admin/main")
    public String dashboard(HttpSession session, Model model) {
        User sessionUser = (User) session.getAttribute("sessionUser");
        // 최근 10명 최신순 조회
        List<UserResponse.UserList> recentList = userService.topTenList();
        List<OwnerResponse.OwnerList> owners = ownerService.ownerList();
        model.addAttribute("recentUsers", recentList);
        model.addAttribute("user", sessionUser);
        model.addAttribute("userCount", userService.countUsers());
        model.addAttribute("waitOwnerCount", owners.stream().filter(OwnerResponse.OwnerList::isWAIT).count());
        model.addAttribute("waitOwners", owners.stream().filter(OwnerResponse.OwnerList::isWAIT).toList());
        model.addAttribute("productCount", productService.countProducts());
        model.addAttribute("chatCount", chatService.countChatRooms());
        return "user/admin/main";
    }

    @GetMapping("/admin/users")
    public String userList(HttpSession session, Model model) {
        User sessionUser = (User) session.getAttribute("sessionUser");
        List<UserResponse.UserList> userList = userService.userList();
        model.addAttribute("userList", userList);

        return "user/admin/user-list";
    }



    // 회원삭제
    @DeleteMapping("/admin/users/{userId}")
    public String deleteUser(HttpSession session,@PathVariable Long userId){
        User sessionUser= (User) session.getAttribute("sessionUser");
        userService.deleteUser(userId);
        return "redirect:/admin/users";
    }


    // owner 전체 조회
    @GetMapping("/admin/owners")
    public String ownerList(HttpSession session, Model model) {
        User sessionUser = (User) session.getAttribute("sessionUser");
        List<OwnerResponse.OwnerList> ownerList = ownerService.ownerList();
        model.addAttribute("ownerList", ownerList);

        return "/user/admin/owner-list";
    }

    // 입점사 상태 변경: 승인(APPROVED) 또는 정지(SUSPENSION)
    @PatchMapping("/admin/owners/{ownerId}/status")
    public String changeOwnerStatus(@PathVariable Long ownerId, @RequestParam OwnerStatus status) {
        switch (status) {
            case APPROVED -> ownerService.approveStatus(ownerId);
            case SUSPENSION -> ownerService.suspensionStatus(ownerId);
            default -> throw new Exception400("바꿀 수 없는 상태입니다.");
        }

        return "redirect:/admin/owners";
    }

    // 입점사 상세 조회
    @GetMapping("/admin/owners/{ownerId}")
    @ResponseBody
    public OwnerResponse.OwnerDetail ownerDetail(@PathVariable Long ownerId) {
        return ownerService.ownerDetail(ownerId);
    }

    // statistics 페이지 불러오기
    @GetMapping("/admin/statistics")
    public String statistics(HttpSession session, Model model){
        User sessionUser = (User) session.getAttribute("sessionUser");
        List<HistoryResponse.ListDTO> list = historyService.findAll();
        model.addAttribute("historyList", list);

        return "user/admin/statistics";
    }

}
