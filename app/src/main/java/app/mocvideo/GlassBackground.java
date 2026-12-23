package app.mocvideo;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** Nền kiểu kính: xanh đêm với ba mảng sáng mờ (xanh, tím, ngọc) để thẻ trong mờ nổi lên. */
final class GlassBackground extends Drawable {
    /** Tâm theo tỉ lệ khung (x, y) và bán kính theo tỉ lệ đường chéo. */
    private static final float[][] BLOBS = {{0.20f, 0.10f, 0.45f}, {0.92f, 0.40f, 0.42f}, {0.30f, 0.98f, 0.45f}};
    private static final int[] COLORS = {0xff3a5bd9, 0xff8a3df0, 0xff12a3b8};

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Shader[] shaders;
    private int shaderWidth, shaderHeight;
    private int alpha = 255;

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        if (b.isEmpty() || alpha <= 0) return;
        int saved = alpha < 255 ? canvas.saveLayerAlpha(b.left, b.top, b.right, b.bottom, alpha) : -1;
        canvas.drawColor(Ui.BG);
        if (shaders == null || shaderWidth != b.width() || shaderHeight != b.height()) buildShaders(b);
        for (Shader shader : shaders) {
            paint.setShader(shader);
            canvas.drawRect(b, paint);
        }
        paint.setShader(null);
        if (saved >= 0) canvas.restoreToCount(saved);
    }

    private void buildShaders(Rect b) {
        shaderWidth = b.width();
        shaderHeight = b.height();
        float diagonal = (float) Math.sqrt((double) shaderWidth * shaderWidth + (double) shaderHeight * shaderHeight);
        shaders = new Shader[BLOBS.length];
        for (int i = 0; i < BLOBS.length; i++) {
            float cx = b.left + shaderWidth * BLOBS[i][0];
            float cy = b.top + shaderHeight * BLOBS[i][1];
            int center = (COLORS[i] & 0x00ffffff) | 0xd9000000;   // mờ dần từ 85% tới trong suốt, cùng màu
            int edge = COLORS[i] & 0x00ffffff;
            shaders[i] = new RadialGradient(cx, cy, Math.max(1f, diagonal * BLOBS[i][2]),
                    center, edge, Shader.TileMode.CLAMP);
        }
    }

    @Override
    public void setAlpha(int alpha) {
        int a = Math.max(0, Math.min(255, alpha));
        if (a != this.alpha) {
            this.alpha = a;
            invalidateSelf();
        }
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
    }

    @Override
    public int getOpacity() {
        return alpha >= 255 ? PixelFormat.OPAQUE : PixelFormat.TRANSLUCENT;
    }
}
