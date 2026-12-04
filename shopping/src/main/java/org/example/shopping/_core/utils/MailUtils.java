package org.example.shopping._core.utils;

import java.security.SecureRandom;

public class MailUtils {

    // 인증번호는 맞히기 어려워야 해서 예측 가능한 Random 대신 SecureRandom 을 쓴다
    private static final SecureRandom RANDOM = new SecureRandom();

    public static String generatedRandomCode() {
        // 100000 ~ 999999
        int code = 100000 + RANDOM.nextInt(900000);

        return String.valueOf(code);
    }
}
