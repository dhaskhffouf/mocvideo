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
        /** Số luồng âm thanh ở lần thăm dò ngay trước đó (lúc video còn chạy), -1 không rõ. */
        int countBefore = -1;
        /** Diễn biến số luồng âm thanh mấy giây qua, ví dụ "2 (từ 22,0 s trước) → 3 (từ 1,9 s trước)"; rỗng nếu chưa có. */
        String trend = "";
        /** Loại của các luồng âm thanh đang phát, ví dụ "nhạc/video ×2, thông báo"; rỗng nếu không đọc được. */
        String usages = "";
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

    /** Nhớ số luồng âm thanh ở các lần thăm dò gần đây để thấy luồng nào tăng hay giảm đúng lúc video dừng. */
    static final class StreamTrend {
        private static final int CAP = 24;
        private final long[] times = new long[CAP];
        private final int[] counts = new int[CAP];
        private int n;
        private int head;

        void reset() {
            n = 0;
            head = 0;
        }

        /** Ghi một mẫu; số âm (không đọc được) thì bỏ qua. */
        void add(long nowMs, int count) {
            if (count < 0) return;
            if (n == CAP) {
                head = (head + 1) % CAP;
                n--;
            }
            int at = (head + n) % CAP;
            times[at] = nowMs;
            counts[at] = count;
            n++;
        }

        /** Số luồng ở mẫu mới nhất, -1 nếu chưa có mẫu. */
        int last() {
            return n == 0 ? -1 : counts[(head + n - 1) % CAP];
        }

        /**
         * Gộp các mẫu liên tiếp bằng nhau thành đoạn, mỗi đoạn ghi số luồng và lúc đoạn bắt đầu (cách bây giờ bao lâu).
         * Chỉ giữ tối đa 4 đoạn mới nhất. Rỗng nếu chưa có mẫu.
         */
        String describe(long nowMs) {
            if (n == 0) return "";
            long[] segStart = new long[n];
            int[] segCount = new int[n];
            int segs = 0;
            for (int i = 0; i < n; i++) {
                int at = (head + i) % CAP;
                if (segs == 0 || segCount[segs - 1] != counts[at]) {
                    segStart[segs] = times[at];
                    segCount[segs] = counts[at];
                    segs++;
                }
            }
            StringBuilder sb = new StringBuilder();
            int from = Math.max(0, segs - 4);
            for (int i = from; i < segs; i++) {
                if (i > from) sb.append(" → ");
                sb.append(segCount[i]).append(" (từ ").append(OpenTimer.seconds(nowMs - segStart[i])).append(" trước)");
            }
            return sb.toString();
        }
    }

    /** Tên tiếng Việt của loại âm thanh (AudioAttributes.getUsage). */
    static String usageName(int usage) {
        switch (usage) {
            case 0:
                return "không rõ loại";
            case 1:
                return "nhạc/video";
            case 2:
                return "đàm thoại";
            case 3:
                return "tín hiệu cuộc gọi";
            case 4:
                return "báo thức";
            case 5:
                return "thông báo";
            case 6:
                return "chuông";
            case 7:
                return "thông báo cuộc gọi";
            case 8:
                return "tin nhắn";
            case 9:
                return "tin nhắn trễ";
            case 10:
                return "thông báo sự kiện";
            case 11:
                return "trợ năng";
            case 12:
                return "dẫn đường";
            case 13:
                return "âm thao tác";
            case 14:
                return "trò chơi";
            case 16:
                return "trợ lý ảo";
            default:
                return "loại " + usage;
        }
    }

    /** Gộp danh sách loại âm thanh của các luồng: cùng loại ghi một lần kèm số lượng, theo thứ tự xuất hiện. */
    static String usageSummary(int[] usages) {
        if (usages == null || usages.length == 0) return "";
        int[] kinds = new int[usages.length];
        int[] howMany = new int[usages.length];
        int k = 0;
        for (int u : usages) {
            int at = -1;
            for (int j = 0; j < k; j++) {
                if (kinds[j] == u) {
                    at = j;
                    break;
                }
            }
            if (at < 0) {
                kinds[k] = u;
                howMany[k] = 1;
                k++;
            } else {
                howMany[at]++;
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int j = 0; j < k; j++) {
            if (j > 0) sb.append(", ");
            sb.append(usageName(kinds[j]));
            if (howMany[j] > 1) sb.append(" ×").append(howMany[j]);
        }
        return sb.toString();
    }

    /** Dòng chẩn đoán lúc video vừa dừng khi chạy nền. */
    static String stopLine(Snapshot s) {
        StringBuilder sb = new StringBuilder("Video dừng khi chạy nền, không phải bạn bấm");
        if (s.sinceBgMs >= 0) sb.append(": ").append(OpenTimer.seconds(s.sinceBgMs)).append(" sau khi vào chạy nền");
        appendSystem(sb, s);
        appendVideo(sb, s);
        if (s.blockedRecent >= 0) sb.append(" | lệnh dừng của YouTube bị chặn trong 10 s trước: ").append(s.blockedRecent);
        if (!s.playError.isEmpty()) sb.append(" | lệnh phát của app bị từ chối: ").append(s.playError);
        sb.append(" | gợi ý: ").append(hint(s, true, false));
        return sb.toString();
    }

    /** Dòng ghi tiếp khi vẫn còn dừng sau vài giây. */
    static String followUpLine(Snapshot s, long stoppedMs) {
        StringBuilder sb = new StringBuilder("Video vẫn dừng sau ").append(OpenTimer.seconds(stoppedMs)).append(" (chạy nền)");
        appendSystem(sb, s);
        appendVideo(sb, s);
        sb.append(" | gợi ý: ").append(hint(s, true, true));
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
        if (!s.trend.isEmpty()) sb.append(" | diễn biến số luồng: ").append(s.trend);
        if (!s.usages.isEmpty()) sb.append(" | loại âm thanh đang phát: ").append(s.usages);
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
        return hint(s, stopped, false);
    }

    /**
     * {@code followUp} = dòng ghi sau vài giây, lúc video của app đã dừng hẳn, nên số luồng lúc này không còn tính luồng
     * của video; so với {@link Snapshot#countBefore} thì biết có luồng khác thay thế hay không.
     */
    static String hint(Snapshot s, boolean stopped, boolean followUp) {
        if (s.audioMode == 1) {
            return "máy đang đổ chuông (cuộc gọi tới), hệ thống nhường âm thanh cho cuộc gọi";
        }
        if (s.audioMode == 2 || s.audioMode == 3) {
            return "máy đang trong cuộc gọi hay đàm thoại, hệ thống nhường âm thanh cho cuộc gọi";
        }
        String noPageStop = (s.lastJsPauseAgoMs == -1 || s.lastJsPauseAgoMs > 5000) ? " (trang không ra lệnh dừng)" : "";
        boolean known = s.countBefore >= 0 && s.playbackCount >= 0;
        if (stopped && known && !followUp && s.playbackCount > s.countBefore) {
            return "số luồng âm thanh tăng từ " + s.countBefore + " lên " + s.playbackCount
                    + " đúng lúc video dừng: nhiều khả năng app khác vừa phát âm thanh và lấy quyền âm thanh" + noPageStop;
        }
        if (stopped && known && followUp && s.playbackCount > 0 && s.playbackCount >= s.countBefore) {
            return "sau khi video dừng số luồng âm thanh không giảm (" + s.countBefore + " → " + s.playbackCount
                    + "): có âm thanh khác thay thế, nhiều khả năng app khác đang giữ quyền âm thanh" + noPageStop;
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
        if (stopped && known && followUp) {
            return "số luồng âm thanh giảm đúng phần của video (" + s.countBefore + " → " + s.playbackCount
                    + "): không thấy âm thanh khác thay thế";
        }
        if (stopped && known) {
            return "số luồng âm thanh không đổi lúc dừng (" + s.countBefore + " → " + s.playbackCount
                    + "), chưa đủ để kết luận, xem dòng ghi sau 10 s";
        }
        if (stopped && (s.playbackCount > 0 || s.musicActive == 1)) {
            return "máy đang có âm thanh nhưng chưa biết số luồng trước lúc dừng nên chưa chắc do app khác";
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
