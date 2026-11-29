package edu.cams.util;

import java.math.BigDecimal;

public final class Checks {
    private Checks() { }

    public static String text(String value, int max, String field) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(field + "不能为空。");
        String clean = value.strip();
        if (clean.codePointCount(0, clean.length()) > max || clean.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException(field + "超过长度限制或包含控制字符。");
        }
        return clean;
    }

    public static int range(int value, int min, int max, String field) {
        if (value < min || value > max) throw new IllegalArgumentException(field + "应在 " + min + " 到 " + max + " 之间。");
        return value;
    }

    public static long classId(long value) {
        if (value < 1 || value > 4294967295L) throw new IllegalArgumentException("教学班 ID 超出有效范围。");
        return value;
    }

    public static String term(String value) {
        if (value == null || !value.strip().matches("[0-9]{4}-[12]")) {
            throw new IllegalArgumentException("学期格式必须为 YYYY-1 或 YYYY-2。");
        }
        return value.strip();
    }

    public static BigDecimal credits(BigDecimal value) {
        if (value == null || value.signum() <= 0 || value.compareTo(new BigDecimal("30")) > 0
                || value.stripTrailingZeros().scale() > 1) {
            throw new IllegalArgumentException("学分必须大于 0 且不超过 30，最多一位小数。");
        }
        return value;
    }

    public static BigDecimal score(BigDecimal value) {
        if (value == null || value.signum() < 0 || value.compareTo(new BigDecimal("100")) > 0
                || value.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("成绩必须在 0 到 100 之间，最多两位小数。");
        }
        return value;
    }
}
