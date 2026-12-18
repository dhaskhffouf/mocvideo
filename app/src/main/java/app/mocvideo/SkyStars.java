package app.mocvideo;

import java.util.Random;

/**
 * Vị trí các ngôi sao của nền bầu trời sao ở trang chủ trình duyệt (StarrySky vẽ lên màn hình).
 * Không dùng Android để chạy được trong bài kiểm thử. Cùng một hạt giống thì luôn ra cùng một bầu trời,
 * và n sao đầu của danh sách giống hệt nhau dù xin nhiều hay ít, nên có thể tạo tối đa một lần rồi lấy một phần.
 */
final class SkyStars {
    private SkyStars() {
    }

    /** Một ngôi sao: x, y là tỉ lệ 0..1 trong khung vẽ; radius 1, 2 hoặc 3 (tính theo màn rộng 1280 px); brightness 110..255. */
    static final class Star {
        final float x;
        final float y;
        final int radius;
        final int brightness;

        Star(float x, float y, int radius, int brightness) {
            this.x = x;
            this.y = y;
            this.radius = radius;
            this.brightness = brightness;
        }
    }

    static final int MIN_BRIGHTNESS = 110;
    static final int MAX_BRIGHTNESS = 255;
    /** Bề rộng màn dùng làm chuẩn cho radius của sao. */
    static final int REFERENCE_WIDTH = 1280;
    /** Mật độ: khoảng một sao trên mỗi 5100 điểm ảnh vuông, như hình mẫu đã duyệt. */
    static final int PIXELS_PER_STAR = 5100;
    static final int MIN_COUNT = 80;
    static final int MAX_COUNT = 700;
    /** Bán kính nhỏ nhất khi vẽ, để sao không biến mất trên màn nhỏ. */
    static final float MIN_RADIUS_PX = 0.9f;

    /** Cỡ sao hay gặp theo tỉ lệ: nhỏ (1) một nửa, vừa (2) một phần ba, lớn (3) một phần sáu. */
    private static final int[] RADIUS_CHOICES = {1, 1, 1, 2, 2, 3};

    /** Số sao nên vẽ cho khung rộng x cao điểm ảnh: theo diện tích, kẹp trong MIN_COUNT..MAX_COUNT. */
    static int countFor(int widthPx, int heightPx) {
        if (widthPx <= 0 || heightPx <= 0) return MIN_COUNT;
        long area = (long) widthPx * (long) heightPx;
        long n = area / PIXELS_PER_STAR;
        if (n < MIN_COUNT) return MIN_COUNT;
        if (n > MAX_COUNT) return MAX_COUNT;
        return (int) n;
    }

    /** Tạo count ngôi sao theo hạt giống seed. count âm thì coi như 0. */
    static Star[] generate(int count, long seed) {
        if (count < 0) count = 0;
        Random random = new Random(seed);
        Star[] stars = new Star[count];
        for (int i = 0; i < count; i++) {
            float x = random.nextFloat();
            float y = random.nextFloat();
            int radius = RADIUS_CHOICES[random.nextInt(RADIUS_CHOICES.length)];
            int brightness = MIN_BRIGHTNESS + random.nextInt(MAX_BRIGHTNESS - MIN_BRIGHTNESS + 1);
            stars[i] = new Star(x, y, radius, brightness);
        }
        return stars;
    }

    /** Màu ARGB của sao: trắng hơi ngả xanh, càng sáng càng trắng. */
    static int colorOf(int brightness) {
        int b = Math.max(0, Math.min(255, brightness));
        int blue = Math.min(255, b + 20);
        return 0xFF000000 | (b << 16) | (b << 8) | blue;
    }

    /** Bán kính vẽ (điểm ảnh) của sao trên khung rộng widthPx: tỉ lệ theo REFERENCE_WIDTH, không nhỏ hơn MIN_RADIUS_PX. */
    static float radiusPx(Star star, int widthPx) {
        float r = star.radius * (float) widthPx / REFERENCE_WIDTH;
        return Math.max(MIN_RADIUS_PX, r);
    }
}
