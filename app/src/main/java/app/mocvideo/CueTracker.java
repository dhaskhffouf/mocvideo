package app.mocvideo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Bản thử: đoạn cắt mốc quảng cáo (xem {@link YtAdCut}) xóa hết mốc khỏi dữ liệu trang nên log không cho biết video có đi
 * qua mốc nào không. Đoạn cắt giữ lại các mốc (chỉ là số mili giây, theo từng video); lớp này theo dõi vị trí xem và ghi một
 * dòng mỗi khi vị trí đi qua một hay nhiều mốc, để mỗi lần thử đều tự chứng minh được là đi qua mốc mà không có quảng cáo.
 * Chỉ tính toán, không dùng Android.
 */
final class CueTracker {
    /** Vị trí nhảy quá khoảng này giữa hai lần hỏi thì coi là tua, không phải xem bình thường. */
    static final long NORMAL_STEP_MS = 6000;
    /** Tối đa bấy nhiêu mốc được liệt kê trong một dòng. */
    static final int MAX_LISTED = 5;
    static final int MAX_CUES = 100;

    private long[] cues = new long[0];
    private long prev = -1;

    /** Video mới hoặc trang mới: quên mốc và vị trí cũ. */
    void reset() {
        cues = new long[0];
        prev = -1;
    }

    int count() {
        return cues.length;
    }

    /** Đặt các mốc (ms). Mốc không dương bị bỏ (không thể đi qua), trùng nhau bị gộp. */
    void setCues(long[] ms) {
        List<Long> list = new ArrayList<Long>();
        if (ms != null) {
            for (long v : ms) {
                if (v > 0 && !list.contains(v) && list.size() < MAX_CUES) list.add(v);
            }
        }
        long[] a = new long[list.size()];
        for (int i = 0; i < a.length; i++) a[i] = list.get(i);
        Arrays.sort(a);
        cues = a;
    }

    /**
     * Lấy các mốc từ kết quả của {@link AdProbe#JS} (đúng như WebView trả về, tức là chuỗi JSON bọc thêm một lớp nháy kép).
     * Trả về mảng rỗng nếu không đọc được.
     */
    static long[] parseProbe(String webViewResult) {
        try {
            if (webViewResult == null || webViewResult.equals("null") || webViewResult.length() < 3) return new long[0];
            String raw = new JSONArray("[" + webViewResult + "]").getString(0);
            JSONArray a = new JSONObject(raw).optJSONArray("cues");
            if (a == null) return new long[0];
            long[] r = new long[Math.min(a.length(), MAX_CUES)];
            for (int i = 0; i < r.length; i++) r[i] = a.optLong(i, -1);
            return r;
        } catch (Exception e) {
            return new long[0];
        }
    }

    /**
     * Gọi mỗi lần biết vị trí thật của video chính (không gọi lúc có quảng cáo hay lúc video trống).
     *
     * @return dòng cần ghi nếu vị trí vừa đi qua mốc, ngược lại null
     */
    String observe(long curMs) {
        long before = prev;
        prev = curMs;
        if (cues.length == 0 || before < 0 || curMs <= before) return null;
        List<Long> crossed = new ArrayList<Long>();
        for (long c : cues) {
            if (c > before && c <= curMs) crossed.add(c);
        }
        if (crossed.isEmpty()) return null;
        long step = curMs - before;
        if (crossed.size() == 1 && step <= NORMAL_STEP_MS) {
            return "Vị trí vừa qua mốc quảng cáo " + PlaybackWatch.clock(crossed.get(0)) + " (đã cắt, chưa thấy quảng cáo)";
        }
        StringBuilder sb = new StringBuilder("Vị trí đi từ ").append(PlaybackWatch.clock(before)).append(" tới ")
                .append(PlaybackWatch.clock(curMs)).append(", đi qua ").append(crossed.size()).append(" mốc quảng cáo (");
        for (int i = 0; i < crossed.size() && i < MAX_LISTED; i++) {
            if (i > 0) sb.append(", ");
            sb.append(PlaybackWatch.clock(crossed.get(i)));
        }
        if (crossed.size() > MAX_LISTED) sb.append(", …");
        sb.append("; đã cắt, chưa thấy quảng cáo)");
        return sb.toString();
    }
}
