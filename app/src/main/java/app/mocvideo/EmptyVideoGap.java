package app.mocvideo;

/**
 * Hai lúc phần tử video chính của trang YouTube báo vị trí 0:00 dù video đang xem dở:
 * <ul>
 * <li>Giữa hai quảng cáo, hoặc ngay trước quảng cáo, nó bị rút trống: thời lượng 0, vị trí 0:00 (log bản 17 và 18, khoảng 5 giây).</li>
 * <li>Trang đặt lại phần tử video: vị trí 0:00, readyState 0 (chưa có dữ liệu nào) nhưng thời lượng vẫn còn (log bản 21,
 * lúc 14:49:59, khoảng 2 giây rồi trở lại đúng chỗ cũ).</li>
 * </ul>
 * Nếu app lấy 0:00 đó làm vị trí đang xem thì thanh tua nhảy về đầu và vị trí lưu có thể thành 0. Lớp này nhận ra hai trường
 * hợp đó để app giữ nguyên vị trí đã biết. Về đầu video thật (lặp lại, kéo thanh tua về 0) có readyState khác 0 nên không bị
 * chặn. Chỉ tính toán, không dùng Android.
 */
final class EmptyVideoGap {
    private EmptyVideoGap() {
    }

    /**
     * @param curMs vị trí trang vừa báo
     * @param durMs thời lượng trang vừa báo
     * @param readyState readyState của phần tử video (0 = chưa có dữ liệu), âm nếu không biết
     * @param knownPosMs vị trí app đã biết trước đó
     * @param knownDurMs thời lượng app đã biết trước đó
     * @return true nếu mẫu này là video chính đang trống hay vừa bị đặt lại, không nên ghi đè vị trí đã biết
     */
    static boolean isEmpty(long curMs, long durMs, int readyState, long knownPosMs, long knownDurMs) {
        if (curMs > 0 || knownPosMs <= 0) return false;
        return (durMs <= 0 && knownDurMs > 0) || readyState == 0;
    }

    /** Như trên khi không biết readyState: chỉ nhận ra phần tử bị rút trống (thời lượng 0). */
    static boolean isEmpty(long curMs, long durMs, long knownPosMs, long knownDurMs) {
        return isEmpty(curMs, durMs, -1, knownPosMs, knownDurMs);
    }
}
