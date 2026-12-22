package app.mocvideo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Giây bắt đầu nằm trong link video: đọc ra khi mở link, và gắn vào khi sao chép link của video đang xem
 * (để mở ở app khác thì phát tiếp đúng chỗ). Không dùng Android nên kiểm thử được.
 *
 * <p>YouTube dùng {@code t=48s}, {@code t=1m30s}, {@code start=48}, {@code time_continue=48}, hoặc {@code #t=48}.
 * Trang khác (Facebook) chỉ nhận {@code t}.
 */
final class LinkTime {
    private LinkTime() {
    }

    /** Dưới mức này thì link không kèm giây (mới bắt đầu xem, kèm vào cũng vô nghĩa). */
    static final long MIN_SHARE_MS = 2000;
    /** Giây lớn hơn mức này (100 giờ) coi là link hỏng, không dùng. */
    private static final long MAX_SECONDS = 360_000L;

    private static final Pattern CLOCK = Pattern.compile("^(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s)?$", Pattern.CASE_INSENSITIVE);

    /** Số mili-giây bắt đầu ghi trong link, hoặc -1 nếu không có hoặc không đọc được. */
    static long startMs(String url) {
        if (url == null) return -1;
        boolean youtube = YtExtractor.isYouTubeUrl(url);
        int hash = url.indexOf('#');
        String beforeHash = hash >= 0 ? url.substring(0, hash) : url;
        int q = beforeHash.indexOf('?');
        if (q >= 0) {
            long v = fromQuery(beforeHash.substring(q + 1), youtube);
            if (v >= 0) return v;
        }
        if (youtube && hash >= 0) return fromQuery(url.substring(hash + 1), true);
        return -1;
    }

    private static long fromQuery(String query, boolean youtube) {
        for (String part : query.split("&")) {
            int eq = part.indexOf('=');
            if (eq <= 0) continue;
            String name = part.substring(0, eq).toLowerCase(Locale.ROOT);
            boolean known = name.equals("t") || (youtube && (name.equals("start") || name.equals("time_continue")));
            if (!known) continue;
            long seconds = parseSeconds(part.substring(eq + 1));
            if (seconds >= 0) return seconds * 1000L;
        }
        return -1;
    }

    /** "48", "48s", "1m30s", "1h2m3s" thành số giây; -1 nếu không đúng dạng. */
    static long parseSeconds(String value) {
        if (value == null) return -1;
        String v = value.trim();
        if (v.isEmpty() || v.length() > 12) return -1;
        long seconds;
        try {
            if (v.matches("\\d+")) {
                seconds = Long.parseLong(v);
            } else {
                Matcher m = CLOCK.matcher(v);
                if (!m.matches()) return -1;
                long h = m.group(1) == null ? 0 : Long.parseLong(m.group(1));
                long mi = m.group(2) == null ? 0 : Long.parseLong(m.group(2));
                long s = m.group(3) == null ? 0 : Long.parseLong(m.group(3));
                seconds = h * 3600 + mi * 60 + s;
            }
        } catch (NumberFormatException e) {
            return -1;
        }
        return seconds > MAX_SECONDS ? -1 : seconds;
    }

    /**
     * Link để chia sẻ: YouTube dựng gọn {@code https://www.youtube.com/watch?v=ID&t=48s}; trang khác giữ link gốc,
     * bỏ giây cũ (nếu có) rồi gắn {@code t=48}. Dưới {@link #MIN_SHARE_MS} thì không gắn giây.
     * Trả null nếu {@code url} không phải link http/https.
     */
    static String shareLink(String url, long positionMs) {
        if (url == null) return null;
        String lower = url.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return null;
        long seconds = positionMs >= MIN_SHARE_MS ? positionMs / 1000L : -1;
        if (YtExtractor.isYouTubeUrl(url)) {
            String id = YtExtractor.videoIdFromUrl(url);
            if (id != null) {
                return "https://www.youtube.com/watch?v=" + id + (seconds >= 0 ? "&t=" + seconds + "s" : "");
            }
        }
        return withTime(url, seconds);
    }

    private static String withTime(String url, long seconds) {
        int hash = url.indexOf('#');
        String fragment = hash >= 0 ? url.substring(hash) : "";
        String beforeHash = hash >= 0 ? url.substring(0, hash) : url;
        if (fragment.toLowerCase(Locale.ROOT).startsWith("#t=")) fragment = "";
        int q = beforeHash.indexOf('?');
        String base = q >= 0 ? beforeHash.substring(0, q) : beforeHash;
        List<String> kept = new ArrayList<String>();
        if (q >= 0) {
            for (String part : beforeHash.substring(q + 1).split("&")) {
                if (part.isEmpty()) continue;
                int eq = part.indexOf('=');
                String name = (eq >= 0 ? part.substring(0, eq) : part).toLowerCase(Locale.ROOT);
                if (name.equals("t")) continue;
                kept.add(part);
            }
        }
        if (seconds >= 0) kept.add("t=" + seconds);
        StringBuilder out = new StringBuilder(base);
        for (int i = 0; i < kept.size(); i++) out.append(i == 0 ? '?' : '&').append(kept.get(i));
        return out.append(fragment).toString();
    }
}
