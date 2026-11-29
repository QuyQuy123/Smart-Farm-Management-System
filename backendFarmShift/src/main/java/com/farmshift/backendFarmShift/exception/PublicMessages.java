package com.farmshift.backendFarmShift.exception;

import java.util.regex.Pattern;

/** Presentation policy only: exception logs and structured error codes keep their original values. */
public final class PublicMessages {
    public static final String FALLBACK = "Không thể thực hiện thao tác. Vui lòng thử lại.";
    private static final Pattern CODE = Pattern.compile("\\bMSG\\s*\\d+\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern GROUP = Pattern.compile(
            "[\\(\\[]\\s*(?:mã\\s*(?:lỗi\\s*)?[:：]?\\s*)?MSG\\s*\\d+(?:\\s*[/,;|&-]\\s*(?:MSG\\s*)?\\d+)*\\s*[\\)\\]]", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern VI = Pattern.compile("[ăâđêôơưĂÂĐÊÔƠƯ\\u1EA0-\\u1EF9àáèéìíòóùúỳýÀÁÈÉÌÍÒÓÙÚỲÝ]");

    private PublicMessages() {}

    public static String codeIn(String message) {
        var match = CODE.matcher(message == null ? "" : message);
        return match.find() ? match.group().replaceAll("\\s", "").toUpperCase(java.util.Locale.ROOT) : null;
    }

    public static String vietnamese(String message) {
        return vietnamese(message, FALLBACK);
    }

    public static String vietnamese(String message, String fallback) {
        if (message == null) return null;
        String clean = GROUP.matcher(message).replaceAll("");
        clean = CODE.matcher(clean).replaceAll("");
        clean = clean.replaceAll("^\\s*[:：-]\\s*", "").replaceAll("[ \\t]+([.,;!?])", "$1")
                .replaceAll("[ \\t]{2,}", " ").strip();
        if (clean.isBlank()) return fallback;
        if (Pattern.compile("(?i)(?:sqlstate|\\w+Exception:|<html|<!doctype|stack trace)").matcher(clean).find()) return fallback;
        if (!VI.matcher(clean).find()) {
            var size = Pattern.compile("size must be between (\\d+) and (\\d+)").matcher(clean);
            if (size.matches()) return "Độ dài phải từ " + size.group(1) + " đến " + size.group(2) + " ký tự.";
            var bound = Pattern.compile("must be (greater|less) than( or equal to)? (-?\\d+(?:\\.\\d+)?)").matcher(clean);
            if (bound.matches()) return "Giá trị phải " + (bound.group(1).equals("greater") ? "lớn hơn" : "nhỏ hơn")
                    + (bound.group(2) != null ? " hoặc bằng " : " ") + bound.group(3) + ".";
            return switch (clean) {
                case "must not be null", "must not be blank", "must not be empty" -> "Trường này là bắt buộc.";
                case "must be a well-formed email address" -> "Địa chỉ email không hợp lệ.";
                case "must be a date in the past" -> "Ngày phải trước ngày hôm nay.";
                case "must be a date in the past or in the present" -> "Ngày không được sau ngày hôm nay.";
                case "must be greater than 0" -> "Giá trị phải lớn hơn 0.";
                case "must be greater than or equal to 0" -> "Giá trị không được âm.";
                case "Access Denied", "Forbidden" -> "Bạn không có quyền thực hiện hành động này.";
                default -> fallback;
            };
        }
        return clean;
    }
}
