package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BgStopDiagTest {

    private static BgStopDiag.Snapshot base() {
        BgStopDiag.Snapshot s = new BgStopDiag.Snapshot();
        s.sinceBgMs = 14_200;
        s.screenOn = 1;
        s.powerSave = 0;
        s.doze = 0;
        s.musicActive = 0;
        s.playbackCount = 0;
        s.audioMode = 0;
        s.musicVolume = 7;
        s.musicVolumeMax = 15;
        s.readyState = 4;
        s.networkState = 2;
        s.bufferedAheadMs = 30_000;
        s.muted = 0;
        s.volumePct = 100;
        s.visibility = "visible";
        s.blockedRecent = 38;
        return s;
    }

    @Test
    public void stopLineHasEverySectionInOrder() {
        String line = BgStopDiag.stopLine(base());
        assertEquals("Video dừng khi chạy nền, không phải bạn bấm: 14,2 s sau khi vào chạy nền"
                + " | màn hình sáng | tiết kiệm pin: không, Doze: không"
                + " | âm thanh trên máy: 0 luồng đang phát, isMusicActive không | chế độ âm thanh: bình thường | âm lượng nhạc 7/15"
                + " | video: readyState 4, networkState 2, đệm còn 30,0 s, lỗi 0, tiếng bật, âm lượng 100%, trang visible"
                + " | lệnh dừng của YouTube bị chặn trong 10 s trước: 38"
                + " | gợi ý: chưa thấy nguyên nhân rõ trong các số trên", line);
    }

    @Test
    public void otherHints() {
        BgStopDiag.Snapshot s = base();
        s.playError = "NotAllowedError";
        assertTrue(BgStopDiag.hint(s, true), BgStopDiag.hint(s, true).contains("NotAllowedError"));
        assertTrue(BgStopDiag.stopLine(s).contains("lệnh phát của app bị từ chối: NotAllowedError"));

        s = base();
        s.videoError = 4;
        assertEquals("video báo lỗi mã 4", BgStopDiag.hint(s, true));

        s = base();
        s.screenOn = 0;
        s.doze = 1;
        assertTrue(BgStopDiag.hint(s, true), BgStopDiag.hint(s, true).contains("Doze"));

        s = base();
        s.readyState = 1;
        s.bufferedAheadMs = 0;
        assertTrue(BgStopDiag.hint(s, true), BgStopDiag.hint(s, true).contains("hết dữ liệu đệm"));

        s = base();
        s.muted = 1;
        assertEquals("video đang tắt tiếng", BgStopDiag.hint(s, true));
    }

    @Test
    public void unreadableValuesAreSaidSoAndNeverCrash() {
        BgStopDiag.Snapshot s = new BgStopDiag.Snapshot();
        String line = BgStopDiag.stopLine(s);
        assertTrue(line, line.startsWith("Video dừng khi chạy nền, không phải bạn bấm | màn hình không rõ"));
        assertTrue(line, line.contains("số luồng không đọc được, isMusicActive không rõ"));
        assertTrue(line, line.contains("chế độ âm thanh: không rõ"));
        assertTrue(line, line.contains("đệm còn không rõ"));
        assertFalse(line, line.contains("âm lượng nhạc"));
        assertFalse(line, line.contains("lệnh dừng của YouTube"));
    }

    @Test
    public void followUpAndEdgeLines() {
        BgStopDiag.Snapshot s = base();
        s.playbackCount = 1;
        s.musicActive = 1;
        String f = BgStopDiag.followUpLine(s, 10_000);
        assertTrue(f, f.startsWith("Video vẫn dừng sau 10,0 s (chạy nền) | màn hình sáng"));
        assertTrue(f, f.endsWith("máy đang có âm thanh nhưng chưa biết số luồng trước lúc dừng nên chưa chắc do app khác"));
        String e = BgStopDiag.edgeLine("lúc vào chạy nền", base());
        assertEquals("Tình trạng máy lúc vào chạy nền | màn hình sáng | tiết kiệm pin: không, Doze: không"
                + " | âm thanh trên máy: 0 luồng đang phát, isMusicActive không | chế độ âm thanh: bình thường | âm lượng nhạc 7/15", e);
    }

    @Test
    public void recentCountCountsOnlyTheWindow() {
        BgStopDiag.RecentCount r = new BgStopDiag.RecentCount();
        assertEquals(-1, r.increase(0, 10_000));
        r.add(0, 100);
        r.add(2000, 110);
        r.add(4000, 125);
        r.add(6000, 150);
        r.add(14_000, 190);
        assertEquals(65, r.increase(14_000, 10_000));  // mẫu cũ nhất còn trong 10 s là lúc 4000 (125): 190 - 125
        assertEquals(90, r.increase(14_000, 20_000));  // cả chuỗi: 190 - 100
    }

    @Test
    public void recentCountResetsWhenThePageReloads() {
        BgStopDiag.RecentCount r = new BgStopDiag.RecentCount();
        r.add(0, 500);
        r.add(1000, 520);
        r.add(2000, 3);
        assertEquals(0, r.increase(2000, 10_000));
        r.add(3000, 9);
        assertEquals(6, r.increase(3000, 10_000));
    }

    @Test
    public void recentCountKeepsOnlySixteenSamples() {
        BgStopDiag.RecentCount r = new BgStopDiag.RecentCount();
        for (int i = 0; i < 40; i++) r.add(i * 1000L, i * 2);
        assertEquals(30, r.increase(39_000, 15_000)); // 78 - 48 (mẫu từ 24 s tới 39 s)
        assertEquals(30, r.increase(39_000, 600_000)); // chỉ còn 16 mẫu: 78 - 48
    }

    @Test
    public void jsPauseInfoIsShownOnlyWhenKnown() {
        BgStopDiag.Snapshot s = base();
        assertFalse(BgStopDiag.stopLine(s).contains("pause"));
        s.lastJsPauseAgoMs = -1;
        assertTrue(BgStopDiag.stopLine(s), BgStopDiag.stopLine(s).contains(", chưa có lệnh pause nào từ trang | lệnh dừng"));
        s.lastJsPauseAgoMs = 3200;
        assertTrue(BgStopDiag.stopLine(s), BgStopDiag.stopLine(s).contains(", lệnh pause cuối từ trang cách 3,2 s | lệnh dừng"));
    }


    @Test
    public void ringingAndCallModesWinOverEverythingElse() {
        BgStopDiag.Snapshot s = base();
        s.audioMode = 1;
        s.playbackCount = 3;
        s.countBefore = 2;
        assertEquals("máy đang đổ chuông (cuộc gọi tới), hệ thống nhường âm thanh cho cuộc gọi", BgStopDiag.hint(s, true));
        s.audioMode = 2;
        assertTrue(BgStopDiag.hint(s, true), BgStopDiag.hint(s, true).contains("cuộc gọi hay đàm thoại"));
        s.audioMode = 3;
        assertTrue(BgStopDiag.hint(s, true).contains("đàm thoại"));
    }

    @Test
    public void streamCountRisingAtTheStopPointsToAnotherApp() {
        BgStopDiag.Snapshot s = base();
        s.countBefore = 2;
        s.playbackCount = 3;
        assertEquals("số luồng âm thanh tăng từ 2 lên 3 đúng lúc video dừng: nhiều khả năng app khác vừa phát âm thanh và lấy quyền âm thanh",
                BgStopDiag.hint(s, true));
        s.lastJsPauseAgoMs = -1;
        assertTrue(BgStopDiag.hint(s, true), BgStopDiag.hint(s, true).endsWith("quyền âm thanh (trang không ra lệnh dừng)"));
        s.lastJsPauseAgoMs = 9000;
        assertTrue(BgStopDiag.hint(s, true).endsWith("(trang không ra lệnh dừng)"));
        s.lastJsPauseAgoMs = 800;
        assertTrue(BgStopDiag.hint(s, true).endsWith("quyền âm thanh"));
    }

    @Test
    public void risingCountIsNotBlamedWhenTheVideoIsStillPlaying() {
        BgStopDiag.Snapshot s = base();
        s.countBefore = 2;
        s.playbackCount = 3;
        assertFalse(BgStopDiag.hint(s, false), BgStopDiag.hint(s, false).contains("app khác"));
    }

    @Test
    public void unchangedCountAtTheStopWaitsForTheFollowUp() {
        BgStopDiag.Snapshot s = base();
        s.countBefore = 2;
        s.playbackCount = 2;
        assertEquals("số luồng âm thanh không đổi lúc dừng (2 → 2), chưa đủ để kết luận, xem dòng ghi sau 10 s",
                BgStopDiag.hint(s, true));
    }

    @Test
    public void followUpTellsWhetherAnotherStreamReplacedTheVideo() {
        BgStopDiag.Snapshot s = base();
        s.countBefore = 2;
        s.playbackCount = 2; // video đã dừng mà số luồng vẫn 2: có luồng khác thay thế
        assertEquals("sau khi video dừng số luồng âm thanh không giảm (2 → 2): có âm thanh khác thay thế, nhiều khả năng app khác đang giữ quyền âm thanh",
                BgStopDiag.hint(s, true, true));
        s.playbackCount = 1; // giảm đúng phần của video
        assertEquals("số luồng âm thanh giảm đúng phần của video (2 → 1): không thấy âm thanh khác thay thế",
                BgStopDiag.hint(s, true, true));
        s.playbackCount = 0;
        assertTrue(BgStopDiag.hint(s, true, true), BgStopDiag.hint(s, true, true).contains("giảm đúng phần của video (2 → 0)"));
    }

    @Test
    public void otherCausesStillComeBeforeTheAudioGuessWhenCountsAreUnknown() {
        BgStopDiag.Snapshot s = base();
        s.playbackCount = 1;
        s.musicActive = 1;
        assertEquals("máy đang có âm thanh nhưng chưa biết số luồng trước lúc dừng nên chưa chắc do app khác", BgStopDiag.hint(s, true));
        assertFalse(BgStopDiag.hint(s, false), BgStopDiag.hint(s, false).contains("app khác"));
    }

    @Test
    public void stopLineShowsTrendAndKindsOfSound() {
        BgStopDiag.Snapshot s = base();
        s.playbackCount = 3;
        s.countBefore = 2;
        s.trend = "2 (từ 22,0 s trước) → 3 (từ 1,9 s trước)";
        s.usages = "nhạc/video ×2, thông báo";
        String line = BgStopDiag.stopLine(s);
        assertTrue(line, line.contains("âm thanh trên máy: 3 luồng đang phát, isMusicActive không"
                + " | diễn biến số luồng: 2 (từ 22,0 s trước) → 3 (từ 1,9 s trước)"
                + " | loại âm thanh đang phát: nhạc/video ×2, thông báo | chế độ âm thanh: bình thường"));
        assertTrue(line, line.endsWith("gợi ý: số luồng âm thanh tăng từ 2 lên 3 đúng lúc video dừng: nhiều khả năng app khác vừa phát âm thanh và lấy quyền âm thanh"));
    }

    @Test
    public void usageNamesAndSummary() {
        assertEquals("nhạc/video", BgStopDiag.usageName(1));
        assertEquals("chuông", BgStopDiag.usageName(6));
        assertEquals("trợ lý ảo", BgStopDiag.usageName(16));
        assertEquals("loại 99", BgStopDiag.usageName(99));
        assertEquals("", BgStopDiag.usageSummary(new int[0]));
        assertEquals("", BgStopDiag.usageSummary(null));
        assertEquals("nhạc/video ×2, thông báo, đàm thoại", BgStopDiag.usageSummary(new int[]{1, 5, 1, 2}));
        assertEquals("không rõ loại", BgStopDiag.usageSummary(new int[]{0}));
    }

    @Test
    public void streamTrendGroupsEqualSamplesIntoSegments() {
        BgStopDiag.StreamTrend t = new BgStopDiag.StreamTrend();
        assertEquals("", t.describe(1000));
        assertEquals(-1, t.last());
        t.add(0, 2);
        t.add(2000, 2);
        t.add(4000, 2);
        t.add(6000, 3);
        t.add(8000, 3);
        assertEquals(3, t.last());
        assertEquals("2 (từ 8,0 s trước) → 3 (từ 2,0 s trước)", t.describe(8000));
        assertEquals("2 (từ 10,0 s trước) → 3 (từ 4,0 s trước)", t.describe(10_000));
    }

    @Test
    public void streamTrendKeepsFourSegmentsAndIgnoresUnreadable() {
        BgStopDiag.StreamTrend t = new BgStopDiag.StreamTrend();
        t.add(0, 1);
        t.add(1000, 2);
        t.add(2000, -1); // không đọc được: bỏ qua
        t.add(3000, 3);
        t.add(4000, 4);
        t.add(5000, 5);
        assertEquals("2 (từ 5,0 s trước) → 3 (từ 3,0 s trước) → 4 (từ 2,0 s trước) → 5 (từ 1,0 s trước)", t.describe(6000));
        t.reset();
        assertEquals("", t.describe(6000));
        assertEquals(-1, t.last());
    }

    @Test
    public void streamTrendForgetsTheOldestSamplesBeyondItsCapacity() {
        BgStopDiag.StreamTrend t = new BgStopDiag.StreamTrend();
        for (int i = 0; i < 40; i++) t.add(i * 1000L, i % 2); // luân phiên 0,1,0,1…
        String d = t.describe(40_000);
        assertEquals(4, d.split(" → ").length);
        assertTrue(d, d.endsWith("(từ 1,0 s trước)"));
        assertEquals(1, t.last());
    }
}
