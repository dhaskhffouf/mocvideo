package app.mocvideo;

import java.util.Locale;

/**
 * Bản thử: đếm các yêu cầu quảng cáo mà trình phát YouTube trong app đã chặn (xem YtExtractor.isAdRequest), theo từng loại,
 * để kiểm chứng điều nghi ngờ rằng quảng cáo chạy khoảng 10 giây vì video quảng cáo bị chặn. Chỉ lưu số đếm, tuyệt đối
 * không lưu đường dẫn. An toàn khi gọi từ nhiều luồng (shouldInterceptRequest chạy ngoài luồng giao diện).
 */
final class AdRequestCount {
    /** Tên các loại. Một đường dẫn có thể thuộc nhiều loại cùng lúc (ví dụ vừa có oad vừa có ctier). */
    static final String[] NAMES = {"doubleclick", "pagead", "stats/ads", "ptracking", "oad", "ctier"};

    private final int[] counts = new int[NAMES.length];
    private int total;

    /** Các loại mà đường dẫn này thuộc về (rỗng nếu không phải yêu cầu quảng cáo). Có cùng điều kiện với isAdRequest. */
    static boolean[] categories(String url) {
        boolean[] r = new boolean[NAMES.length];
        if (url == null) return r;
        String u = url.toLowerCase(Locale.ROOT);
        r[0] = u.contains("doubleclick.net");
        r[1] = u.contains("googlesyndication.com") || u.contains("googleadservices.com") || u.contains("/pagead/");
        r[2] = u.contains("/api/stats/ads");
        r[3] = u.contains("/ptracking");
        r[4] = u.contains("&oad=") || u.contains("?oad=");
        r[5] = u.contains("ctier=l");
        return r;
    }

    /** Ghi nhận một yêu cầu quảng cáo vừa bị chặn. Chỉ giữ số đếm. */
    synchronized void add(String url) {
        boolean[] c = categories(url);
        boolean any = false;
        for (int i = 0; i < c.length; i++) {
            if (c[i]) {
                counts[i]++;
                any = true;
            }
        }
        if (any) total++;
    }

    synchronized int total() {
        return total;
    }

    /** Xem số đếm hiện tại, không xóa. */
    synchronized String peek() {
        return describe();
    }

    /** Lấy số đếm rồi xóa để đếm lại từ đầu. */
    synchronized String takeAndReset() {
        String s = describe();
        reset();
        return s;
    }

    synchronized void reset() {
        for (int i = 0; i < counts.length; i++) counts[i] = 0;
        total = 0;
    }

    private String describe() {
        if (total == 0) return "chưa chặn yêu cầu quảng cáo nào";
        StringBuilder sb = new StringBuilder("đã chặn ").append(total).append(" yêu cầu quảng cáo (");
        boolean first = true;
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] == 0) continue;
            if (!first) sb.append(", ");
            sb.append(NAMES[i]).append(' ').append(counts[i]);
            first = false;
        }
        return sb.append(')').toString();
    }
}
