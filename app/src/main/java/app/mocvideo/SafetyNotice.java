package app.mocvideo;

import java.util.Locale;

/**
 * Nội dung các màn hình cảnh báo an toàn của trình duyệt: lỗi chứng chỉ SSL, trang bị Google Safe Browsing báo nguy hiểm,
 * và lời nhắc khi nhập mật khẩu trên trang http. Lớp thuần Java (không có giao diện) để kiểm thử được; WebTab dựng màn hình từ đây.
 * Không có nút "vẫn vào": người dùng chỉ có thể quay lại.
 */
final class SafetyNotice {
    // Mã lỗi chính của android.net.http.SslError
    static final int SSL_NOTYETVALID = 0, SSL_EXPIRED = 1, SSL_IDMISMATCH = 2, SSL_UNTRUSTED = 3, SSL_DATE_INVALID = 4, SSL_INVALID = 5;
    // Loại mối đe dọa của WebViewClient.SAFE_BROWSING_THREAT_*
    static final int THREAT_UNKNOWN = 0, THREAT_MALWARE = 1, THREAT_PHISHING = 2, THREAT_UNWANTED_SOFTWARE = 3, THREAT_BILLING = 4;

    static final String BACK_LABEL = "Quay lại an toàn";
    static final String HTTP_TITLE = "Trang này không mã hóa (http)";
    static final String HTTP_MESSAGE = "Mật khẩu bạn gõ ở đây có thể bị người khác đọc được. Đừng nhập thông tin quan trọng.";
    /** Chữ ở thanh địa chỉ cho từng mức. */
    static final String LABEL_HTTP = "Không bảo mật";

    final String host;
    final String title;
    final String message;
    final String boxLabel;
    final String boxValue;
    final String details;
    /** true: chi tiết nằm trong mục bấm để mở ("Chi tiết kỹ thuật"); false: hiện luôn như ghi chú nhỏ. */
    final boolean detailsCollapsible;
    /** true: giao diện đỏ (lừa đảo, mã độc); false: giao diện cam (chứng chỉ). */
    final boolean danger;
    /** Chữ ngắn hiện ở thanh địa chỉ: "Không an toàn" hoặc "Nguy hiểm". */
    final String addressLabel;

    private SafetyNotice(String host, String title, String message, String boxLabel, String boxValue, String details,
                         boolean detailsCollapsible, boolean danger, String addressLabel) {
        this.host = host;
        this.title = title;
        this.message = message;
        this.boxLabel = boxLabel;
        this.boxValue = boxValue;
        this.details = details;
        this.detailsCollapsible = detailsCollapsible;
        this.danger = danger;
        this.addressLabel = addressLabel;
    }

    /** Lỗi chứng chỉ SSL của một trang. host rỗng thì dùng "này". */
    static SafetyNotice ssl(String host, int primaryError) {
        String h = hostOrThis(host);
        String phrase;
        String reason;
        boolean clockHint = false;
        switch (primaryError) {
            case SSL_EXPIRED:
                phrase = "có chứng chỉ bảo mật đã hết hạn";
                reason = "Chứng chỉ đã hết hạn";
                clockHint = true;
                break;
            case SSL_NOTYETVALID:
                phrase = "có chứng chỉ bảo mật chưa có hiệu lực";
                reason = "Chứng chỉ chưa có hiệu lực";
                clockHint = true;
                break;
            case SSL_DATE_INVALID:
                phrase = "có chứng chỉ bảo mật với ngày tháng không hợp lệ";
                reason = "Ngày của chứng chỉ không hợp lệ";
                clockHint = true;
                break;
            case SSL_IDMISMATCH:
                phrase = "có chứng chỉ bảo mật không khớp với tên trang";
                reason = "Chứng chỉ không khớp với tên trang web";
                break;
            case SSL_UNTRUSTED:
                phrase = "có chứng chỉ bảo mật không do tổ chức đáng tin cậy cấp";
                reason = "Chứng chỉ không đáng tin cậy";
                break;
            default:
                phrase = "có chứng chỉ bảo mật không hợp lệ";
                reason = "Chứng chỉ không hợp lệ";
                break;
        }
        String details = "Không có nút cho qua. Muốn vào trang này thì chờ chủ trang sửa chứng chỉ."
                + (clockHint ? " Nếu ngày giờ trên máy bị sai, hãy chỉnh lại rồi thử lại." : "");
        return new SafetyNotice(host == null ? "" : host, "Kết nối không an toàn",
                "Trang " + h + " " + phrase + ". Kẻ xấu có thể đọc hoặc sửa thông tin bạn gửi đi, như mật khẩu hay số thẻ.",
                "Lý do", reason, details, true, false, "Không an toàn");
    }

    /** Trang bị Google Safe Browsing báo nguy hiểm. */
    static SafetyNotice threat(String host, int threatType) {
        String h = hostOrThis(host);
        String title;
        String message;
        String kind;
        switch (threatType) {
            case THREAT_PHISHING:
                title = "Trang này có thể lừa đảo";
                message = "Google Safe Browsing báo trang " + h + " giả mạo hoặc chứa mã độc. Đừng nhập mật khẩu, số thẻ hay mã OTP vào đây.";
                kind = "Web lừa đảo (phishing)";
                break;
            case THREAT_MALWARE:
                title = "Trang này có thể chứa mã độc";
                message = "Google Safe Browsing báo trang " + h + " phát tán mã độc. Đừng tải hay mở bất cứ thứ gì từ đây.";
                kind = "Mã độc (malware)";
                break;
            case THREAT_UNWANTED_SOFTWARE:
                title = "Trang này có thể cài phần mềm không mong muốn";
                message = "Google Safe Browsing báo trang " + h + " cố cài phần mềm gây hại cho máy. Đừng tải hay mở bất cứ thứ gì từ đây.";
                kind = "Phần mềm không mong muốn";
                break;
            case THREAT_BILLING:
                title = "Trang này có thể tính phí gian lận";
                message = "Google Safe Browsing báo trang " + h + " lừa người dùng trả tiền. Đừng nhập thông tin thanh toán vào đây.";
                kind = "Tính phí gian lận";
                break;
            default:
                title = "Trang này bị báo là nguy hiểm";
                message = "Google Safe Browsing báo trang " + h + " không an toàn. Đừng nhập mật khẩu, số thẻ hay mã OTP vào đây.";
                kind = "Nguy hiểm (chưa rõ loại)";
                break;
        }
        return new SafetyNotice(host == null ? "" : host, title, message, "Loại cảnh báo", kind,
                "Cần Google Play Services trên máy. Không có nút cho qua.", false, true, "Nguy hiểm");
    }

    private static String hostOrThis(String host) {
        return host == null || host.trim().isEmpty() ? "này" : host.trim();
    }

    /** Trang http (không mã hóa) ở địa chỉ thật trên mạng thì đáng nhắc; địa chỉ nội bộ (localhost, mạng LAN) thì không. */
    static boolean httpWarns(String url) {
        if (url == null) return false;
        String lower = url.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("http://")) return false;
        String rest = lower.substring(7);
        int end = 0;
        while (end < rest.length()) {
            char c = rest.charAt(end);
            if (c == '/' || c == '?' || c == '#') break;
            end++;
        }
        String authority = rest.substring(0, end);
        int at = authority.lastIndexOf('@');
        if (at >= 0) authority = authority.substring(at + 1);
        int colon = authority.lastIndexOf(':');
        if (colon >= 0 && authority.indexOf(']') < colon) authority = authority.substring(0, colon);
        if (authority.isEmpty()) return false;
        return !isLocalHost(authority);
    }

    static boolean isLocalHost(String host) {
        String h = host.toLowerCase(Locale.ROOT);
        if (h.endsWith(".")) h = h.substring(0, h.length() - 1);
        if (h.equals("localhost") || h.endsWith(".localhost") || h.endsWith(".local") || h.endsWith(".lan")
                || h.equals("[::1]") || h.equals("::1")) return true;
        String[] p = h.split("\\.");
        if (p.length != 4) return false;
        int[] n = new int[4];
        for (int i = 0; i < 4; i++) {
            if (p[i].isEmpty() || p[i].length() > 3) return false;
            for (int k = 0; k < p[i].length(); k++) {
                if (p[i].charAt(k) < '0' || p[i].charAt(k) > '9') return false;
            }
            n[i] = Integer.parseInt(p[i]);
            if (n[i] > 255) return false;
        }
        return n[0] == 127 || n[0] == 10 || (n[0] == 192 && n[1] == 168) || (n[0] == 172 && n[1] >= 16 && n[1] <= 31)
                || (n[0] == 169 && n[1] == 254);
    }

    /** Đoạn JS trả 1 nếu trang có ô nhập mật khẩu, 0 nếu không. */
    static final String PASSWORD_FIELD_JS =
            "(function(){try{return document.querySelector('input[type=password]')?1:0;}catch(e){return 0;}})()";

    /** Kết quả của evaluateJavascript(PASSWORD_FIELD_JS) là chuỗi "1" khi có ô mật khẩu. */
    static boolean hasPasswordField(String jsResult) {
        return jsResult != null && jsResult.trim().equals("1");
    }
}
