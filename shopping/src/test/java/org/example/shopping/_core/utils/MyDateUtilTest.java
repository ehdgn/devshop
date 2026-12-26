package org.example.shopping._core.utils;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MyDateUtilTest {

    @Test
    void 주문번호의_시각에_분이_들어간다() {
        assertEquals("20261226143705", MyDateUtil.toOrderString(LocalDateTime.of(2026, 12, 26, 14, 37, 5)));
    }
}
