package org.example.shopping._core.errors;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.example.shopping._core.errors.exception.Exception400;
import org.example.shopping._core.errors.exception.Exception401;
import org.example.shopping._core.errors.exception.Exception403;
import org.example.shopping._core.errors.exception.Exception404;
import org.example.shopping._core.errors.exception.Exception500;
import org.example.shopping._core.errors.exception.Exception502;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.ModelAndView;

import java.util.Map;


// 오류는 항상 실제 HTTP 상태코드로 응답한다: fetch 는 response.ok 로 성공 여부를 판단하기 때문
// Accept: application/json 요청에는 {"error": {"code", "message", "details"}} JSON, 그 외에는 alert 페이지
@ControllerAdvice
@Slf4j
public class MyExceptionHandler {

    @ExceptionHandler(Exception400.class)
    public Object ex400(Exception400 e, HttpServletRequest request) {
        return respond(request, ErrorCode.INVALID_INPUT, e.getMessage(), null);
    }

    // 형식이 깨진 요청 본문(JSON)이나 숫자 자리에 글자가 온 주소(/products/abc)는 클라이언트 잘못이라 500 이 아니라 400
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public Object badRequest(Exception e, HttpServletRequest request) {
        log.warn("읽을 수 없는 요청 본문: {}", e.getMessage());
        return respond(request, ErrorCode.INVALID_INPUT, "요청 형식이 올바르지 않습니다.", null);
    }

    // @Valid 검사 실패: DTO 에 적은 문구를 보여 준다. 숫자 칸에 글자가 온 경우는 스프링 내부 문구라 감춘다
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Object invalid(MethodArgumentNotValidException e, HttpServletRequest request) {
        FieldError error = e.getBindingResult().getFieldError();
        String message = error == null || error.isBindingFailure() ? "요청 형식이 올바르지 않습니다." : error.getDefaultMessage();
        // details 에는 어느 값이 잘못됐는지 알 수 있게 필드 이름을 넣는다
        return respond(request, ErrorCode.INVALID_INPUT, message, error == null ? "" : error.getField(), null);
    }

    @ExceptionHandler(Exception401.class)
    public Object ex401(Exception401 e, HttpServletRequest request) {
        return respond(request, ErrorCode.UNAUTHORIZED, e.getMessage(), "/user/login"); // 로그인 폼으로 유도
    }

    @ExceptionHandler(Exception403.class)
    public Object ex403(Exception403 e, HttpServletRequest request) {
        return respond(request, ErrorCode.FORBIDDEN, e.getMessage(), null);
    }

    @ExceptionHandler(Exception404.class)
    public Object ex404(Exception404 e, HttpServletRequest request) {
        return respond(request, ErrorCode.NOT_FOUND, e.getMessage(), null);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public Object handleDataViolationException(DataIntegrityViolationException e, HttpServletRequest request) {
        log.error("DB 제약조건 위반", e);
        String errorMessage = e.getMessage();
        String displayMsg = "데이터베이스 오류가 발생했습니다.";

        if(errorMessage != null && errorMessage.contains("FOREIGN KEY")) {
            displayMsg = "관련된 데이터가 존재하여 삭제하거나 수정할 수 없습니다.";
        }

        return respond(request, ErrorCode.DATA_CONFLICT, displayMsg, null);
    }

    // Exception500 은 우리가 고른 문구라 그대로 보여 준다
    @ExceptionHandler(Exception500.class)
    public Object ex500(Exception500 e, HttpServletRequest request) {
        log.error("서버 오류: {}", e.getMessage(), e);
        return respond(request, ErrorCode.INTERNAL_ERROR, e.getMessage(), null);
    }

    @ExceptionHandler(Exception502.class)
    public Object ex502(Exception502 e, HttpServletRequest request) {
        log.error("외부 서비스 오류: {}", e.getMessage());
        return respond(request, ErrorCode.PAYMENT_GATEWAY_ERROR, e.getMessage(), null);
    }

    // 없는 주소(404), 허용하지 않는 메서드(405), 빠진 파라미터(400)처럼 컨트롤러에 닿기 전에 스프링이 거절한 요청
    @ExceptionHandler(ServletException.class)
    public Object rejectedBySpring(ServletException e, HttpServletRequest request) throws ServletException {
        if (!wantsJson(request) || !(e instanceof ErrorResponse rejected)) {
            throw e; // 화면 요청은 스프링 기본 처리에 맡긴다
        }
        int status = rejected.getStatusCode().value();
        return switch (status) {
            case 404 -> json(ErrorCode.NOT_FOUND, status, "없는 주소입니다.", "");
            case 405 -> json(ErrorCode.METHOD_NOT_ALLOWED, status, "지원하지 않는 요청 방식입니다.", "");
            default -> json(ErrorCode.INVALID_INPUT, status, "요청 형식이 올바르지 않습니다.", "");
        };
    }

    @ExceptionHandler(RuntimeException.class)
    public Object handleRuntimeException(RuntimeException e, HttpServletRequest request) {
        log.error("예상치 못한 에러: {}", e.getMessage(), e);
        // 예외 메시지에는 SQL·클래스 이름 같은 내부 정보가 들어 있어 화면에는 내보내지 않는다 (로그에만 남김)
        return respond(request, ErrorCode.INTERNAL_ERROR, "서버 내부 오류가 발생했습니다. 잠시 후 다시 시도해 주세요.", null);
    }

    private Object respond(HttpServletRequest request, ErrorCode code, String message, String url) {
        return respond(request, code, message, "", url);
    }

    private Object respond(HttpServletRequest request, ErrorCode code, String message, String details, String url) {
        if (wantsJson(request)) {
            return json(code, code.getStatus().value(), message, details);
        }

        ModelAndView mav = new ModelAndView("alert");
        mav.addObject("alertMessage", message);
        if (url != null) {
            mav.addObject("url", url);
        }
        mav.setStatus(code.getStatus());
        return mav;
    }

    private static boolean wantsJson(HttpServletRequest request) {
        String accept = request.getHeader("Accept");
        return accept != null && accept.contains("application/json");
    }

    private static ResponseEntity<Object> json(ErrorCode code, int status, String message, String details) {
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("error", Map.of(
                        "code", code.name(),
                        "message", message == null ? "" : message,
                        "details", details)));
    }
}
