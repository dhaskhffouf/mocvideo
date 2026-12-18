package app.mocvideo;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Nhật ký chẩn đoán ngắn của bản thử: giữ N dòng mới nhất trong bộ nhớ, để người dùng đọc và sao chép
 * (thông báo nổi bị cắt chữ). Chỉ là bộ đệm vòng, không dùng Android nên kiểm thử được.
 */
final class DiagLog {
    private final String[] lines;
    private final long[] times;
    private int next;
    private int count;

    DiagLog(int capacity) {
        int n = Math.max(1, capacity);
        lines = new String[n];
        times = new long[n];
    }

    synchronized void add(long timeMs, String text) {
        if (text == null) return;
        lines[next] = text;
        times[next] = timeMs;
        next = (next + 1) % lines.length;
        if (count < lines.length) count++;
    }

    synchronized int size() {
        return count;
    }

    synchronized void clear() {
        for (int i = 0; i < lines.length; i++) lines[i] = null;
        next = 0;
        count = 0;
    }

    /** Mỗi dòng "HH:mm:ss nội dung", dòng mới nhất ở trên cùng. Rỗng nếu chưa có gì. */
    synchronized String dump(TimeZone zone) {
        SimpleDateFormat fmt = new SimpleDateFormat("HH:mm:ss", Locale.US);
        fmt.setTimeZone(zone);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < count; i++) {
            int at = (next - 1 - i + lines.length * 2) % lines.length;
            if (out.length() > 0) out.append('\n');
            out.append(fmt.format(new Date(times[at]))).append(' ').append(lines[at]);
        }
        return out.toString();
    }
}
