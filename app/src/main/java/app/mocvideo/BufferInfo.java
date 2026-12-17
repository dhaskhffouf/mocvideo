package app.mocvideo;

import java.util.Locale;

/**
 * Dòng chữ nhỏ dưới vòng quay khi video đang đệm lâu: mức đang phát, tốc độ tải thật trong lúc đợi và số giây đã đợi.
 * Chỉ để biết đệm lâu là do đâu (tải chậm hay không tải được gì), không đổi cách phát.
 */
final class BufferInfo {

    /** Đợi ngắn hơn mức này thì chưa hiện gì, để lúc đệm thoáng qua không nháy chữ. */
    static final long SHOW_AFTER_MS = 2000;

    private BufferInfo() {
    }

    /** Tốc độ trung bình (bit/giây) của {@code bytes} byte tải trong {@code elapsedMs}; 0 nếu chưa có thời gian. */
    static long bitsPerSecond(long bytes, long elapsedMs) {
        if (bytes <= 0 || elapsedMs <= 0) return 0;
        return bytes * 8000L / elapsedMs;
    }

    /** Ví dụ "1,8 Mbps"; dưới 0,05 Mbps thì ghi "0 Mbps" (hầu như không tải được gì). */
    static String speed(long bitsPerSecond) {
        if (bitsPerSecond < 50000) return "0 Mbps";
        return String.format(Locale.US, "%.1f", bitsPerSecond / 1000000.0).replace('.', ',') + " Mbps";
    }

    /**
     * Ví dụ "Đang đệm 1080p · tải 1,8 Mbps · đợi 6 giây".
     *
     * @param quality    mức đang phát (null hoặc rỗng thì bỏ qua)
     * @param bytes      số byte đã tải từ mạng kể từ lúc bắt đầu đợi
     * @param waitedMs   đã đợi bao lâu
     */
    static String format(String quality, long bytes, long waitedMs) {
        StringBuilder sb = new StringBuilder("Đang đệm");
        if (quality != null && !quality.isEmpty()) sb.append(' ').append(quality);
        sb.append(" · tải ").append(speed(bitsPerSecond(bytes, waitedMs)));
        sb.append(" · đợi ").append(Math.max(0, waitedMs) / 1000).append(" giây");
        return sb.toString();
    }
}
