package app.mocvideo;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Đoán video là nhạc hay phim/truyện để chọn tốc độ phát: nhạc luôn 1x, phim và truyện dùng tốc độ đã lưu.
 * Dựa vào danh mục YouTube, kênh "- Topic" và từ khóa trong tiêu đề. Từ khóa truyện/podcast thắng danh mục
 * (nhiều truyện audio được đăng vào danh mục Âm nhạc). Đoán sai thì người dùng sửa được từng video.
 */
final class MediaKind {
    private MediaKind() {
    }

    // Đã bỏ dấu, chữ thường, cách nhau bằng một dấu cách
    private static final String[] STORY_WORDS = {
            "truyen", "audiobook", "sach noi", "podcast", "thuyet minh", "tom tat", "ke chuyen", "radio", "review"
    };
    private static final Pattern STORY_NUMBER = Pattern.compile(" (?:tap|chuong|episode|ep) \\d+ ");
    private static final String[] MUSIC_WORDS = {
            "nhac", "official music video", "official mv", "mv", "music video", "lyrics", "lyric", "karaoke",
            "remix", "lofi", "lo fi", "official audio", "bai hat", "ca khuc", "full album", "album", "instrumental",
            "soundtrack", "ost", "acoustic", "concert", "nonstop", "dj", "edm", "ballad", "bolero", "feat", "ft"
    };

    /** Chữ thường, bỏ dấu tiếng Việt, ký tự lạ thành dấu cách, bao hai đầu bằng dấu cách để so khớp từ nguyên. */
    static String flat(String text) {
        if (text == null) return "  ";
        String s = Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").replace('đ', 'd').replaceAll("[^a-z0-9]+", " ").trim();
        return " " + s + " ";
    }

    private static boolean hasAny(String padded, String[] words) {
        for (String w : words) {
            if (padded.contains(" " + w + " ")) return true;
        }
        return false;
    }

    static boolean isMusic(String title, String category, String channel) {
        String t = flat(title);
        if (hasAny(t, STORY_WORDS) || STORY_NUMBER.matcher(t).find()) return false;
        String c = flat(category);
        if (c.equals(" music ") || c.equals(" am nhac ")) return true;
        if (flat(channel).endsWith(" topic ")) return true; // kênh nghệ sĩ do YouTube tự tạo
        return hasAny(t, MUSIC_WORDS);
    }
}
