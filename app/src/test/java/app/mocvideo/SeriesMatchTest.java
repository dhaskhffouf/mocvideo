package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Set;

import org.junit.Test;

public class SeriesMatchTest {

    private static final String CURRENT_NO_NUMBER =
            "Phim Mới Siêu Hài hước : Cuộc sống của Sư muội Pin – Em Bé được cưng chiều";

    @Test
    public void keywordsDropNumbersHashtagsAccentsAndCommonWords() {
        Set<String> k = SeriesMatch.keywords(
                "Phim Mới Siêu Hài hước P6: Cuộc sống của Sư muội Pin – Em Bé được cưng chiều 😘 #xemgihomnay");
        assertTrue(k.contains("su"));
        assertTrue(k.contains("muoi"));
        assertTrue(k.contains("pin"));
        assertTrue(k.contains("cuoc"));
        assertFalse(k.contains("p6"));
        assertFalse(k.contains("6"));
        assertFalse(k.contains("phim"));
        assertFalse(k.contains("xemgihomnay"));
        assertFalse(k.contains("cua"));
    }

    @Test
    public void episodeNumberPositionDoesNotMatter() {
        assertEquals(SeriesMatch.STRONG, SeriesMatch.level(CURRENT_NO_NUMBER,
                "Phim Mới Siêu Hài hước P6: Cuộc sống của Sư muội Pin – Em Bé được cưng chiều"));
        assertEquals(SeriesMatch.STRONG, SeriesMatch.level(CURRENT_NO_NUMBER,
                "Phim Mới Siêu Hài hước : Cuộc sống của Sư muội Pin – Em Bé được cưng chiều P7 #xemgihomnay"));
        assertEquals(SeriesMatch.STRONG, SeriesMatch.level(CURRENT_NO_NUMBER,
                "P8 Phim Mới Siêu Hài hước : Cuộc sống của Sư muội Pin – Em Bé được cưng chiều"));
        assertEquals(SeriesMatch.STRONG, SeriesMatch.level(CURRENT_NO_NUMBER,
                "Cuộc sống của Sư muội Pin – Em Bé được cưng chiều (Tập 3) | Phim Mới Siêu Hài hước"));
    }

    @Test
    public void truncatedOrReorderedTitleStillMatches() {
        // tiêu đề tập khác bị cắt ngắn hoặc đảo thứ tự các vế
        assertEquals(SeriesMatch.STRONG, SeriesMatch.level(CURRENT_NO_NUMBER,
                "Sư muội Pin - Em Bé được cưng chiều P2 | Cuộc sống"));
        assertEquals(SeriesMatch.STRONG, SeriesMatch.level(CURRENT_NO_NUMBER,
                "Em Bé được cưng chiều: Cuộc sống của Sư muội Pin P9 #hoathinh"));
    }

    @Test
    public void filmNameBuriedInADifferentlyWordedTitleIsOnlyWeak() {
        assertEquals(SeriesMatch.WEAK, SeriesMatch.level(CURRENT_NO_NUMBER,
                "P4 Bộ này xem phải nói là đã luôn 😄 hài quặn ruột luôn á các SẾP like for | Cuộc sống của Sư muội Pin"));
    }

    @Test
    public void otherFilmFromTheSameChannelIsNotMatched() {
        assertEquals(SeriesMatch.NONE, SeriesMatch.level(CURRENT_NO_NUMBER,
                "Phim Mới Siêu Hài hước P3: Ông chủ tiệm bánh bao"));
        assertEquals(SeriesMatch.NONE, SeriesMatch.level(CURRENT_NO_NUMBER,
                "Review Phim hay : Vua và hoàng hậu núi Cương Thành 😘#xemgihomnay #phim"));
    }

    @Test
    public void tooFewDistinctiveWordsNeverMatch() {
        assertEquals(SeriesMatch.NONE, SeriesMatch.level("Phim Hay Tập 3", "Phim Hay Tập 4"));
        assertEquals(SeriesMatch.NONE, SeriesMatch.level("Pin P1", "Pin P2"));
    }

    @Test
    public void nullAndEmptyAreSafe() {
        assertEquals(SeriesMatch.NONE, SeriesMatch.level(null, null));
        assertEquals(SeriesMatch.NONE, SeriesMatch.level("", CURRENT_NO_NUMBER));
        assertTrue(SeriesMatch.keywords(null).isEmpty());
    }
}
