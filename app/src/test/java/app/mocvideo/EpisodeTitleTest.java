package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class EpisodeTitleTest {

    private static EpisodeTitle p(String title) {
        return EpisodeTitle.parse(title);
    }

    // ---------- số tập ----------

    @Test
    public void episodeWords() {
        String[] titles = {
                "Phim Hay Tập 5", "Phim Hay Tập 05", "Phim Hay TẬP 5", "Phim Hay tap 5", "Phim Hay Ep5",
                "Phim Hay EP.05", "Phim Hay Episode 5", "Phim Hay E05", "Phim Hay P5", "Phim Hay Pt.5",
                "Phim Hay Part 5", "Phim Hay Phần 5", "Phim Hay Chương 5", "Phim Hay Chap 5", "Phim Hay Chapter 5",
                "Phim Hay Hồi 5", "Phim Hay #5", "Phim Hay (5)", "Phim Hay [5]", "Phim Hay 【5】",
                "Phim Hay [5/30]", "Phim Hay Tập 5/30", "Phim Hay #tap5", "Phim Hay #ep5"
        };
        for (String t : titles) {
            assertEquals(t, 5, p(t).episode);
            assertEquals(t, 5, p(t).episodeEnd);
            assertEquals(t, "Phim Hay", p(t).base);
        }
    }

    @Test
    public void episodeAtStartOfTitle() {
        assertEquals(3, p("P3 Bộ này xem phải nói là đã luôn hài quặn ruột").episode);
        assertTrue(p("P3 Bộ này xem phải nói là đã luôn hài quặn ruột").base.startsWith("Bộ này xem phải"));
        assertEquals("Phim Hay", p("Tập 05 Phim Hay").base);
        assertEquals(5, p("Tập 05 | Phim Hay").episode);
        assertEquals("Phim Hay", p("Tập 05 | Phim Hay").base);
    }

    @Test
    public void episodeWithSurroundingNoise() {
        EpisodeTitle t = p("Phim Hay 😍 Tập 5 🔥 Thuyết minh #phimhay #xemgihomnay");
        assertEquals(5, t.episode);
        assertEquals("Phim Hay", t.base);
        t = p("1.2K views | Phim Hay Tập 3");
        assertEquals(3, t.episode);
        assertEquals("Phim Hay", t.base);
    }

    @Test
    public void totalAndFinalFromFraction() {
        EpisodeTitle t = p("Phim Hay [5/30]");
        assertEquals(5, t.episode);
        assertEquals(30, t.total);
        assertFalse(t.finalEp);
        t = p("Phim Hay Tập 30/30");
        assertEquals(30, t.episode);
        assertEquals(30, t.total);
        assertTrue(t.finalEp);
        assertTrue(p("Phim Hay [30/30]").finalEp);
        // 5/30 ở cuối tiêu đề, tổng > 12 nên không phải ngày tháng
        assertEquals(5, p("Phim Hay 5/30").episode);
        // ngày tháng không phải số tập
        assertEquals(-1, p("Phim Hay 14/12").episode);
        assertEquals(-1, p("Phim Hay 5/12").episode);
    }

    // ---------- khoảng tập ----------

    @Test
    public void rangeInBrackets() {
        EpisodeTitle t = p("《Tập 1 - 30》 Bế Quan Mười Vạn Năm, Xuất Quan Lại Bị Tà…");
        assertEquals(1, t.episode);
        assertEquals(30, t.episodeEnd);
        assertTrue(t.isRange());
        assertTrue(t.base.startsWith("Bế Quan Mười Vạn Năm"));
        assertFalse(t.finalEp);

        EpisodeTitle next = p("《Tập 31 - 60》 Bế Quan Mười Vạn Năm, Xuất Quan Lại Bị Tà Thần Truy Sát");
        assertEquals(31, next.episode);
        assertEquals(60, next.episodeEnd);
        assertTrue(next.isLaterThan(t));
        assertTrue(next.isExactNextOf(t));
        assertEquals(0, next.missingAfter(t));
        assertTrue(t.base.length() > 10);
        assertTrue(next.base.startsWith(t.base) || t.base.startsWith(next.base));
    }

    @Test
    public void rangeWrittenInOtherWays() {
        assertEquals(30, p("Phim Hay Tập 1-30").episodeEnd);
        assertEquals(60, p("Phim Hay Tập 31 đến 60").episodeEnd);
        assertEquals(31, p("Phim Hay Tập 31 đến 60").episode);
        assertEquals(10, p("Phim Hay Tập 5 - 10 | Full").episodeEnd);
        assertEquals(6, p("Phim Hay Tập 5-6").episodeEnd);
    }

    @Test
    public void numberAfterDashInsideTitleIsNotARange() {
        EpisodeTitle t = p("Tập 5 - 9 Nữ Đế Tranh Sủng Ta");
        assertEquals(5, t.episode);
        assertEquals(5, t.episodeEnd);
        assertFalse(t.isRange());
        assertTrue(t.base.startsWith("9 Nữ Đế"));
        // ngày tháng sau số tập
        assertEquals(5, p("Phim Hay Tập 5-12-2024").episodeEnd);
    }

    @Test
    public void overlappingOrEarlierRangeIsNotNext() {
        EpisodeTitle cur = p("Phim Hay Tập 5");
        assertFalse(p("Phim Hay Tập 1 - 30").isLaterThan(cur));
        assertTrue(p("Phim Hay Tập 31 - 60").isLaterThan(cur));
        assertFalse(p("Phim Hay Tập 31 - 60").isExactNextOf(cur));
        assertEquals(25, p("Phim Hay Tập 31 - 60").missingAfter(cur));
    }

    // ---------- mùa ----------

    @Test
    public void seasonAndEpisode() {
        String[] titles = {
                "Phim Hay Mùa 2 Tập 5", "Phim Hay Season 2 Ep 5", "Phim Hay S2E5", "Phim Hay S02 E05",
                "Phim Hay Phần 2 Tập 5", "Mùa 2 Tập 5 Phim Hay", "Phim Hay S2 Ep.5", "Phim Hay Season 2 - Episode 5"
        };
        for (String t : titles) {
            assertEquals(t, 2, p(t).season);
            assertEquals(t, 5, p(t).episode);
            assertEquals(t, "Phim Hay", p(t).base);
        }
    }

    @Test
    public void phanAloneIsEpisodeNotSeason() {
        EpisodeTitle t = p("Phim Hay - Phần 2 #phim");
        assertEquals(0, t.season);
        assertEquals(2, t.episode);
        assertEquals("Phim Hay", t.base);
    }

    @Test
    public void seasonOnlyComparedWhenBothHaveOne() {
        EpisodeTitle cur = p("Phim Hay Mùa 1 Tập 30");
        EpisodeTitle nextSeason = p("Phim Hay Mùa 2 Tập 1");
        EpisodeTitle sameSeasonNext = p("Phim Hay Mùa 1 Tập 31");
        EpisodeTitle noSeason = p("Phim Hay Tập 31");
        EpisodeTitle oldSeason = p("Phim Hay Mùa 1 Tập 40");
        assertTrue(nextSeason.isLaterThan(cur));
        assertTrue(sameSeasonNext.isLaterThan(cur));
        assertTrue(noSeason.isLaterThan(cur));
        assertTrue(sameSeasonNext.isExactNextOf(cur));
        assertTrue(noSeason.isExactNextOf(cur));
        assertFalse(nextSeason.isExactNextOf(cur)); // mùa sau chỉ là "tiếp" khi tập này là tập cuối
        assertTrue(oldSeason.isLaterThan(cur));
        // mùa 2 tập 1 không phải tập sau mùa 3 tập 5
        assertFalse(nextSeason.isLaterThan(p("Phim Hay Mùa 3 Tập 5")));
        // tập 1 của mùa 2 đứng sau tập cuối của mùa 1
        EpisodeTitle last = p("Phim Hay Mùa 1 Tập 30 Tập cuối");
        assertTrue(last.finalEp);
        assertTrue(nextSeason.isExactNextOf(last));
    }

    // ---------- tập cuối ----------

    @Test
    public void finalEpisodeMarkers() {
        String[] finals = {
                "Phim Hay Tập cuối", "Phim Hay Tập Cuối Cùng", "Phim Hay Phần cuối", "Phim Hay Final Episode",
                "Phim Hay Last Episode", "Phim Hay (End)", "Phim Hay [END]", "Phim Hay Tập 30 END",
                "Phim Hay Tập 30 - End", "Phim Hay Ep Final", "Phim Hay Season Finale", "Phim Hay #tapcuoi",
                "Phim Hay Tập 30 (Tập cuối)", "phim hay tap cuoi"
        };
        for (String t : finals) {
            assertTrue(t, p(t).finalEp);
            assertTrue(t, p(t).base.toLowerCase().startsWith("phim hay"));
        }
    }

    @Test
    public void notFinal() {
        String[] notFinals = {
                "Làm gì vào cuối tuần", "Tập cuối tuần này vui lắm", "Phim Hay Phần cuối năm", "Cuối cùng cô ấy cũng đến",
                "Phim Hay Tập cười vỡ bụng", "Phim Hay Tập 5", "Final Fantasy review", "The endless road",
                "Phim hay nhất cuối năm 2024", "Phim Hay Tập 5 Hết giờ"
        };
        for (String t : notFinals) {
            assertFalse(t, p(t).finalEp);
        }
    }

    @Test
    public void finalEpisodeKeepsItsNumber() {
        EpisodeTitle t = p("Phim Hay Tập 30 (Tập cuối)");
        assertEquals(30, t.episode);
        assertTrue(t.finalEp);
        assertEquals(-1, p("Phim Hay Tập cuối").episode);
    }

    // ---------- số không phải số tập ----------

    @Test
    public void numbersThatAreNotEpisodes() {
        String[] titles = {
                "Thiên Kim Thật Phát Điên, Cả Kinh Thành Run Sợ #revie…",
                "5 plugin AI nên cài cho Claude Code ngay bây giờ 🚀 • Free…",
                "Bộ Này Xem Cười Vl ! Ta Chỉ Muốn Tỏ Tình Thất Bại Để Nh…",
                "Bộ này đánh đấm đỉnh thật ! | Kaiser Katex",
                "19 GIỜ THỎA MÃN | 9 Nữ Đế Tranh Sủng Ta - Nhưng Ta Chỉ…",
                "Top 10 phim hay nhất 2024 quay 4K",
                "Phim Hay 1080p Vietsub",
                "Hỏi 5 câu về phim",
                "Phim Hay (2024)",
                "Step 5 làm nên điều khác biệt",
                "Galaxy S23 Ultra review 12 tháng",
                "Phim Hay 2 giờ 30 phút"
        };
        for (String t : titles) {
            EpisodeTitle e = p(t);
            assertEquals(t, -1, e.episode);
            assertFalse(t, e.finalEp);
        }
    }

    @Test
    public void screenshotTitlesGiveSensibleBase() {
        // tên gốc bị cắt ở 45 ký tự; hashtag bị cắt dở "#revie…" không lọt vào tên
        String thienKim = p("Thiên Kim Thật Phát Điên, Cả Kinh Thành Run Sợ #revie…").base;
        assertTrue(thienKim, thienKim.startsWith("Thiên Kim Thật Phát Điên, Cả Kinh Thành Run S"));
        assertFalse(thienKim.contains("#"));
        assertTrue(p("Bộ Này Xem Cười Vl ! Ta Chỉ Muốn Tỏ Tình Thất Bại Để Nh…").base.startsWith("Bộ Này Xem Cười Vl"));
        assertTrue(p("Bộ này đánh đấm đỉnh thật ! | Kaiser Katex").base.startsWith("Bộ này đánh đấm"));
    }

    @Test
    public void accentlessTitle() {
        EpisodeTitle t = p("phim hay hoi 5");
        assertEquals(5, t.episode);
        // có dấu thì "hỏi" không phải "hồi"
        assertEquals(-1, p("Phim hay hỏi 5").episode);
    }

    // ---------- so sánh ----------

    @Test
    public void laterExactAndMissing() {
        EpisodeTitle cur = p("Phim Hay Tập 5");
        assertTrue(p("Phim Hay Tập 6").isExactNextOf(cur));
        assertEquals(0, p("Phim Hay Tập 6").missingAfter(cur));
        assertFalse(p("Phim Hay Tập 7").isExactNextOf(cur));
        assertTrue(p("Phim Hay Tập 7").isLaterThan(cur));
        assertEquals(1, p("Phim Hay Tập 7").missingAfter(cur));
        assertEquals(4, p("Phim Hay Tập 10").missingAfter(cur));
        assertFalse(p("Phim Hay Tập 4").isLaterThan(cur));
        assertFalse(p("Phim Hay Tập 5").isLaterThan(cur));
        assertFalse(p("Phim Hay Tập cuối").isLaterThan(cur)); // không có số: không so được
        assertEquals(0, p("Phim Hay Tập cuối").missingAfter(cur));
    }

    @Test
    public void currentWithoutNumberAcceptsAnyNumberedEpisode() {
        EpisodeTitle cur = p("Phim Hay Full");
        assertTrue(p("Phim Hay Tập 2").isLaterThan(cur));
        assertFalse(p("Phim Hay Tập 2").isExactNextOf(cur));
        assertEquals(0, p("Phim Hay Tập 9").missingAfter(cur));
    }

    @Test
    public void orderKeySortsSeasonThenEpisode() {
        assertTrue(p("Phim Hay Mùa 1 Tập 30").orderKey(0) < p("Phim Hay Mùa 2 Tập 1").orderKey(0));
        assertTrue(p("Phim Hay Tập 2").orderKey(0) < p("Phim Hay Tập 10").orderKey(0));
        assertEquals(Long.MAX_VALUE, p("Phim Hay Tập cuối").orderKey(0));
        // tập không ghi mùa được coi cùng mùa với tập đang xem
        assertEquals(p("Phim Hay Mùa 2 Tập 5").orderKey(0), p("Phim Hay Tập 5").orderKey(2));
    }

    // ---------- tiện ích ----------

    @Test
    public void nullAndEmpty() {
        assertEquals(-1, EpisodeTitle.parse(null).episode);
        assertEquals(-1, EpisodeTitle.parse("").episode);
        assertEquals("", EpisodeTitle.baseOf(null));
        assertEquals(-1, EpisodeTitle.partOf("   "));
    }

    @Test
    public void removeMarkersKeepsLengthAndDropsNumbers() {
        String t = "Phim Hay Tập 5 Thuyết minh";
        String r = EpisodeTitle.removeMarkers(t);
        assertEquals(t.length(), r.length());
        assertFalse(r.contains("5"));
        assertTrue(r.contains("Phim Hay"));
        assertNotNull(EpisodeTitle.removeMarkers("không có số"));
    }

    @Test
    public void baseIsCappedAndTrimmed() {
        String longTitle = "Một Bộ Phim Có Cái Tên Cực Kỳ Dài Dòng Lê Thê Không Dứt Tập 5";
        assertTrue(p(longTitle).base.length() <= EpisodeTitle.MAX_BASE);
        assertEquals(5, p(longTitle).episode);
    }
}
