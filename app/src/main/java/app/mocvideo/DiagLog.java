package app.mocvideo;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Nhật ký chẩn đoán ngắn của bản thử: giữ N dòng mới nhất trong bộ nhớ, để người dùng đọc và sao chép
 * (thông báo nổi bị cắt chữ). Là bộ đệm vòng, không dùng Android nên kiểm thử được.
 *
 * <p>Có thể gắn thêm một file ({@link #attach}): mỗi dòng ghi vào bộ nhớ cũng được ghi nối vào file ngay, và lần
 * gắn đầu tiên nạp lại các dòng cũ từ file. Nhờ vậy app bị hệ thống tắt hẳn rồi mở lại vẫn còn nhật ký trước đó.
 * Lỗi đọc/ghi file không bao giờ làm hỏng app, chỉ là không lưu được.
 */
final class DiagLog {
    /** File dài quá mức này thì ghi lại gọn từ các dòng đang giữ trong bộ nhớ. */
    static final long MAX_FILE_BYTES = 120_000L;
    /** Một dòng dài quá mức này bị cắt khi lưu file (chặn dòng lỗi làm file phình to). */
    static final int MAX_LINE_CHARS = 2000;

    private final String[] lines;
    private final long[] times;
    private int next;
    private int count;
    private File file;
    private long fileBytes;

    DiagLog(int capacity) {
        int n = Math.max(1, capacity);
        lines = new String[n];
        times = new long[n];
    }

    synchronized void add(long timeMs, String text) {
        if (text == null) return;
        put(timeMs, text);
        if (file != null) appendToFile(timeMs, text);
    }

    synchronized int size() {
        return count;
    }

    /** Xóa hết dòng trong bộ nhớ và trong file (nếu đã gắn). */
    synchronized void clear() {
        for (int i = 0; i < lines.length; i++) lines[i] = null;
        next = 0;
        count = 0;
        if (file != null) writeAll();
    }

    /**
     * Gắn file lưu. Chỉ có tác dụng ở lần gọi đầu tiên của tiến trình (gọi lại khi màn hình được dựng lại thì bỏ
     * qua, để không nạp trùng): lần đó nạp các dòng cũ trong file vào bộ nhớ.
     *
     * @return số dòng cũ vừa nạp, hoặc -1 nếu đã gắn từ trước
     */
    synchronized int attach(File target) {
        if (target == null || file != null) return -1;
        file = target;
        int loaded = 0;
        long bytes = 0;
        try {
            if (target.isFile()) {
                bytes = target.length();
                BufferedReader in = new BufferedReader(new InputStreamReader(new FileInputStream(target), "UTF-8"));
                try {
                    String row;
                    while ((row = in.readLine()) != null) {
                        int tab = row.indexOf('\t');
                        if (tab <= 0) continue;
                        long time;
                        try {
                            time = Long.parseLong(row.substring(0, tab));
                        } catch (NumberFormatException e) {
                            continue;
                        }
                        put(time, unescape(row.substring(tab + 1)));
                        loaded++;
                    }
                } finally {
                    in.close();
                }
            }
        } catch (IOException ignored) {
            // đọc hỏng giữa chừng: giữ những dòng đã nạp được
        }
        fileBytes = bytes;
        if (bytes > MAX_FILE_BYTES) writeAll();
        return loaded;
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

    private void put(long timeMs, String text) {
        lines[next] = text;
        times[next] = timeMs;
        next = (next + 1) % lines.length;
        if (count < lines.length) count++;
    }

    private void appendToFile(long timeMs, String text) {
        try {
            byte[] row = row(timeMs, text);
            FileOutputStream out = new FileOutputStream(file, true);
            try {
                out.write(row);
            } finally {
                out.close();
            }
            fileBytes += row.length;
            if (fileBytes > MAX_FILE_BYTES) writeAll();
        } catch (IOException ignored) {
            // không lưu được thì thôi, nhật ký trong bộ nhớ vẫn còn
        }
    }

    /** Ghi lại cả file từ các dòng đang giữ (cũ nhất trước). */
    private void writeAll() {
        try {
            FileOutputStream out = new FileOutputStream(file, false);
            long bytes = 0;
            try {
                for (int i = count - 1; i >= 0; i--) {
                    int at = (next - 1 - i + lines.length * 2) % lines.length;
                    byte[] row = row(times[at], lines[at]);
                    out.write(row);
                    bytes += row.length;
                }
            } finally {
                out.close();
            }
            fileBytes = bytes;
        } catch (IOException ignored) {
            fileBytes = 0;
        }
    }

    private static byte[] row(long timeMs, String text) {
        String cut = text.length() > MAX_LINE_CHARS ? text.substring(0, MAX_LINE_CHARS) : text;
        try {
            return (timeMs + "\t" + escape(cut) + "\n").getBytes("UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e); // UTF-8 luôn có
        }
    }

    /** Xuống dòng và dấu gạch chéo ngược được thay để mỗi bản ghi nằm gọn trên một dòng của file. */
    static String escape(String text) {
        StringBuilder out = new StringBuilder(text.length() + 8);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\') out.append("\\\\");
            else if (c == '\n') out.append("\\n");
            else if (c == '\r') out.append("\\r");
            else out.append(c);
        }
        return out.toString();
    }

    static String unescape(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\' && i + 1 < text.length()) {
                char n = text.charAt(++i);
                if (n == 'n') out.append('\n');
                else if (n == 'r') out.append('\r');
                else out.append(n);
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }
}
