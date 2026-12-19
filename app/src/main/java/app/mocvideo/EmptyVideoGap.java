package app.mocvideo;

/**
 * Giữa hai quảng cáo, hoặc ngay trước quảng cáo, phần tử video chính của trang YouTube bị rút trống: thời lượng 0, vị trí
 * 0:00 (log bản 17 và 18: khoảng 5 giây). Nếu app lấy 0:00 đó làm vị trí đang xem thì thanh tua nhảy về đầu và vị trí lưu
 * có thể thành 0. Lớp này nhận ra trường hợp đó để app giữ nguyên vị trí đã biết. Chỉ tính toán, không dùng Android.
 */
final class EmptyVideoGap {
    private EmptyVideoGap() {
    }

    /**
     * @param curMs vị trí trang vừa báo
     * @param durMs thời lượng trang vừa báo
     * @param knownPosMs vị trí app đã biết trước đó
     * @param knownDurMs thời lượng app đã biết trước đó
     * @return true nếu mẫu này là video chính đang trống, không nên ghi đè vị trí đã biết
     */
    static boolean isEmpty(long curMs, long durMs, long knownPosMs, long knownDurMs) {
        return durMs <= 0 && curMs <= 0 && knownDurMs > 0 && knownPosMs > 0;
    }
}
