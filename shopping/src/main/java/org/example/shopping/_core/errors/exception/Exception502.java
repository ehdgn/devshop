package org.example.shopping._core.errors.exception;

/**
 * 502 Bad Gateway: 결제사 같은 외부 서비스가 요청을 처리하지 못했을 때
 */
public class Exception502 extends RuntimeException {
    public Exception502(String msg) {
        super(msg);
    }
}
