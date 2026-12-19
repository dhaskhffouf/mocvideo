package app.mocvideo;

import java.security.MessageDigest;

/**
 * Chữ ký "SAPISIDHASH" mà trang YouTube tự gắn vào mỗi lời gọi API khi đã đăng nhập: băm SHA-1 của
 * "thời điểm giá trị-cookie địa-chỉ-gốc" ghép với thời điểm. App dùng nó để đọc lịch sử xem của tài khoản đã đăng nhập
 * trong máy. Không dùng Android nên kiểm thử được. Không bao giờ ghi giá trị cookie ra nhật ký.
 */
final class YtAuth {
    private YtAuth() {
    }

    static final String ORIGIN = "https://www.youtube.com";

    /** Giá trị của cookie có tên đúng như name trong chuỗi "a=1; b=2", hoặc null nếu không có hay rỗng. */
    static String cookieValue(String cookie, String name) {
        if (cookie == null || name == null) return null;
        for (String part : cookie.split(";")) {
            String p = part.trim();
            int eq = p.indexOf('=');
            if (eq <= 0) continue;
            if (p.substring(0, eq).equals(name)) {
                String v = p.substring(eq + 1).trim();
                return v.isEmpty() ? null : v;
            }
        }
        return null;
    }

    static String sha1Hex(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-1").digest(text.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >> 4) & 0xf, 16)).append(Character.forDigit(b & 0xf, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e); // SHA-1 và UTF-8 luôn có trên mọi máy Android
        }
    }

    /**
     * Giá trị cho header Authorization: "SAPISIDHASH t_hash", kèm "SAPISID1PHASH" và "SAPISID3PHASH" nếu có cookie
     * tương ứng, cách nhau một khoảng trắng. SAPISIDHASH lấy từ cookie SAPISID, không có thì từ __Secure-3PAPISID.
     * Trả null nếu không có cookie nào để ký (chưa đăng nhập).
     */
    static String authorization(String cookie, long epochSeconds) {
        String main = cookieValue(cookie, "SAPISID");
        String third = cookieValue(cookie, "__Secure-3PAPISID");
        String first = cookieValue(cookie, "__Secure-1PAPISID");
        if (main == null) main = third;
        if (main == null) return null;
        StringBuilder out = new StringBuilder();
        out.append("SAPISIDHASH ").append(token(main, epochSeconds));
        if (first != null) out.append(" SAPISID1PHASH ").append(token(first, epochSeconds));
        if (third != null) out.append(" SAPISID3PHASH ").append(token(third, epochSeconds));
        return out.toString();
    }

    private static String token(String value, long epochSeconds) {
        return epochSeconds + "_" + sha1Hex(epochSeconds + " " + value + " " + ORIGIN);
    }
}
