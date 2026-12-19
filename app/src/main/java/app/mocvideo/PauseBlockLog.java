package app.mocvideo;

/**
 * Bản thử: YouTube gọi lệnh dừng liên tục khi trang không có focus, và app chặn hết. Ghi mỗi lệnh một dòng làm nhật ký tràn
 * (log bản 19: 88 dòng giống hệt trong 24 giây). Lớp này gộp lại: lần đầu mỗi trang ghi đầy đủ, sau đó tối đa một dòng mỗi
 * vài giây kèm số lệnh đã chặn; chuỗi gọi khác hoặc có hộp thoại thì ghi đầy đủ ngay (vẫn cách nhau một chút, trừ hộp thoại).
 * Chỉ tính toán, không dùng Android.
 */
final class PauseBlockLog {
    /** Hai dòng cách nhau ít nhất khoảng này (trừ dòng có hộp thoại). */
    static final long GAP_MS = 5000;

    private int seen;
    private String lastStack;
    private long lastLineAt = -1;
    private int countAtLastLine;

    /** Trang mới: đếm lại từ đầu. */
    void reset() {
        seen = 0;
        lastStack = null;
        lastLineAt = -1;
        countAtLastLine = 0;
    }

    /**
     * @param count tổng số lệnh dừng đã chặn trên trang này (do trang đếm)
     * @param stack chuỗi gọi của lệnh dừng gần nhất
     * @param dialog nội dung hộp thoại YouTube đi kèm (rỗng nếu không có)
     * @param state trạng thái trang và app (đã định dạng sẵn, có thể rỗng)
     * @return dòng cần ghi, hoặc null nếu chưa cần
     */
    String next(long nowMs, int count, String stack, String dialog, String state) {
        if (count < seen) reset(); // trang vừa tải lại
        if (count <= seen) return null;
        seen = count;
        String st = stack == null ? "" : stack;
        String dlg = dialog == null ? "" : dialog;
        String sta = state == null ? "" : state;
        boolean first = lastLineAt < 0;
        if (!first && dlg.isEmpty() && nowMs - lastLineAt < GAP_MS) return null;
        String line;
        if (first || !dlg.isEmpty() || (!st.isEmpty() && !st.equals(lastStack))) {
            line = "Đã chặn lệnh dừng từ YouTube (lần " + count + "): " + st
                    + (dlg.isEmpty() ? "" : " | hộp thoại: " + dlg) + sta;
            lastStack = st;
        } else {
            line = "Đã chặn " + (count - countAtLastLine) + " lệnh dừng từ YouTube trong " + OpenTimer.seconds(nowMs - lastLineAt)
                    + " (tổng " + count + " lần trên trang này, cùng chuỗi gọi như lần ghi đầy đủ)" + sta;
        }
        lastLineAt = nowMs;
        countAtLastLine = count;
        return line;
    }
}
