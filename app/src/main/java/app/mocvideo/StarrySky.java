package app.mocvideo;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Nền "bầu trời sao" của trang chủ trình duyệt, tự vẽ bằng code (không dùng ảnh): nền chuyển màu từ xanh đen
 * lên tím, một dải sáng chéo như dải ngân hà, quầng sáng tím ở đáy và các ngôi sao (vị trí do SkyStars tính).
 * Chỉ dùng chuyển màu và hình tròn, không dùng bộ lọc làm mờ nên chạy tốt khi bật tăng tốc phần cứng.
 */
final class StarrySky extends Drawable {
    private static final int TOP_COLOR = Color.rgb(8, 10, 28);
    private static final int BOTTOM_COLOR = Color.rgb(44, 26, 86);
    /** Dải sáng chéo: góc nghiêng, tâm (tỉ lệ khung), nửa bề rộng (tỉ lệ bề rộng khung), màu cộng thêm ở giữa dải. */
    private static final float BAND_ANGLE = -38.66f;
    private static final float BAND_CENTER_X = 0.508f;
    private static final float BAND_CENTER_Y = 0.527f;
    private static final float BAND_HALF_WIDTH = 0.245f;
    private static final int BAND_R = 29;
    private static final int BAND_G = 29;
    private static final int BAND_B = 61;
    /** Mặt cắt hình chuông của dải, lấy mỗi nửa độ lệch chuẩn một điểm, từ -2,5 đến +2,5 lần độ lệch chuẩn. */
    private static final float[] BAND_PROFILE = {
            0.044f, 0.135f, 0.325f, 0.607f, 0.882f, 1f, 0.882f, 0.607f, 0.325f, 0.135f, 0.044f};
    /** Quầng sáng tím ở đáy: tâm hơi thấp hơn đáy khung, bán kính theo bề rộng, màu cộng thêm ở tâm. */
    private static final float GLOW_CENTER_Y = 1.02f;
    private static final float GLOW_RADIUS = 0.70f;
    private static final int GLOW_R = 50;
    private static final int GLOW_G = 27;
    private static final int GLOW_B = 77;
    /** Quầng quanh sao vừa và lớn: bán kính (đơn vị bán kính sao) và màu cộng thêm ở tâm. */
    private static final float HALO_SCALE = 3f;
    private static final float HALO_EXTRA_PX = 10f;
    private static final int HALO_R = 40;
    private static final int HALO_G = 40;
    private static final int HALO_B = 60;
    private static final long STAR_SEED = 5;

    private final SkyStars.Star[] stars = SkyStars.generate(SkyStars.MAX_COUNT, STAR_SEED);
    private final Paint basePaint = new Paint();
    private final Paint bandPaint = new Paint();
    private final Paint glowPaint = new Paint();
    private final Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float bandHalf;
    private int starCount;

    StarrySky() {
        PorterDuffXfermode add = new PorterDuffXfermode(PorterDuff.Mode.ADD);
        bandPaint.setXfermode(add);
        glowPaint.setXfermode(add);
        haloPaint.setXfermode(add);
        // Quầng của một sao: chuyển màu bán kính 1 quanh gốc, mỗi sao phóng to theo canvas khi vẽ
        haloPaint.setShader(new RadialGradient(0f, 0f, 1f, Color.rgb(HALO_R, HALO_G, HALO_B), Color.BLACK,
                Shader.TileMode.CLAMP));
    }

    @Override
    protected void onBoundsChange(Rect bounds) {
        super.onBoundsChange(bounds);
        int w = bounds.width();
        int h = bounds.height();
        if (w <= 0 || h <= 0) return;
        basePaint.setShader(new LinearGradient(0f, 0f, 0f, h, TOP_COLOR, BOTTOM_COLOR, Shader.TileMode.CLAMP));
        bandHalf = BAND_HALF_WIDTH * w;
        int n = BAND_PROFILE.length;
        int[] colors = new int[n];
        float[] positions = new float[n];
        for (int i = 0; i < n; i++) {
            float g = BAND_PROFILE[i];
            colors[i] = Color.rgb(Math.round(BAND_R * g), Math.round(BAND_G * g), Math.round(BAND_B * g));
            positions[i] = i / (float) (n - 1);
        }
        bandPaint.setShader(new LinearGradient(0f, -bandHalf, 0f, bandHalf, colors, positions, Shader.TileMode.CLAMP));
        glowPaint.setShader(new RadialGradient(0.5f * w, GLOW_CENTER_Y * h, GLOW_RADIUS * w,
                Color.rgb(GLOW_R, GLOW_G, GLOW_B), Color.BLACK, Shader.TileMode.CLAMP));
        starCount = Math.min(stars.length, SkyStars.countFor(w, h));
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        int w = b.width();
        int h = b.height();
        if (w <= 0 || h <= 0) return;
        canvas.save();
        canvas.translate(b.left, b.top);
        canvas.drawRect(0f, 0f, w, h, basePaint);
        // dải sáng chéo: vẽ trong hệ tọa độ xoay quanh tâm dải, mặt cắt chạy theo trục dọc
        canvas.save();
        canvas.translate(BAND_CENTER_X * w, BAND_CENTER_Y * h);
        canvas.rotate(BAND_ANGLE);
        float reach = w + h;
        canvas.drawRect(-reach, -bandHalf, reach, bandHalf, bandPaint);
        canvas.restore();
        canvas.drawRect(0f, 0f, w, h, glowPaint);
        for (int i = 0; i < starCount; i++) {
            SkyStars.Star s = stars[i];
            float x = s.x * w;
            float y = s.y * h;
            float r = SkyStars.radiusPx(s, w);
            if (s.radius >= 2) {
                float halo = r * HALO_SCALE + HALO_EXTRA_PX * w / SkyStars.REFERENCE_WIDTH;
                canvas.save();
                canvas.translate(x, y);
                canvas.scale(halo, halo);
                canvas.drawCircle(0f, 0f, 1f, haloPaint);
                canvas.restore();
            }
            starPaint.setColor(SkyStars.colorOf(s.brightness));
            canvas.drawCircle(x, y, r, starPaint);
        }
        canvas.restore();
    }

    @Override
    public void setAlpha(int alpha) {
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.OPAQUE;
    }
}
