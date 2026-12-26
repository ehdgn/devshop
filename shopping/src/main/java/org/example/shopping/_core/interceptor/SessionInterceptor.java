package org.example.shopping._core.interceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.example.shopping.cartItem.CartItemRepository;
import org.example.shopping.users.User;
import org.example.shopping.users.user.UserRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.ModelAndView;

@Component
@RequiredArgsConstructor
public class SessionInterceptor implements HandlerInterceptor {

    private final CartItemRepository cartItemRepository;
    private final UserRepository userRepository;

    // 세션에는 로그인할 때의 회원 정보가 남아 있어, 삭제된 회원도 계속 로그인된 것으로 보였다
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        HttpSession session = request.getSession(false);
        if (session == null || !(handler instanceof HandlerMethod)) { // CSS·이미지 요청마다 DB 를 조회하지 않게
            return true;
        }
        User sessionUser = (User) session.getAttribute("sessionUser");
        if (sessionUser != null && !userRepository.existsById(sessionUser.getId())) {
            session.invalidate();
        }
        return true;
    }

    @Override
    public void postHandle(HttpServletRequest request, HttpServletResponse response, Object handler, ModelAndView modelAndView) throws Exception {
        if (modelAndView != null) {

            HttpSession session = request.getSession(false);

            if (session != null) {
                User sessionUser = (User) session.getAttribute("sessionUser");
                modelAndView.addObject("sessionUser", sessionUser);

                // 헤더 장바구니 아이콘의 개수. 리다이렉트에 넣으면 주소 뒤 ?cartCount= 로 붙어서 화면을 그릴 때만 넣는다
                boolean redirect = modelAndView.getViewName() != null && modelAndView.getViewName().startsWith("redirect:");
                if (sessionUser != null && !redirect) {
                    long count = cartItemRepository.countByCart_User_Id(sessionUser.getId());
                    modelAndView.addObject("hasCartItems", count > 0); // 머스태치는 0 을 거짓으로 보지 않는다
                    modelAndView.addObject("cartCountLabel", cartCountLabel(count));
                }
            }
        }
    }

    // 배지에 보이는 글자: 100개부터는 99+
    public static String cartCountLabel(long count) {
        return count > 99 ? "99+" : String.valueOf(count);
    }
}
