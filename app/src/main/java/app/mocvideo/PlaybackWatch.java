package app.mocvideo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Bản thử: nhìn từng lần thăm dò trạng thái video YouTube (xem trực tiếp hay chạy nền) và ghi một dòng khi thấy điều
 * bất thường: vị trí nhảy lùi hay nhảy tới không do người dùng, đổi video hay thời lượng, trang tải lại, đứng hình
 * (tải kéo dài), video tự dừng, lỗi video, trang tự đổi tốc độ hay tắt tiếng, vào ra chạy nền, quảng cáo xuất hiện.
 * Mỗi dòng kèm bối cảnh (vị trí, trạng thái, bao lâu sau quảng cáo cuối). Có giới hạn tần suất để không tràn.
 * Với quảng cáo: ghi dòng "hết quảng cáo" (dài bao lâu, hiện bao lâu, app bấm Bỏ qua sau bao lâu) và dòng "video chính chạy
 * lại" (vị trí trước và sau quảng cáo, khớp hay LỆCH). Khoảng trống giữa hai quảng cáo (video chính chưa có thời lượng,
 * vị trí 0:00) là bước chuyển bình thường nên không bị báo là lùi vị trí, tự dừng hay đứng hình.
 * Chỉ tính toán, không dùng Android, không ghi cookie hay đường dẫn.
 */
final class PlaybackWatch {
    /** Một lần thăm dò. Các trường không biết để mặc định. */
    static final class Sample {
        long now;                 // đồng hồ đơn điệu (ms)
        String videoId = "";      // id video mà trang đang hiện
        long cur;                 // vị trí (ms)
        long dur;                 // thời lượng (ms), 0 nếu chưa biết
        boolean paused;
        boolean buffering;        // đang chạy mà dữ liệu chưa đủ
        int readyState;
        int errorCode;
        double rate = 1;          // tốc độ do trang đặt (trước khi app sửa)
        double wantedRate = 1;    // tốc độ app muốn
        boolean muted;            // trang đang tắt tiếng (trước khi app sửa)
        boolean hidden;           // trang báo đang ẩn
        long pageUptime = -1;     // ms kể từ lúc trang tải, -1 nếu không biết
        boolean adFlag;           // đây là video quảng cáo
        long adDur;               // thời lượng video quảng cáo (ms)
        boolean skipButton;       // có nút Bỏ qua
        boolean adLingering;      // cờ quảng cáo còn sót trên video chính
        boolean background;       // mẫu lấy từ vòng chạy nền
        boolean loop;
        boolean userPaused;       // người dùng chủ động dừng
    }

    /** Lùi hơn khoảng này (không do người dùng) thì báo. */
    static final long BACK_MS = 3000;
    /** Tiến nhanh hơn thời gian trôi thật hơn khoảng này thì báo. */
    static final long FORWARD_MS = 3000;
    /** Đứng hình: chạy mà thiếu dữ liệu liên tục quá khoảng này thì báo. */
    static final long STALL_MS = 3000;
    /** Sau thao tác của người dùng hay lệnh của app, khoảng này không tính là bất thường. */
    static final long QUIET_MS = 4000;
    /** Thời lượng đổi hơn khoảng này (cùng video) thì báo. */
    static final long DUR_CHANGE_MS = 1500;
    /** Hai dòng cùng loại cách nhau ít nhất khoảng này, trừ các loại báo mốc quan trọng. */
    static final long MIN_GAP_MS = 2000;
    static final long BURST_WINDOW_MS = 10000;
    static final int BURST_MAX = 10;
    /** Sau quảng cáo mà video chính vẫn trống (chưa có thời lượng) quá khoảng này thì báo một lần. */
    static final long GAP_WARN_MS = 10000;
    /** Quá khoảng này vẫn trống thì thôi coi là đang chuyển quảng cáo: các kiểm tra thường lại chạy. */
    static final long GAP_MAX_MS = 30000;
    /** Vị trí sau quảng cáo lệch so với trước quảng cáo quá khoảng này thì ghi là LỆCH. */
    static final long AFTER_AD_TOLERANCE_MS = 3000;

    /** Tiền tố đánh dấu dòng thật sự bất thường trong nhật ký (các dòng còn lại chỉ là sự kiện bình thường). */
    static final String MARK = "[!] ";
    /** Các loại dòng là bất thường (không tính "hết quảng cáo, khớp", vào ra chạy nền, hết đứng hình...). */
    private static final Set<String> ANOMALY_KINDS = new HashSet<String>();

    static {
        String[] kinds = {"adstart", "adnext", "adgap", "posback", "posfwd", "dur", "reload", "pause", "stall", "error"};
        for (String k : kinds) ANOMALY_KINDS.add(k);
    }

    private final Map<String, Long> lastAt = new HashMap<String, Long>();
    private final Map<String, Integer> skipped = new HashMap<String, Integer>();
    private final List<Long> recent = new ArrayList<Long>();
    private int burstDropped;

    private boolean havePrev;
    private long prevCur;
    private long prevAt;
    private long prevDur;
    private boolean prevPaused;
    private boolean prevBuffering;
    private double prevRate = 1;
    private String prevId = "";
    private long prevUptime = -1;
    private boolean prevBackground;
    private boolean modeKnown;

    private boolean inAd;
    private long lastAdAt = -1;
    private long lastAdDur;

    /** Đã thấy quảng cáo mà video chính chưa trở lại (kể cả khoảng trống giữa hai quảng cáo liền nhau). */
    private boolean adPending;
    private long emptySince = -1;   // lúc video chính bắt đầu bị rút trống (thời lượng 0, vị trí 0:00) khi chưa thấy quảng cáo
    private boolean resetSeen;      // trong lúc đó có mẫu "đặt lại": thời lượng còn nguyên, vị trí 0:00, readyState 0
    private long preAdCur = -1;     // vị trí video chính ngay trước quảng cáo
    private boolean gapWarned;
    private long segStart = -1;     // lúc thấy quảng cáo hiện tại
    private long segDur;            // thời lượng video quảng cáo hiện tại
    private long skipAt = -1;       // lúc app bấm Bỏ qua quảng cáo hiện tại
    private boolean segBackground;

    private long userAt = -1;
    private String userNote = "";
    private long appAt = -1;
    private String appNote = "";
    private long appTarget = -1;

    private long bufferStart;
    private boolean bufferReported;
    private long pauseStart;
    private boolean pauseReported;
    private int lastError;
    private double lastLoggedRate = 1;

    /** Người dùng vừa tua, dừng, phát...: một lúc sau đó vị trí đổi không phải bất thường. */
    void userAction(long now, String what) {
        userAt = now;
        userNote = what == null ? "" : what;
    }

    /** App vừa tự tác động (bấm phát lại...): ghi để làm bối cảnh cho các dòng sau. */
    void appAction(long now, String what) {
        appAt = now;
        appNote = what == null ? "" : what;
        appTarget = -1;
    }

    /** App vừa tự tua tới targetMs: lúc vị trí rơi về đó thì không tính là nhảy bất thường. */
    void appSeek(long now, long targetMs, String what) {
        appAction(now, what);
        appTarget = targetMs;
    }

    /** Video mới hay chạy nền bắt đầu lại: quên mốc cũ. */
    void reset() {
        havePrev = false;
        prevCur = 0;
        prevDur = 0;
        prevId = "";
        prevUptime = -1;
        prevPaused = false;
        prevBuffering = false;
        inAd = false;
        lastAdAt = -1;
        lastAdDur = 0;
        adPending = false;
        emptySince = -1;
        resetSeen = false;
        preAdCur = -1;
        gapWarned = false;
        segStart = -1;
        segDur = 0;
        skipAt = -1;
        userAt = -1;
        appAt = -1;
        appTarget = -1;
        bufferStart = 0;
        bufferReported = false;
        pauseStart = 0;
        pauseReported = false;
        lastError = 0;
        lastLoggedRate = 1;
        modeKnown = false;
    }

    /** Xử lý một lần thăm dò, trả về các dòng cần ghi (thường là rỗng). */
    List<String> observe(Sample s) {
        List<String> out = new ArrayList<String>();

        if (modeKnown && s.background != prevBackground) {
            emit(out, "mode", s.now, true, (s.background ? "Vào chạy nền" : "Quay lại xem trực tiếp") + " | " + context(s));
        }
        modeKnown = true;
        prevBackground = s.background;

        if (s.adFlag) {
            if (!inAd) {
                inAd = true;
                if (!adPending) {
                    // quảng cáo đầu tiên của đợt: nhớ vị trí video chính ngay trước đó
                    adPending = true;
                    gapWarned = false;
                    // Chỉ tin mẫu trước nếu đó là mẫu thật của video chính (có thời lượng); vị trí app đang nhớ (s.cur, lấy từ link
                    // lúc mở hay từ mẫu thật gần nhất) thì không bao giờ cũ hơn mẫu thật, nên lấy giá trị lớn hơn.
                    preAdCur = (havePrev && prevDur > 0) ? Math.max(prevCur, s.cur) : s.cur;
                }
                beginSegment(s);
                emit(out, "adstart", s.now, true, "Quảng cáo xuất hiện: video quảng cáo dài " + lengthText(s.adDur)
                        + ", nút Bỏ qua " + (s.skipButton ? "có" : "chưa có") + " | " + context(s));
            } else if (s.adDur > 0 && Math.abs(s.adDur - lastAdDur) > 500) {
                endSegment(out, s.now);
                beginSegment(s);
                emit(out, "adnext", s.now, true, "Quảng cáo kế tiếp dài " + lengthText(s.adDur) + ", nút Bỏ qua "
                        + (s.skipButton ? "có" : "chưa có"));
            }
            if (s.skipButton && skipAt < 0 && segStart >= 0) skipAt = s.now; // app bấm Bỏ qua ngay lần thăm dò này
            if (s.adDur > 0) lastAdDur = s.adDur;
            lastAdAt = s.now;
            prevAt = s.now; // video chính đứng trong lúc quảng cáo, đừng coi đó là thời gian trôi
            return out;
        }
        if (inAd) {
            inAd = false;
            endSegment(out, s.now);
        }

        // đổi video trên trang
        boolean sameVideo = true;
        String id = s.videoId == null ? "" : s.videoId;
        if (havePrev && !id.isEmpty() && !prevId.isEmpty() && !id.equals(prevId)) {
            sameVideo = false;
            emit(out, "videoid", s.now, true, "Trang đổi video: " + prevId + " → " + id + " | " + context(s));
        }

        // trang tải lại
        if (havePrev && s.pageUptime >= 0 && prevUptime >= 0 && s.pageUptime < prevUptime - 1000) {
            emit(out, "reload", s.now, true, "Trang YouTube tải lại, trước đó ở " + clock(prevCur) + " | " + context(s));
        }

        // Ngay TRƯỚC quảng cáo, video chính bị rút trống (thời lượng 0, vị trí 0:00) một lúc rồi mới có cờ quảng cáo (log bản 18:
        // mẫu này làm vị trí trước đó thành 0 nên báo nhầm "Vị trí lùi" và "LỆCH"). Đó là bước chuyển: giữ nguyên các mốc cũ.
        // Trang cũng có lúc đặt lại phần tử video của CÙNG video: vị trí 0:00, readyState 0, thời lượng còn nguyên, khoảng
        // 2 giây rồi trở lại đúng chỗ cũ (log bản 21, 14:49:59). Cũng không phải lùi hay nhảy vị trí; giữ mốc cũ và kể cả
        // thời điểm mẫu thật cuối cùng, để lúc trở lại phần trôi đi trong thời gian đó vẫn được tính là thời gian trôi.
        boolean resetSample = s.dur > 0 && s.readyState == 0 && sameVideo;
        if (!adPending && havePrev && prevDur > 0 && s.cur <= 0 && (s.dur <= 0 || resetSample)
                && (emptySince < 0 || s.now - emptySince <= GAP_MAX_MS)) {
            if (emptySince < 0) emptySince = s.now;
            bufferStart = 0;
            bufferReported = false;
            if (resetSample) resetSeen = true;
            else prevAt = s.now;
            checkError(out, s);
            return out;
        }
        if (emptySince >= 0 && resetSeen && prevCur > 0) {
            emit(out, "reset", s.now, true, "Video chính bị đặt về 0:00 trong " + OpenTimer.seconds(s.now - emptySince)
                    + ", app giữ vị trí " + clock(prevCur) + " | " + context(s));
        }
        resetSeen = false;
        emptySince = -1;

        // Giữa hai quảng cáo, hoặc ngay sau quảng cáo cuối, video chính còn trống (chưa có thời lượng, vị trí 0:00):
        // đó là bước chuyển bình thường, không báo là lùi vị trí, tự dừng hay đứng hình.
        if (adPending && s.dur <= 0 && lastAdAt >= 0 && s.now - lastAdAt <= GAP_MAX_MS) {
            bufferStart = 0;
            bufferReported = false;
            prevAt = s.now;
            if (!gapWarned && s.now - lastAdAt >= GAP_WARN_MS) {
                gapWarned = true;
                emit(out, "adgap", s.now, true, "Sau quảng cáo video chính vẫn trống sau " + OpenTimer.seconds(s.now - lastAdAt)
                        + " | " + context(s));
            }
            checkError(out, s);
            return out;
        }

        boolean backFromAd = adPending;
        if (backFromAd) {
            adPending = false;
            long diff = preAdCur >= 0 ? s.cur - preAdCur : 0;
            String verdict;
            if (preAdCur < 0) verdict = "không rõ vị trí trước quảng cáo";
            else if (Math.abs(diff) <= AFTER_AD_TOLERANCE_MS) verdict = "trước quảng cáo " + clock(preAdCur) + ", khớp";
            else verdict = "trước quảng cáo " + clock(preAdCur) + ", LỆCH " + (diff < 0 ? "lùi " : "tiến ")
                    + OpenTimer.seconds(Math.abs(diff));
            emit(out, "adback", s.now, true, (verdict.contains("LỆCH") ? MARK : "") + "Hết quảng cáo, video chính chạy lại ở " + clock(s.cur)
                    + " (" + verdict + ") | " + context(s));
        }

        if (havePrev && sameVideo) {
            if (!backFromAd) checkPosition(out, s); // sau quảng cáo đã có dòng riêng ở trên
            checkDuration(out, s);
            checkPause(out, s);
        }
        checkBuffering(out, s);
        checkError(out, s);
        checkPageChanges(out, s);

        prevCur = s.cur;
        if (s.dur > 0) prevDur = s.dur;
        prevPaused = s.paused;
        prevBuffering = s.buffering;
        prevRate = s.rate > 0 ? s.rate : 1;
        prevAt = s.now;
        if (!id.isEmpty()) prevId = id;
        if (s.pageUptime >= 0) prevUptime = s.pageUptime;
        havePrev = true;
        return out;
    }

    /** Đang có quảng cáo hoặc đang đợi video chính trở lại sau quảng cáo (kể cả khoảng trống giữa hai quảng cáo). */
    boolean adTransition() {
        return adPending;
    }

    private void beginSegment(Sample s) {
        segStart = s.now;
        segDur = s.adDur;
        skipAt = -1;
        segBackground = s.background;
    }

    /** Ghi một dòng cho quảng cáo vừa hết: dài bao lâu, hiện bao lâu, app có bấm Bỏ qua không và sau bao lâu. */
    private void endSegment(List<String> out, long now) {
        if (segStart < 0) return;
        long shown = Math.max(0, lastAdAt - segStart);
        StringBuilder sb = new StringBuilder("Hết quảng cáo dài ").append(lengthText(segDur)).append(" sau khoảng ")
                .append(OpenTimer.seconds(shown));
        if (skipAt >= 0) {
            sb.append(", app bấm Bỏ qua sau ").append(OpenTimer.seconds(skipAt - segStart));
            if (segDur > shown + 1000) sb.append(", rút bớt khoảng ").append(OpenTimer.seconds(segDur - shown));
        } else if (segBackground) {
            sb.append(", chạy nền nên app không bấm Bỏ qua");
        } else {
            sb.append(", nút Bỏ qua không hiện nên app không bấm");
        }
        segStart = -1;
        emit(out, "adend", now, true, sb.toString());
    }

    private void checkPosition(List<String> out, Sample s) {
        if (s.cur <= 0 && prevCur <= 0) return;
        boolean quiet = userAt >= 0 && s.now - userAt < QUIET_MS;
        if (quiet) return;
        if (appTarget >= 0 && appAt >= 0 && s.now - appAt < QUIET_MS && Math.abs(s.cur - appTarget) < BACK_MS) return; // đúng chỗ app vừa tua tới
        long delta = s.cur - prevCur;
        long dt = Math.max(0, s.now - prevAt);
        long expected = (!prevPaused && !prevBuffering) ? (long) (dt * prevRate) : 0;
        long base = s.dur > 0 ? s.dur : prevDur;
        boolean nearEnd = base > 0 && prevCur >= base - 5000;
        if (delta < -BACK_MS) {
            if (nearEnd && s.cur < 3000) return; // hết video hay lặp lại từ đầu
            emit(out, "posback", s.now, false, "Vị trí lùi " + OpenTimer.seconds(-delta) + ": " + clock(prevCur) + " → "
                    + clock(s.cur) + " | " + context(s));
        } else if (delta - expected > FORWARD_MS) {
            emit(out, "posfwd", s.now, false, "Vị trí nhảy tới " + OpenTimer.seconds(delta - expected) + " so với thời gian trôi: "
                    + clock(prevCur) + " → " + clock(s.cur) + " | " + context(s));
        }
    }

    private void checkDuration(List<String> out, Sample s) {
        if (s.dur > 0 && prevDur > 0 && Math.abs(s.dur - prevDur) > DUR_CHANGE_MS) {
            emit(out, "dur", s.now, false, "Thời lượng đổi: " + clock(prevDur) + " → " + clock(s.dur) + " | " + context(s));
        }
    }

    private void checkPause(List<String> out, Sample s) {
        boolean quiet = userAt >= 0 && s.now - userAt < QUIET_MS;
        boolean nearEnd = s.dur > 0 && s.cur >= s.dur - 2000;
        if (s.paused && !prevPaused && !s.userPaused && !quiet && !nearEnd) {
            pauseStart = s.now;
            pauseReported = true;
            emit(out, "pause", s.now, true, "Video tự dừng (không phải do bạn) | " + context(s));
        } else if (!s.paused && pauseReported) {
            pauseReported = false;
            emit(out, "resume", s.now, true, "Video chạy lại sau " + OpenTimer.seconds(s.now - pauseStart) + " dừng | " + context(s));
        } else if (s.userPaused && pauseReported) {
            pauseReported = false; // người dùng tự dừng tiếp: không còn là tự dừng
        }
    }

    private void checkBuffering(List<String> out, Sample s) {
        if (s.buffering) {
            if (bufferStart == 0) bufferStart = s.now;
            if (!bufferReported && s.now - bufferStart >= STALL_MS) {
                bufferReported = true;
                emit(out, "stall", s.now, true, "Đứng hình: đang chạy mà thiếu dữ liệu " + OpenTimer.seconds(s.now - bufferStart)
                        + " | " + context(s));
            }
        } else if (bufferStart != 0) {
            if (bufferReported) {
                emit(out, "stallend", s.now, true, "Hết đứng hình sau " + OpenTimer.seconds(s.now - bufferStart) + " | " + context(s));
            }
            bufferStart = 0;
            bufferReported = false;
        }
    }

    private void checkError(List<String> out, Sample s) {
        if (s.errorCode != 0 && s.errorCode != lastError) {
            emit(out, "error", s.now, true, "Lỗi video, mã " + s.errorCode + " | " + context(s));
        }
        lastError = s.errorCode;
    }

    private void checkPageChanges(List<String> out, Sample s) {
        if (s.readyState > 0 && s.rate > 0 && Math.abs(s.rate - s.wantedRate) > 0.01 && Math.abs(s.rate - lastLoggedRate) > 0.01) {
            lastLoggedRate = s.rate;
            emit(out, "rate", s.now, false, "Trang đặt tốc độ " + rateText(s.rate) + ", app muốn " + rateText(s.wantedRate)
                    + (s.background ? "" : " (app sẽ sửa lại)") + " | " + context(s));
        } else if (Math.abs(s.rate - s.wantedRate) <= 0.01) {
            lastLoggedRate = s.rate;
        }
        if (s.muted) {
            emit(out, "muted", s.now, false, (s.background ? "Tiếng đang tắt" : "Trang tự tắt tiếng (app bật lại)") + " | " + context(s));
        }
        if (s.hidden && !s.background) {
            emit(out, "hidden", s.now, false, "Trang báo đang ẩn dù bạn đang xem trực tiếp | " + context(s));
        }
        if (s.adLingering) {
            emit(out, "adlag", s.now, false, "Cờ quảng cáo còn sót trên video chính | " + context(s));
        }
    }

    /** Bối cảnh ngắn kèm mỗi dòng. */
    String context(Sample s) {
        StringBuilder sb = new StringBuilder();
        sb.append("vị trí ").append(clock(s.cur));
        if (s.dur > 0) sb.append("/").append(clock(s.dur));
        sb.append(", ").append(s.paused ? "dừng" : (s.buffering ? "chạy mà thiếu dữ liệu" : "chạy"));
        sb.append(", readyState ").append(s.readyState);
        sb.append(", tốc độ ").append(rateText(s.rate));
        sb.append(s.background ? ", chạy nền" : ", xem trực tiếp");
        if (lastAdAt >= 0) sb.append(", quảng cáo cuối cách ").append(OpenTimer.seconds(s.now - lastAdAt));
        else sb.append(", chưa thấy quảng cáo");
        if (userAt >= 0 && s.now - userAt < 10000) {
            sb.append(", bạn vừa ").append(userNote).append(" cách ").append(OpenTimer.seconds(s.now - userAt));
        }
        if (appAt >= 0 && s.now - appAt < 10000) {
            sb.append(", app vừa ").append(appNote).append(" cách ").append(OpenTimer.seconds(s.now - appAt));
        }
        return sb.toString();
    }

    /** Ghi một dòng, có giới hạn tần suất theo loại (trừ loại báo mốc quan trọng) và giới hạn chung. */
    private void emit(List<String> out, String kind, long now, boolean important, String text) {
        Long last = lastAt.get(kind);
        if (!important && last != null && now - last < MIN_GAP_MS) {
            Integer n = skipped.get(kind);
            skipped.put(kind, n == null ? 1 : n + 1);
            return;
        }
        for (int i = recent.size() - 1; i >= 0; i--) {
            if (now - recent.get(i) > BURST_WINDOW_MS) recent.remove(i);
        }
        if (recent.size() >= BURST_MAX) {
            burstDropped++;
            return;
        }
        recent.add(now);
        lastAt.put(kind, now);
        StringBuilder line = new StringBuilder(ANOMALY_KINDS.contains(kind) ? MARK + text : text);
        Integer n = skipped.remove(kind);
        if (n != null) line.append(" [bỏ qua ").append(n).append(" dòng cùng loại trước đó]");
        if (burstDropped > 0) {
            line.append(" [bỏ qua ").append(burstDropped).append(" dòng khác vì quá nhiều]");
            burstDropped = 0;
        }
        out.add(line.toString());
    }

    /** Vị trí kiểu m:ss hoặc h:mm:ss. */
    static String clock(long ms) {
        long total = Math.max(0, ms) / 1000;
        long h = total / 3600;
        long m = (total % 3600) / 60;
        long sec = total % 60;
        if (h > 0) return h + ":" + (m < 10 ? "0" : "") + m + ":" + (sec < 10 ? "0" : "") + sec;
        return m + ":" + (sec < 10 ? "0" : "") + sec;
    }

    private static String lengthText(long ms) {
        return ms > 0 ? OpenTimer.seconds(ms) : "chưa biết";
    }

    private static String rateText(double r) {
        long hundredths = Math.round(r * 100);
        return (hundredths / 100) + "," + ((hundredths % 100) < 10 ? "0" : "") + (hundredths % 100);
    }
}
