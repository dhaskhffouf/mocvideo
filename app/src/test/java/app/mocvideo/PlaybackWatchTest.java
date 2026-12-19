package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class PlaybackWatchTest {
    private static final long DUR = 600000;

    /** Mẫu đang xem bình thường: chạy, đủ dữ liệu, tốc độ 1. */
    private static PlaybackWatch.Sample main(long now, long cur) {
        PlaybackWatch.Sample s = new PlaybackWatch.Sample();
        s.now = now;
        s.cur = cur;
        s.dur = DUR;
        s.videoId = "aaaaaaaaaaa";
        s.readyState = 4;
        return s;
    }

    private static PlaybackWatch.Sample ad(long now, long adDur, boolean skip) {
        PlaybackWatch.Sample s = main(now, 0);
        s.adFlag = true;
        s.adDur = adDur;
        s.skipButton = skip;
        return s;
    }

    private static void assertNone(List<String> lines) {
        assertTrue(lines.toString(), lines.isEmpty());
    }

    /** Chạy bình thường từ 0 tới tick*500 ms, mỗi nửa giây một mẫu. */
    private static void play(PlaybackWatch w, int ticks) {
        for (int i = 0; i <= ticks; i++) assertNone(w.observe(main(i * 500L, 100000 + i * 500L)));
    }

    @Test
    public void normalPlaybackProducesNothing() {
        PlaybackWatch w = new PlaybackWatch();
        play(w, 200);
    }

    @Test
    public void backwardJumpIsLoggedWithContext() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 300000));
        List<String> lines = w.observe(main(500, 40000));
        assertEquals(1, lines.size());
        String l = lines.get(0);
        assertTrue(l, l.startsWith("[!] Vị trí lùi 260,0 s: 5:00 → 0:40 | vị trí 0:40/10:00, chạy, readyState 4, tốc độ 1,00, xem trực tiếp"));
        assertTrue(l, l.contains("chưa thấy quảng cáo"));
    }

    @Test
    public void forwardJumpBeyondElapsedTimeIsLogged() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 100000));
        List<String> lines = w.observe(main(500, 110000));
        assertEquals(1, lines.size());
        assertTrue(lines.get(0), lines.get(0).startsWith("[!] Vị trí nhảy tới 9,5 s so với thời gian trôi: 1:40 → 1:50"));
    }

    @Test
    public void smallJitterAndLongGapsAreIgnored() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 100000));
        assertNone(w.observe(main(500, 98500)));   // lùi 1,5 s
        assertNone(w.observe(main(1000, 101000))); // tiến 2,5 s
        assertNone(w.observe(main(31000, 131000))); // 30 giây trôi thật sau 30 giây
    }

    @Test
    public void pausedPositionMovingForwardIsLogged() {
        PlaybackWatch w = new PlaybackWatch();
        PlaybackWatch.Sample a = main(0, 100000);
        a.paused = true;
        a.userPaused = true;
        w.observe(a);
        PlaybackWatch.Sample b = main(500, 120000);
        b.paused = true;
        b.userPaused = true;
        assertEquals(1, w.observe(b).size());
    }

    @Test
    public void userActionSilencesJumpsForAWhile() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 300000));
        w.userAction(100, "tua");
        assertNone(w.observe(main(500, 40000)));
        w.observe(main(1000, 40500));
        List<String> lines = w.observe(main(5000, 200000));
        assertEquals(1, lines.size());
        assertTrue(lines.get(0), lines.get(0).contains("bạn vừa tua cách 4,9 s"));
    }

    @Test
    public void appSeekLandingIsNotAnAnomalyButOtherJumpsAre() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 300000));
        assertEquals(1, w.observe(main(500, 40000)).size());   // trang tua nhầm
        w.appSeek(500, 299500, "tua lại về 4:59");
        assertNone(w.observe(main(1000, 299500)));              // đúng chỗ app đã tua tới
        List<String> lines = w.observe(main(3000, 10000));      // lại bị kéo về chỗ khác
        assertEquals(1, lines.size());
        assertTrue(lines.get(0), lines.get(0).contains("app vừa tua lại về 4:59 cách 2,5 s"));
    }

    @Test
    public void adLinesAndDropAfterAdShowTimeSinceLastAd() {
        PlaybackWatch w = new PlaybackWatch();
        play(w, 4);
        List<String> first = w.observe(ad(10000, 20000, false));
        assertEquals(1, first.size());
        assertTrue(first.get(0), first.get(0).startsWith("[!] Quảng cáo xuất hiện: video quảng cáo dài 20,0 s, nút Bỏ qua chưa có"));
        assertNone(w.observe(ad(10500, 20000, false)));
        List<String> next = w.observe(ad(11000, 5000, true));
        assertEquals(next.toString(), 2, next.size());
        assertTrue(next.get(0), next.get(0).startsWith("Hết quảng cáo dài 20,0 s sau khoảng 0,5 s, nút Bỏ qua không hiện nên app không bấm"));
        assertEquals("[!] Quảng cáo kế tiếp dài 5,0 s, nút Bỏ qua có", next.get(1));
        PlaybackWatch.Sample after = main(11500, 33000);
        after.paused = true;
        List<String> lines = w.observe(after);
        assertEquals(lines.toString(), 3, lines.size());
        assertTrue(lines.get(0), lines.get(0).startsWith("Hết quảng cáo dài 5,0 s sau khoảng 0,0 s, app bấm Bỏ qua sau 0,0 s"));
        assertTrue(lines.get(1), lines.get(1).startsWith("[!] Hết quảng cáo, video chính chạy lại ở 0:33 (trước quảng cáo 1:42, LỆCH lùi 69,0 s)"));
        assertTrue(lines.get(1), lines.get(1).contains("quảng cáo cuối cách 0,5 s"));
        assertTrue(lines.get(2), lines.get(2).startsWith("[!] Video tự dừng (không phải do bạn)"));
    }

    @Test
    public void positionAfterAdThatContinuesNormallyIsQuiet() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 100000));
        w.observe(ad(1000, 20000, false));
        w.observe(ad(21000, 20000, false));
        List<String> back = w.observe(main(21500, 100300)); // thời gian quảng cáo không tính là trôi
        assertEquals(back.toString(), 2, back.size());
        assertTrue(back.get(0), back.get(0).startsWith("Hết quảng cáo dài 20,0 s sau khoảng 20,0 s, nút Bỏ qua không hiện"));
        assertTrue(back.get(1), back.get(1).startsWith("Hết quảng cáo, video chính chạy lại ở 1:40 (trước quảng cáo 1:40, khớp)"));
        assertNone(w.observe(main(22000, 100800)));
    }

    @Test
    public void durationChangeOnSameVideoIsLogged() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 100000));
        PlaybackWatch.Sample s = main(500, 100500);
        s.dur = 20000;
        List<String> lines = w.observe(s);
        assertEquals(1, lines.size());
        assertTrue(lines.get(0), lines.get(0).startsWith("[!] Thời lượng đổi: 10:00 → 0:20"));
    }

    @Test
    public void unknownDurationFirstThenKnownIsNotAChange() {
        PlaybackWatch w = new PlaybackWatch();
        PlaybackWatch.Sample a = main(0, 0);
        a.dur = 0;
        w.observe(a);
        assertNone(w.observe(main(500, 500)));
    }

    @Test
    public void videoIdChangeIsLoggedWithoutPositionNoise() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 300000));
        PlaybackWatch.Sample s = main(500, 1000);
        s.videoId = "bbbbbbbbbbb";
        List<String> lines = w.observe(s);
        assertEquals(1, lines.size());
        assertTrue(lines.get(0), lines.get(0).startsWith("Trang đổi video: aaaaaaaaaaa → bbbbbbbbbbb"));
    }

    @Test
    public void pageReloadIsDetectedFromUptimeReset() {
        PlaybackWatch w = new PlaybackWatch();
        PlaybackWatch.Sample a = main(0, 100000);
        a.pageUptime = 50000;
        w.observe(a);
        PlaybackWatch.Sample b = main(500, 100500);
        b.pageUptime = 50500;
        assertNone(w.observe(b));
        PlaybackWatch.Sample c = main(1000, 101000);
        c.pageUptime = 300;
        List<String> lines = w.observe(c);
        assertEquals(1, lines.size());
        assertTrue(lines.get(0), lines.get(0).startsWith("[!] Trang YouTube tải lại, trước đó ở 1:40"));
    }

    @Test
    public void stallReportedOnceAfterThresholdAndEndNoted() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 100000));
        for (long t = 500; t < 500 + PlaybackWatch.STALL_MS; t += 500) {
            PlaybackWatch.Sample s = main(t, 100000);
            s.buffering = true;
            s.readyState = 2;
            assertNone(w.observe(s));
        }
        PlaybackWatch.Sample at = main(500 + PlaybackWatch.STALL_MS, 100000);
        at.buffering = true;
        at.readyState = 2;
        List<String> lines = w.observe(at);
        assertEquals(1, lines.size());
        assertTrue(lines.get(0), lines.get(0).startsWith("[!] Đứng hình: đang chạy mà thiếu dữ liệu 3,0 s"));
        PlaybackWatch.Sample more = main(4500, 100000);
        more.buffering = true;
        assertNone(w.observe(more));
        List<String> end = w.observe(main(8000, 100500));
        assertEquals(1, end.size());
        assertTrue(end.get(0), end.get(0).startsWith("Hết đứng hình sau 7,5 s"));
    }

    @Test
    public void shortBufferingIsNotReported() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 100000));
        PlaybackWatch.Sample s = main(500, 100000);
        s.buffering = true;
        assertNone(w.observe(s));
        assertNone(w.observe(main(1500, 100500)));
    }

    @Test
    public void unexpectedPauseAndResumeAreLogged() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 100000));
        PlaybackWatch.Sample p = main(500, 100500);
        p.paused = true;
        List<String> lines = w.observe(p);
        assertEquals(1, lines.size());
        assertTrue(lines.get(0), lines.get(0).startsWith("[!] Video tự dừng (không phải do bạn) | vị trí 1:40/10:00, dừng"));
        PlaybackWatch.Sample q = main(500, 100500);
        q.now = 2500;
        q.paused = true;
        assertNone(w.observe(q));
        List<String> back = w.observe(main(3500, 100500));
        assertEquals(1, back.size());
        assertTrue(back.get(0), back.get(0).startsWith("Video chạy lại sau 3,0 s dừng"));
    }

    @Test
    public void pauseByUserOrNearEndIsNotAnomaly() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 100000));
        PlaybackWatch.Sample p = main(500, 100500);
        p.paused = true;
        p.userPaused = true;
        assertNone(w.observe(p));

        PlaybackWatch w2 = new PlaybackWatch();
        w2.observe(main(0, 100000));
        w2.userAction(100, "dừng");
        PlaybackWatch.Sample q = main(500, 100500);
        q.paused = true;
        assertNone(w2.observe(q)); // vừa bấm dừng, cờ userPaused chưa kịp cập nhật

        PlaybackWatch w3 = new PlaybackWatch();
        w3.observe(main(0, DUR - 3000));
        PlaybackWatch.Sample e = main(500, DUR - 500);
        e.paused = true;
        assertNone(w3.observe(e));
    }

    @Test
    public void videoErrorLoggedOncePerCode() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 100000));
        PlaybackWatch.Sample s = main(500, 100500);
        s.errorCode = 4;
        assertEquals(1, w.observe(s).size());
        PlaybackWatch.Sample s2 = main(1000, 101000);
        s2.errorCode = 4;
        assertNone(w.observe(s2));
        assertNone(w.observe(main(1500, 101500)));
        PlaybackWatch.Sample s3 = main(2000, 102000);
        s3.errorCode = 4;
        assertEquals(1, w.observe(s3).size()); // lỗi cũ biến mất rồi quay lại
    }

    @Test
    public void pageChangingSpeedMutedHiddenAndLingeringAdFlagAreLogged() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 100000));
        PlaybackWatch.Sample s = main(500, 100500);
        s.rate = 2;
        s.muted = true;
        s.hidden = true;
        s.adLingering = true;
        List<String> lines = w.observe(s);
        assertEquals(lines.toString(), 4, lines.size());
        assertTrue(lines.get(0), lines.get(0).startsWith("Trang đặt tốc độ 2,00, app muốn 1,00 (app sẽ sửa lại)"));
        assertTrue(lines.get(1), lines.get(1).startsWith("Trang tự tắt tiếng (app bật lại)"));
        assertTrue(lines.get(2), lines.get(2).startsWith("Trang báo đang ẩn dù bạn đang xem trực tiếp"));
        assertTrue(lines.get(3), lines.get(3).startsWith("Cờ quảng cáo còn sót trên video chính"));
    }

    @Test
    public void sameWrongSpeedIsNotRepeatedAndWantedSpeedChangeIsNotAnAnomaly() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 100000));
        PlaybackWatch.Sample a = main(500, 100500);
        a.rate = 2;
        assertEquals(1, w.observe(a).size());
        PlaybackWatch.Sample b = main(3500, 103500);
        b.rate = 2;
        assertNone(w.observe(b));
        PlaybackWatch.Sample c = main(4000, 104000);
        c.rate = 1.5;
        c.wantedRate = 1.5; // người dùng chọn 1,5x
        assertNone(w.observe(c));
    }

    @Test
    public void hiddenAndMutedInBackgroundAreHandledDifferently() {
        PlaybackWatch w = new PlaybackWatch();
        PlaybackWatch.Sample a = main(0, 100000);
        a.background = true;
        w.observe(a);
        PlaybackWatch.Sample b = main(500, 100500);
        b.background = true;
        b.hidden = true;
        b.muted = true;
        List<String> lines = w.observe(b);
        assertEquals(lines.toString(), 1, lines.size());
        assertTrue(lines.get(0), lines.get(0).startsWith("Tiếng đang tắt"));
    }

    @Test
    public void modeSwitchIsLogged() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 100000));
        PlaybackWatch.Sample bg = main(500, 100500);
        bg.background = true;
        List<String> in = w.observe(bg);
        assertEquals(1, in.size());
        assertTrue(in.get(0), in.get(0).startsWith("Vào chạy nền | vị trí 1:40/10:00, chạy, readyState 4, tốc độ 1,00, chạy nền"));
        PlaybackWatch.Sample fg = main(3500, 103500);
        List<String> out = w.observe(fg);
        assertEquals(1, out.size());
        assertTrue(out.get(0), out.get(0).startsWith("Quay lại xem trực tiếp"));
    }

    @Test
    public void loopWrapAndVideoEndAreNotBackwardJumps() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, DUR - 1000));
        assertNone(w.observe(main(500, 200)));
    }

    @Test
    public void sameKindIsThrottledAndLaterLineCountsSkipped() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 300000));
        assertEquals(1, w.observe(main(500, 100000)).size());
        assertNone(w.observe(main(1000, 10000)));   // lùi tiếp trong 2 giây: bỏ qua
        assertNone(w.observe(main(1500, 1000)));
        List<String> later = w.observe(main(3000, 1000)); // vị trí không đổi: không có gì để báo
        assertNone(later);
        w.observe(main(3500, 500000));
        List<String> lines = w.observe(main(4000, 100000));
        assertEquals(lines.toString(), 1, lines.size());
        assertTrue(lines.get(0), lines.get(0).endsWith("[bỏ qua 2 dòng cùng loại trước đó]"));
    }

    @Test
    public void burstOfLinesIsCappedAndCounted() {
        PlaybackWatch w = new PlaybackWatch();
        int logged = 0;
        for (int i = 0; i < 30; i++) {
            PlaybackWatch.Sample s = main(i * 100L, 100000);
            s.videoId = (i % 2 == 0) ? "aaaaaaaaaaa" : "bbbbbbbbbbb";
            logged += w.observe(s).size();
        }
        assertEquals(PlaybackWatch.BURST_MAX, logged);
        PlaybackWatch.Sample s = main(60000, 100000);
        s.videoId = "ccccccccccc";
        List<String> lines = w.observe(s);
        assertEquals(1, lines.size());
        assertTrue(lines.get(0), lines.get(0).contains("[bỏ qua "));
        assertTrue(lines.get(0), lines.get(0).contains(" dòng khác vì quá nhiều]"));
    }

    @Test
    public void resetForgetsPreviousVideo() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 300000));
        w.reset();
        assertNone(w.observe(main(500, 1000)));
    }

    @Test
    public void clockFormats() {
        assertEquals("0:00", PlaybackWatch.clock(0));
        assertEquals("0:00", PlaybackWatch.clock(-5));
        assertEquals("1:01", PlaybackWatch.clock(61000));
        assertEquals("59:59", PlaybackWatch.clock(3599999));
        assertEquals("1:01:01", PlaybackWatch.clock(3661000));
    }

    @Test
    public void contextShowsAdDistanceUserAndAppActions() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 100000));
        w.observe(ad(1000, 20000, false));
        w.userAction(1200, "tua");
        w.appAction(1300, "bấm phát lại");
        PlaybackWatch.Sample s = main(3000, 100500);
        String c = w.context(s);
        assertTrue(c, c.contains("quảng cáo cuối cách 2,0 s"));
        assertTrue(c, c.contains("bạn vừa tua cách 1,8 s"));
        assertTrue(c, c.contains("app vừa bấm phát lại cách 1,7 s"));
        assertFalse(c, c.contains("chưa thấy quảng cáo"));
    }

    /** Mẫu video chính còn trống ngay sau quảng cáo: chưa có thời lượng, vị trí 0:00, readyState 0. */
    private static PlaybackWatch.Sample gap(long now, boolean paused) {
        PlaybackWatch.Sample s = main(now, 0);
        s.dur = 0;
        s.readyState = 0;
        s.paused = paused;
        s.buffering = !paused;
        return s;
    }

    private static List<String> obs(PlaybackWatch w, StringBuilder all, PlaybackWatch.Sample s) {
        List<String> lines = w.observe(s);
        all.append(lines.toString()).append('\n');
        return lines;
    }

    @Test
    public void gapBetweenTwoAdsIsNotReportedAsBackJumpPauseOrStall() {
        // như log thật: quảng cáo 33 s hết sau 10 s, video trống 5 s rồi quảng cáo 10 s, rồi video chính về đúng chỗ
        PlaybackWatch w = new PlaybackWatch();
        StringBuilder all = new StringBuilder();
        obs(w, all, main(0, 967000));
        obs(w, all, main(500, 967500));
        List<String> a = obs(w, all, ad(1000, 33000, false));
        assertEquals(a.toString(), 1, a.size());
        for (long t = 1500; t <= 6000; t += 500) assertNone(obs(w, all, ad(t, 33000, false)));
        assertNone(obs(w, all, ad(6500, 33000, true)));
        assertNone(obs(w, all, ad(11000, 33000, true)));
        // hết quảng cáo 1: video trống dừng rồi chạy mà thiếu dữ liệu
        List<String> g1 = obs(w, all, gap(11500, true));
        assertEquals(g1.toString(), 1, g1.size());
        assertTrue(g1.get(0), g1.get(0).startsWith("Hết quảng cáo dài 33,0 s sau khoảng 10,0 s, app bấm Bỏ qua sau 5,5 s, rút bớt khoảng 23,0 s"));
        for (long t = 12000; t <= 15500; t += 500) assertNone(obs(w, all, gap(t, false)));
        List<String> ad2 = obs(w, all, ad(16000, 10000, false));
        assertEquals(ad2.toString(), 1, ad2.size());
        assertTrue(ad2.get(0), ad2.get(0).startsWith("[!] Quảng cáo xuất hiện: video quảng cáo dài 10,0 s"));
        for (long t = 16500; t <= 26000; t += 500) assertNone(obs(w, all, ad(t, 10000, false)));
        // hết quảng cáo 2, một mẫu trống nữa rồi video chính về đúng 16:08
        List<String> g2 = obs(w, all, gap(26500, true));
        assertEquals(g2.toString(), 1, g2.size());
        assertTrue(g2.get(0), g2.get(0).startsWith("Hết quảng cáo dài 10,0 s sau khoảng 10,0 s, nút Bỏ qua không hiện nên app không bấm"));
        assertNone(obs(w, all, gap(27000, false)));
        PlaybackWatch.Sample back = main(27500, 968000);
        back.buffering = true;
        back.readyState = 1;
        List<String> lines = obs(w, all, back);
        assertEquals(lines.toString(), 1, lines.size());
        assertTrue(lines.get(0), lines.get(0).startsWith("Hết quảng cáo, video chính chạy lại ở 16:08 (trước quảng cáo 16:07, khớp)"));
        String text = all.toString();
        assertFalse(text, text.contains("Vị trí"));
        assertFalse(text, text.contains("tự dừng"));
        assertFalse(text, text.contains("Đứng hình"));
    }

    @Test
    public void positionAfterAdThatDiffersIsMarkedAsOff() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 700000));
        w.observe(ad(1000, 10000, false));
        w.observe(ad(11000, 10000, false));
        assertEquals(1, w.observe(gap(11500, true)).size()); // dòng hết quảng cáo
        List<String> back = w.observe(main(12500, 40000));
        assertEquals(back.toString(), 1, back.size());
        assertTrue(back.get(0), back.get(0).startsWith("[!] Hết quảng cáo, video chính chạy lại ở 0:40 (trước quảng cáo 11:40, LỆCH lùi 660,0 s)"));
        // lần sau có quảng cáo khác, video về hơn 3 s phía trước thì ghi LỆCH tiến
        w.observe(ad(40000, 10000, false));
        w.observe(ad(50000, 10000, false));
        List<String> g = w.observe(gap(50500, true));
        assertEquals(1, g.size());
        List<String> fwd = w.observe(main(51000, 49000));
        assertEquals(fwd.toString(), 1, fwd.size());
        assertTrue(fwd.get(0), fwd.get(0).contains("(trước quảng cáo 0:40, LỆCH tiến 9,0 s)"));
    }

    @Test
    public void adAtVideoOpenUsesAppPositionAsBeforeAd() {
        PlaybackWatch w = new PlaybackWatch();
        PlaybackWatch.Sample first = ad(0, 5000, false);
        first.cur = 684000; // vị trí app đang nhớ khi mở video
        w.observe(first);
        w.observe(ad(5000, 5000, false));
        w.observe(gap(5500, true));
        List<String> back = w.observe(main(7000, 684500));
        assertEquals(back.toString(), 1, back.size());
        assertTrue(back.get(0), back.get(0).startsWith("Hết quảng cáo, video chính chạy lại ở 11:24 (trước quảng cáo 11:24, khớp)"));
    }

    @Test
    public void skipClickTimeAndSavedTimeAreReported() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 100000));
        w.observe(ad(1000, 30000, false));
        w.observe(ad(1500, 30000, false));
        w.observe(ad(6500, 30000, true)); // nút hiện, app bấm sau 5,5 s
        w.observe(ad(7000, 30000, true));
        List<String> lines = w.observe(gap(7500, true));
        assertEquals(lines.toString(), 1, lines.size());
        assertEquals("Hết quảng cáo dài 30,0 s sau khoảng 6,0 s, app bấm Bỏ qua sau 5,5 s, rút bớt khoảng 24,0 s", lines.get(0));
    }

    @Test
    public void backgroundAdSaysAppDoesNotSkip() {
        PlaybackWatch w = new PlaybackWatch();
        PlaybackWatch.Sample m = main(0, 100000);
        m.background = true;
        w.observe(m);
        PlaybackWatch.Sample a = ad(1000, 15000, false);
        a.background = true;
        w.observe(a);
        PlaybackWatch.Sample b = ad(16000, 15000, false);
        b.background = true;
        w.observe(b);
        PlaybackWatch.Sample g = gap(16500, true);
        g.background = true;
        List<String> lines = w.observe(g);
        assertEquals(lines.toString(), 1, lines.size());
        assertTrue(lines.get(0), lines.get(0).contains("chạy nền nên app không bấm Bỏ qua"));
    }

    @Test
    public void emptyVideoAfterAdIsReportedOnceAfterTenSecondsThenNormalChecksResume() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 100000));
        w.observe(ad(1000, 10000, false));
        w.observe(ad(2000, 10000, false));
        assertEquals(1, w.observe(gap(2500, false)).size()); // dòng hết quảng cáo
        assertNone(w.observe(gap(5000, false)));
        assertNone(w.observe(gap(9000, false)));
        List<String> warn = w.observe(gap(12500, false));
        assertEquals(warn.toString(), 1, warn.size());
        assertTrue(warn.get(0), warn.get(0).startsWith("[!] Sau quảng cáo video chính vẫn trống sau 10,5 s"));
        assertNone(w.observe(gap(20000, false)));
        assertTrue(w.adTransition());
        // quá 30 giây vẫn trống: các kiểm tra thường chạy lại (vị trí lùi so với trước quảng cáo)
        List<String> late = w.observe(gap(33000, false));
        assertFalse(late.toString(), late.isEmpty());
    }

    @Test
    public void errorDuringGapIsStillReportedAndAdTransitionFlagClears() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 100000));
        assertFalse(w.adTransition());
        w.observe(ad(1000, 10000, false));
        assertTrue(w.adTransition());
        w.observe(ad(2000, 10000, false));
        w.observe(gap(2500, true));
        PlaybackWatch.Sample e = gap(3000, true);
        e.errorCode = 4;
        List<String> lines = w.observe(e);
        assertEquals(lines.toString(), 1, lines.size());
        assertTrue(lines.get(0), lines.get(0).startsWith("[!] Lỗi video, mã 4"));
        w.observe(main(4000, 100200));
        assertFalse(w.adTransition());
    }

    // ---- bản 20: bỏ báo nhầm quanh quảng cáo, đánh dấu [!] ----

    @Test
    public void emptySampleJustBeforeAdIsNotABackJumpAndPositionBeforeAdStaysRight() {
        // log bản 18 lúc 11:11:34: mẫu trống (vị trí 0:00, thời lượng 0) hiện ngay trước cờ quảng cáo
        PlaybackWatch w = new PlaybackWatch();
        StringBuilder all = new StringBuilder();
        obs(w, all, main(0, 567000));
        obs(w, all, main(500, 567500));
        assertNone(obs(w, all, gap(1000, true)));   // trước đây báo "Vị trí lùi 567,5 s"
        assertNone(obs(w, all, gap(1500, false)));
        PlaybackWatch.Sample first = ad(2000, 15000, false);
        first.cur = 567700; // app giữ vị trí cũ nhờ EmptyVideoGap
        List<String> a = obs(w, all, first);
        assertEquals(a.toString(), 1, a.size());
        assertTrue(a.get(0), a.get(0).startsWith("[!] Quảng cáo xuất hiện"));
        for (long t = 2500; t <= 12000; t += 500) assertNone(obs(w, all, ad(t, 15000, false)));
        assertEquals(1, obs(w, all, gap(12500, true)).size()); // dòng hết quảng cáo
        List<String> back = obs(w, all, main(13000, 568300));
        assertEquals(back.toString(), 1, back.size());
        assertTrue(back.get(0), back.get(0).startsWith("Hết quảng cáo, video chính chạy lại ở 9:28 (trước quảng cáo 9:27, khớp)"));
        String text = all.toString();
        assertFalse(text, text.contains("Vị trí lùi"));
        assertFalse(text, text.contains("LỆCH"));
        assertFalse(text, text.contains("tự dừng"));
        assertFalse(text, text.contains("Đứng hình"));
    }

    @Test
    public void emptyVideoThatNeverGetsAnAdIsCheckedNormallyAfterThirtySeconds() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 100000));
        w.observe(main(500, 100500));
        assertNone(w.observe(gap(1000, true)));
        assertNone(w.observe(gap(20000, true)));
        assertNone(w.observe(gap(31000, true))); // vừa đúng 30 s
        List<String> late = w.observe(gap(31600, true));
        assertTrue(late.toString(), late.toString().contains("Vị trí lùi"));
    }

    @Test
    public void emptyVideoAfterPageReloadIsStillReportedAsReload() {
        PlaybackWatch w = new PlaybackWatch();
        PlaybackWatch.Sample a = main(0, 100000);
        a.pageUptime = 60000;
        w.observe(a);
        PlaybackWatch.Sample b = gap(500, true);
        b.pageUptime = 100;
        List<String> lines = w.observe(b);
        assertEquals(lines.toString(), 1, lines.size());
        assertTrue(lines.get(0), lines.get(0).startsWith("[!] Trang YouTube tải lại, trước đó ở 1:40"));
    }

    @Test
    public void adRightAfterOpenDoesNotTrustPageStartSampleWithoutDuration() {
        // log bản 18 lúc 11:09:51: mở video ở 7:53 mà quảng cáo hiện ngay; mẫu đầu trang có vị trí nhỏ và chưa có thời lượng
        PlaybackWatch w = new PlaybackWatch();
        PlaybackWatch.Sample start = main(0, 3000);
        start.dur = 0;
        w.observe(start);
        PlaybackWatch.Sample first = ad(500, 10000, false);
        first.cur = 473500;
        assertEquals(1, w.observe(first).size());
        w.observe(ad(10500, 10000, false));
        assertEquals(1, w.observe(gap(11000, true)).size());
        List<String> back = w.observe(main(11500, 474000));
        assertEquals(back.toString(), 1, back.size());
        assertTrue(back.get(0), back.get(0).contains("(trước quảng cáo 7:53, khớp)"));
    }

    @Test
    public void adRightAfterOpenDoesNotTrustPageStartSampleWithSmallPosition() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 3000)); // trang vừa tải, video ở 0:03 trước khi tua tới mốc của link
        PlaybackWatch.Sample first = ad(500, 10000, false);
        first.cur = 473500;
        w.observe(first);
        w.observe(ad(10500, 10000, false));
        w.observe(gap(11000, true));
        List<String> back = w.observe(main(11500, 474000));
        assertEquals(back.toString(), 1, back.size());
        assertTrue(back.get(0), back.get(0).contains("(trước quảng cáo 7:53, khớp)"));
    }

    @Test
    public void onlyRealAnomaliesAreMarked() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 100000));
        PlaybackWatch.Sample bg = main(500, 100500);
        bg.background = true;
        List<String> mode = w.observe(bg);
        assertEquals(mode.toString(), 1, mode.size());
        assertTrue(mode.get(0), mode.get(0).startsWith("Vào chạy nền"));
        List<String> back = w.observe(main(1000, 101000));
        assertTrue(back.get(0), back.get(0).startsWith("Quay lại xem trực tiếp"));
    }

    /** Mẫu lúc trang đặt lại phần tử video: vị trí 0:00, readyState 0, thời lượng vẫn còn (log bản 21, 14:49:59). */
    private static PlaybackWatch.Sample reset(long now) {
        PlaybackWatch.Sample s = main(now, 0);
        s.readyState = 0;
        s.buffering = true; // chạy mà thiếu dữ liệu
        return s;
    }

    @Test
    public void videoElementResetForTwoSecondsIsNotAJumpAndIsNoted() {
        PlaybackWatch w = new PlaybackWatch();
        play(w, 4);                       // tới 2,0 s thực, vị trí 102,0 s
        assertNone(w.observe(reset(3000)));
        assertNone(w.observe(reset(4000)));
        // trở lại đúng chỗ cũ sau 2 s: không lùi, không nhảy; một dòng nhẹ không có [!]
        List<String> lines = w.observe(main(5000, 105000));
        assertEquals(lines.toString(), 1, lines.size());
        String l = lines.get(0);
        assertTrue(l, l.startsWith("Video chính bị đặt về 0:00 trong 2,0 s, app giữ vị trí 1:42 | vị trí 1:45/10:00, chạy"));
        assertFalse(l, l.startsWith("[!]"));
    }

    @Test
    public void longerResetStillCountsTheElapsedTimeAsPlayedTime() {
        PlaybackWatch w = new PlaybackWatch();
        play(w, 4);                       // vị trí 102,0 s lúc 2,0 s thực
        for (int t = 3000; t <= 11000; t += 500) assertNone(w.observe(reset(t)));
        // 9 s sau mẫu thật cuối, video đã đi tiếp 9 s: không được báo là nhảy tới
        List<String> lines = w.observe(main(11500, 111000));
        assertEquals(lines.toString(), 1, lines.size());
        assertTrue(lines.get(0), lines.get(0).startsWith("Video chính bị đặt về 0:00 trong 8,5 s"));
    }

    @Test
    public void backToTheStartForRealIsStillALongBackJump() {
        PlaybackWatch w = new PlaybackWatch();
        w.observe(main(0, 300000));
        PlaybackWatch.Sample s = main(500, 0);   // có dữ liệu (readyState 4): tua về đầu thật
        List<String> lines = w.observe(s);
        assertEquals(1, lines.size());
        assertTrue(lines.get(0), lines.get(0).startsWith("[!] Vị trí lùi 300,0 s: 5:00 → 0:00"));
    }

    @Test
    public void resetBeyondThirtySecondsIsCheckedNormally() {
        PlaybackWatch w = new PlaybackWatch();
        play(w, 4);
        int t = 3000;
        for (; t <= 33000; t += 500) w.observe(reset(t));
        List<String> lines = w.observe(reset(t));
        boolean back = false;
        for (String x : lines) if (x.startsWith("[!] Vị trí lùi")) back = true;
        assertTrue(lines.toString(), back);
    }

    @Test
    public void newVideoWithZeroPositionIsNotSwallowedAsAReset() {
        PlaybackWatch w = new PlaybackWatch();
        play(w, 4);
        PlaybackWatch.Sample n = reset(3000);
        n.videoId = "bbbbbbbbbbb"; // video khác: là đổi video chứ không phải đặt lại
        List<String> lines = w.observe(n);
        boolean changed = false;
        for (String x : lines) if (x.startsWith("Trang đổi video: aaaaaaaaaaa → bbbbbbbbbbb")) changed = true;
        assertTrue(lines.toString(), changed);
    }
}
