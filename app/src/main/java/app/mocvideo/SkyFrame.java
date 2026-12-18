package app.mocvideo;

/**
 * Khung vẽ chung của bầu trời sao ở trang chủ trình duyệt. Bầu trời phải liền một mảnh dù được vẽ trên nhiều view
 * (nền cả màn hình ở hàng trên và thanh dưới, nền riêng của phần thân), và không được "nhảy" khi bàn phím hiện lên
 * làm màn hình thấp xuống, nên khung nhớ chiều cao lớn nhất đã thấy ở bề rộng hiện tại. Không dùng Android để kiểm thử được.
 */
final class SkyFrame {
    private int width;
    private int height;

    int width() {
        return width;
    }

    int height() {
        return height;
    }

    /**
     * Báo kích thước hiện tại của màn hình trình duyệt. Kích thước không hợp lệ (&lt;= 0) bị bỏ qua. Đổi bề rộng
     * (xoay màn hình, chia đôi màn hình) thì lấy luôn kích thước mới; cùng bề rộng thì chỉ cao lên chứ không thấp xuống.
     * Trả về true nếu khung đã đổi, để nơi gọi vẽ lại.
     */
    boolean update(int w, int h) {
        if (w <= 0 || h <= 0) return false;
        if (w != width) {
            width = w;
            height = h;
            return true;
        }
        if (h > height) {
            height = h;
            return true;
        }
        return false;
    }
}
