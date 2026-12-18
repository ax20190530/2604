package com.jtrs.terminal.support;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** 时间格式化工具。 */
public final class Times {

    public static final DateTimeFormatter PATTERN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public static String format(LocalDateTime time) {
        return time == null ? null : PATTERN.format(time);
    }

    /** 秒数转 mm:ss。 */
    public static String clock(Integer seconds) {
        if (seconds == null) {
            return null;
        }
        int value = Math.max(0, seconds);
        return String.format("%02d:%02d", value / 60, value % 60);
    }

    private Times() {
    }
}
