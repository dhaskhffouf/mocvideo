package app.mocvideo;

/**
 * Nhận ra cú chạm lên khung video: chạm giữa, bấm đúp hai bên (tua), và chạm tiếp liền sau đó (tua thêm).
 * Không dùng gì của Android nên kiểm thử được bằng JUnit; giờ truyền vào từ bên ngoài.
 */
final class TapGesture {
    /** Chưa rõ là chạm đơn hay chạm đầu của bấm đúp: bên gọi chờ một lúc rồi mới xử lý như chạm đơn. */
    static final int WAIT = 0;
    /** Chạm vùng giữa: bật/tắt nút điều khiển ngay. */
    static final int CENTER = 1;
    static final int SEEK_BACK = 2, SEEK_FORWARD = 3;

    private final long doubleTapMs, chainMs;
    private final float sideFraction;
    private int lastSide, chainSide, chainCount;
    private long lastAt, chainUntil;
    private boolean hasLast;

    /** sideFraction: phần chiều ngang mỗi bên được tính là vùng tua (0,4 = 40% trái và 40% phải). */
    TapGesture(long doubleTapMs, long chainMs, float sideFraction) {
        this.doubleTapMs = doubleTapMs;
        this.chainMs = chainMs;
        this.sideFraction = sideFraction;
    }

    /** -1 trái, 1 phải, 0 giữa. */
    int sideOf(float x, int width) {
        if (width <= 0) return 0;
        if (x < width * sideFraction) return -1;
        if (x > width * (1f - sideFraction)) return 1;
        return 0;
    }

    int tap(float x, int width, long now) {
        int side = sideOf(x, width);
        if (side == 0) {
            reset();
            return CENTER;
        }
        if (chainSide == side && now <= chainUntil) return seek(side, now);
        if (hasLast && lastSide == side && now - lastAt <= doubleTapMs) {
            hasLast = false;
            chainCount = 0;
            return seek(side, now);
        }
        hasLast = true;
        lastSide = side;
        lastAt = now;
        chainSide = 0;
        chainCount = 0;
        return WAIT;
    }

    private int seek(int side, long now) {
        chainSide = side;
        chainCount++;
        chainUntil = now + chainMs;
        return side < 0 ? SEEK_BACK : SEEK_FORWARD;
    }

    /** Số lần đã tua liên tiếp (1 sau lần bấm đúp đầu). */
    int chainCount() {
        return chainCount;
    }

    /** Chuỗi tua liên tiếp đã hết hạn. */
    void endChain() {
        chainSide = 0;
        chainCount = 0;
    }

    void reset() {
        hasLast = false;
        endChain();
    }
}
