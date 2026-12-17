package app.mocvideo;

/**
 * Phần đã đệm trên thanh thời lượng: vẽ mờ hơn phần đã chạy, từ đầu tới chỗ đã tải sẵn.
 * Lớp này chỉ tính con số đưa cho thanh; việc đọc vị trí đệm nằm ở trình phát.
 */
final class BufferedBar {

    /**
     * Đoạn JS (chạy trong hàm dò trạng thái YouTube, đã có biến {@code v} là thẻ video): đặt {@code be} là mili giây
     * cuối của vùng đã đệm đang chứa vị trí hiện tại, hoặc -1 nếu không đọc được hay vị trí đang nằm ngoài vùng đệm.
     */
    static final String JS_BUFFERED_END =
            "var be=-1;"
                    + "try{var bfr=v.buffered;"
                    + "for(var bi=0;bi<bfr.length;bi++){"
                    + "if(bfr.start(bi)<=v.currentTime+0.5&&bfr.end(bi)>=v.currentTime){be=Math.round(bfr.end(bi)*1000);}"
                    + "}}catch(e){}";

    private BufferedBar() {
    }

    /**
     * Giá trị phần đệm đưa cho thanh (cùng đơn vị mili giây với vị trí). Luôn nằm trong [vị trí đang xem, tổng thời lượng],
     * để phần mờ không bao giờ ngắn hơn phần đã chạy hay dài hơn video. Trả 0 (không vẽ gì) khi chưa biết thời lượng
     * hoặc chưa biết vị trí đệm (số âm, ví dụ ExoPlayer báo "chưa rõ").
     */
    static int secondary(long bufferedMs, long positionMs, long durationMs) {
        if (durationMs <= 0 || bufferedMs < 0) return 0;
        long duration = Math.min(durationMs, Integer.MAX_VALUE);
        long position = Math.max(0, Math.min(positionMs, duration));
        long end = Math.max(position, Math.min(bufferedMs, duration));
        return (int) end;
    }
}
