package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MediaKindTest {

    private static boolean music(String title) {
        return MediaKind.isMusic(title, null, null);
    }

    @Test
    public void flatRemovesAccentsAndPunctuation() {
        assertEquals(" nhac tre dep ", MediaKind.flat("Nhạc Trẻ  Đẹp!"));
        assertEquals("  ", MediaKind.flat(null));
    }

    @Test
    public void recognisesSongsByTitle() {
        assertTrue(music("Sơn Tùng M-TP | CHÚNG TA CỦA HIỆN TẠI | Official Music Video"));
        assertTrue(music("Nhạc Lofi Chill Học Bài Làm Việc"));
        assertTrue(music("Em Của Ngày Hôm Qua (Lyrics)"));
        assertTrue(music("Chạy Ngay Đi [MV]"));
        assertTrue(music("Top 20 bài hát hay nhất 2026"));
        assertTrue(music("Karaoke Tình Ca Beat Chuẩn"));
        assertTrue(music("NONSTOP DJ Vinahouse 2026"));
        assertTrue(music("Nhạc phim Hàn Quốc hay nhất"));
        assertTrue(music("Hoa Hải Đường - Jack ft. K-ICM"));
    }

    @Test
    public void storiesAndFilmsAreNotMusic() {
        assertFalse(music("Phim Hay Tập 3"));
        assertFalse(music("Truyện Audio Đô Thị Tập 12"));
        assertFalse(music("Truyện ma có nhạc nền rùng rợn"));
        assertFalse(music("Sách nói Đắc Nhân Tâm"));
        assertFalse(music("Podcast về nhạc Việt"));
        assertFalse(music("Review phim ca nhạc mới"));
        assertFalse(music("Phim Trung Quốc Ep 12 thuyết minh"));
        assertFalse(music("Cách làm bánh mì tại nhà"));
        assertFalse(music("Rạp chiếu phim cuối tuần"));
        assertFalse(music("Chương 45 - Tiên Nghịch"));
    }

    @Test
    public void youtubeMusicCategoryCounts() {
        assertTrue(MediaKind.isMusic("Bài gì đó", "Music", null));
        assertTrue(MediaKind.isMusic("Bài gì đó", "Âm nhạc", null));
        assertFalse(MediaKind.isMusic("Bài gì đó", "Entertainment", null));
        assertFalse(MediaKind.isMusic("Bài gì đó", "Giải trí", null));
    }

    @Test
    public void storyWordsBeatMusicCategory() {
        assertFalse(MediaKind.isMusic("Truyện ma Tập 5", "Music", null));
        assertFalse(MediaKind.isMusic("Sách nói Nhà Giả Kim", "Âm nhạc", "Kênh sách"));
    }

    @Test
    public void topicChannelsAreMusic() {
        assertTrue(MediaKind.isMusic("Tên gì đó", null, "Sơn Tùng M-TP - Topic"));
        assertFalse(MediaKind.isMusic("Tên gì đó", null, "Kênh Topical"));
    }

    @Test
    public void nullsAreSafe() {
        assertFalse(MediaKind.isMusic(null, null, null));
        assertFalse(MediaKind.isMusic("", "", ""));
        assertTrue(MediaKind.isMusic(null, "Music", null));
    }
}
