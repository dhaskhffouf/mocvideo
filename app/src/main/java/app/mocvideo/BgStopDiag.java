package app.mocvideo;

/**
 * Bản thử: khi video YouTube tự dừng lúc chạy nền (không phải bạn bấm), dựng dòng nhật ký nói rõ lúc đó máy và video ra sao,
 * kèm một "gợi ý" nguyên nhân, để biết nguyên nhân thật (ví dụ app khác có tiếng chiếm quyền âm thanh) trước khi đổi cách chạy.
 * Chỉ dựng chữ từ các số đã đọc, không dùng Android. Số -1 hay chuỗi rỗng nghĩa là không đọc được.
 */
final class BgStopDiag {
    private BgStopDiag() {
    }

    /** Ảnh chụp tình trạng máy và video tại một thời điểm. */
    static final class Snapshot {
        /** Từ lúc vào chạy nền tới lúc chụp (ms), -1 nếu không rõ. */
        long sinceBgMs = -1;
        /** 1 sáng, 0 tắt, -1 không rõ. */
        int screenOn = -1;
        /** 1 bật, 0 tắt, -1 không rõ. */
        int powerSave = -1;
        /** 1 đang Doze, 0 không, -1 không rõ. */
        int doze = -1;
        /** AudioManager.isMusicActive: 1, 0, -1. */
        int musicActive = -1;
        /** Số luồng âm thanh đang phát trên máy, -1 không rõ. */
        int playbackCount = -1;
        /** AudioManager.getMode: 0 bình thường, 1 chuông, 2 cuộc gọi, 3 đàm thoại; -1 không rõ. */
        int audioMode = -1;
        int musicVolume = -1;
        int musicVolumeMax = -1;
        int readyState = -1;
        int networkState = -1;
        /** Dữ liệu đệm còn phía trước vị trí đang xem (ms), -1 không rõ. */
        long bufferedAheadMs = -1;
        int videoError;
        /** 1 video tắt tiếng, 0 không, -1 không rõ. */
        int muted = -1;
        /** Âm lượng của phần tử video, 0..100, -1 không rõ. */
        int volumePct = -1;
        /** document.visibilityState, rỗng nếu không rõ. */
        String visibility = "";
        /** Số lệnh dừng bị chặn trong khoảng gần đây, -1 không rõ. */
        int blockedRecent = -1;
        /** Tên lỗi nếu lệnh phát của app bị từ chối, rỗng nếu không có. */
        String playError = "";
        /** Từ lệnh pause cuối cùng mà trang gọi được (ms): -2 không rõ, -1 chưa có lệnh nào, từ 0 là số ms trước. */
        long lastJsPauseAgoMs = -2;
    }

    /** Đếm số lần tăng của một bộ đếm trong một khoảng thời gian gần đây (để biết số lệnh dừng bị chặn 10 s trước). */
    static final class RecentCount {
        private final long[] times = new long[16];
        private final int[] counts = new int[16];
        private int n;
        private int head;

        void reset() {
            n = 0;
            head = 0;
        }

        void add(long nowMs, int count) {
            if (n > 0) {
                int last = (head + n - 1) % times.length;
                if (count < counts[last]) reset(); // trang tải lại, bộ đếm về 0
            }
            if (n == times.length) {
                head = (head + 1) % times.length;
                n--;
            }
            int at = (head + n) % times.length;
            times[at] = nowMs;
            counts[at] = count;
            n++;
        }

        /** Số lần tăng từ mẫu cũ nhất còn nằm trong khoảng windowMs (tính tới mẫu mới nhất); -1 nếu chưa có mẫu. */
        int increase(long nowMs, long windowMs) {
            if (n == 0) return -1;
            int last = (head + n - 1) % times.length;
            int base = counts[last];
            for (int i = 0; i < n; i++) {
                int at = (head + i) % times.length;
                if (nowMs - times[at] <= windowMs) {
                    base = counts[at];
                    break;
                }
            }
            return Math.max(0, counts[last] - base);
        }
    }

    /** Dòng chẩn đoán lúc video vừa dừng khi chạy nền. */
    static String stopLine(Snapshot s) {
        StringBuilder sb = new StringBuilder("Video dừng khi chạy nền, không phải bạn bấm");
        if (s.sinceBgMs >= 0) sb.append(": ").append(OpenTimer.seconds(s.sinceBgMs)).append(" sau khi vào chạy nền");
        appendSystem(sb, s);
        appendVideo(sb, s);
        if (s.blockedRecent >= 0) sb.append(" | lệnh dừng của YouTube bị chặn trong 10 s trước: ").append(s.blockedRecent);
        if (!s.playError.isEmpty()) sb.append(" | lệnh phát của app bị từ chối: ").append(s.playError);
        sb.append(" | gợi ý: ").append(hint(s, true));
        return sb.toString();
    }

    /** Dòng ghi tiếp khi vẫn còn dừng sau vài giây. */
    static String followUpLine(Snapshot s, long stoppedMs) {
        StringBuilder sb = new StringBuilder("Video vẫn dừng sau ").append(OpenTimer.seconds(stoppedMs)).append(" (chạy nền)");
        appendSystem(sb, s);
        appendVideo(sb, s);
        sb.append(" | gợi ý: ").append(hint(s, true));
        return sb.toString();
    }

    /** Dòng ngắn ghi tình trạng máy lúc vào chạy nền hay lúc quay lại (video của app thường đang phát nên số luồng âm thanh gồm cả nó). */
    static String edgeLine(String when, Snapshot s) {
        StringBuilder sb = new StringBuilder("Tình trạng máy ").append(when);
        appendSystem(sb, s);
        return sb.toString();
    }

    private static void appendSystem(StringBuilder sb, Snapshot s) {
        sb.append(" | màn hình ").append(s.screenOn == 1 ? "sáng" : s.screenOn == 0 ? "tắt" : "không rõ");
        sb.append(" | tiết kiệm pin: ").append(yn(s.powerSave));
        sb.append(", Doze: ").append(yn(s.doze));
        sb.append(" | âm thanh trên máy: ");
        sb.append(s.playbackCount >= 0 ? s.playbackCount + " luồng đang phát" : "số luồng không đọc được");
        sb.append(", isMusicActive ").append(yn(s.musicActive));
        sb.append(" | chế độ âm thanh: ").append(modeName(s.audioMode));
        if (s.musicVolume >= 0) sb.append(" | âm lượng nhạc ").append(s.musicVolume).append('/').append(s.musicVolumeMax);
    }

    private static void appendVideo(StringBuilder sb, Snapshot s) {
        sb.append(" | video: readyState ").append(s.readyState);
        sb.append(", networkState ").append(s.networkState);
        sb.append(", đệm còn ").append(s.bufferedAheadMs >= 0 ? OpenTimer.seconds(s.bufferedAheadMs) : "không rõ");
        sb.append(", lỗi ").append(s.videoError);
        sb.append(", tiếng ").append(s.muted == 1 ? "tắt" : s.muted == 0 ? "bật" : "không rõ");
        if (s.volumePct >= 0) sb.append(", âm lượng ").append(s.volumePct).append('%');
        if (!s.visibility.isEmpty()) sb.append(", trang ").append(s.visibility);
        if (s.lastJsPauseAgoMs == -1) sb.append(", chưa có lệnh pause nào từ trang");
        else if (s.lastJsPauseAgoMs >= 0) sb.append(", lệnh pause cuối từ trang cách ").append(OpenTimer.seconds(s.lastJsPauseAgoMs));
    }

    /** Gợi ý nguyên nhân, chỉ là suy đoán từ các số trên. {@code stopped} = video của app đang dừng. */
    static String hint(Snapshot s, boolean stopped) {
        if (s.audioMode == 2 || s.audioMode == 3) {
            return "máy đang trong cuộc gọi hay đàm thoại, hệ thống nhường âm thanh cho cuộc gọi";
        }
        if (stopped && (s.playbackCount > 0 || s.musicActive == 1)) {
            String why = "video của app đã dừng mà máy vẫn đang phát âm thanh, nhiều khả năng app khác đã chiếm quyền âm thanh";
            if (s.lastJsPauseAgoMs == -1 || s.lastJsPauseAgoMs > 5000) why += " (trang không ra lệnh dừng)";
            return why;
        }
        if (!s.playError.isEmpty()) {
            return "lệnh phát của app bị trình duyệt từ chối (" + s.playError + ")";
        }
        if (s.videoError != 0) {
            return "video báo lỗi mã " + s.videoError;
        }
        if (s.screenOn == 0 && (s.doze == 1 || s.powerSave == 1)) {
            return "màn hình tắt kèm Doze hay tiết kiệm pin, hệ thống có thể đang hạn chế app";
        }
        if (s.readyState >= 0 && s.readyState < 3 && s.bufferedAheadMs == 0) {
            return "video hết dữ liệu đệm, có thể do mạng chứ không phải do âm thanh";
        }
        if (s.muted == 1 || s.volumePct == 0) {
            return "video đang tắt tiếng";
        }
        return "chưa thấy nguyên nhân rõ trong các số trên";
    }

    private static String yn(int v) {
        return v == 1 ? "có" : v == 0 ? "không" : "không rõ";
    }

    private static String modeName(int mode) {
        switch (mode) {
            case 0:
                return "bình thường";
            case 1:
                return "đang đổ chuông";
            case 2:
                return "đang trong cuộc gọi";
            case 3:
                return "đang đàm thoại";
            default:
                return "không rõ";
        }
    }
}
