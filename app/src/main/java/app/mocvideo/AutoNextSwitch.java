package app.mocvideo;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * Công tắc "Tự phát" kiểu YouTube, vẽ hoàn toàn bằng code (không cần ảnh): thanh bo tròn, nút tròn trắng có mũi
 * tên ▶ trượt giữa hai đầu. Bật: thanh xanh, nút ở bên phải, mũi tên xanh. Tắt: thanh tối trong suốt có viền
 * sáng, nút ở bên trái, mũi tên xám. Vùng chạm rộng hơn hình vẽ một chút để dễ bấm.
 */
final class AutoNextSwitch extends View {
    static final int ON_TRACK = 0xF22F6FE0, OFF_TRACK = 0x99000000;
    static final int ON_ARROW = 0xFF2F6FE0, OFF_ARROW = 0xFF7A8090;
    static final int OUTLINE_ALPHA = 0x99;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path arrow = new Path();
    private final float density;
    private boolean checked;
    private float progress; // 0 = tắt, 1 = bật; chạy dần khi đổi trạng thái
    private ValueAnimator animator;

    AutoNextSwitch(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        setClickable(true);
    }

    boolean isChecked() {
        return checked;
    }

    /** Đổi trạng thái. Đang hiện trên màn hình thì trượt mượt, chưa hiện thì nhảy thẳng tới trạng thái mới. */
    void setChecked(boolean on) {
        if (on == checked) return;
        checked = on;
        if (animator != null) animator.cancel();
        final float target = on ? 1f : 0f;
        if (!isShown()) {
            progress = target;
            invalidate();
            return;
        }
        animator = ValueAnimator.ofFloat(progress, target);
        animator.setDuration(140);
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                progress = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        animator.start();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(resolveSize(Math.round(58 * density), widthSpec),
                resolveSize(Math.round(40 * density), heightSpec));
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) animator.cancel();
        progress = checked ? 1f : 0f;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float trackW = Math.min(w, 52 * density);
        float trackH = Math.min(h, 28 * density);
        float left = (w - trackW) / 2f;
        float top = (h - trackH) / 2f;
        float r = trackH / 2f;
        rect.set(left, top, left + trackW, top + trackH);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(mix(OFF_TRACK, ON_TRACK, progress));
        canvas.drawRoundRect(rect, r, r, paint);

        int outline = Math.round(OUTLINE_ALPHA * (1f - progress));
        if (outline > 0) {
            float stroke = 1.2f * density;
            rect.inset(stroke / 2f, stroke / 2f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            paint.setColor((outline << 24) | 0x00FFFFFF);
            canvas.drawRoundRect(rect, r - stroke / 2f, r - stroke / 2f, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        float knobR = r - 3 * density;
        float cx = left + r + (trackW - 2 * r) * progress;
        float cy = top + r;
        paint.setColor(0xFFFFFFFF);
        canvas.drawCircle(cx, cy, knobR, paint);

        float s = knobR * 0.5f;
        arrow.reset();
        arrow.moveTo(cx - s * 0.55f, cy - s);
        arrow.lineTo(cx - s * 0.55f, cy + s);
        arrow.lineTo(cx + s * 0.95f, cy);
        arrow.close();
        paint.setColor(mix(OFF_ARROW, ON_ARROW, progress));
        canvas.drawPath(arrow, paint);
    }

    /** Trộn hai màu ARGB theo từng kênh; t = 0 ra màu a, t = 1 ra màu b. */
    static int mix(int a, int b, float t) {
        if (t <= 0f) return a;
        if (t >= 1f) return b;
        int out = 0;
        for (int shift = 24; shift >= 0; shift -= 8) {
            int ca = (a >>> shift) & 0xFF;
            int cb = (b >>> shift) & 0xFF;
            out |= (Math.round(ca + (cb - ca) * t) & 0xFF) << shift;
        }
        return out;
    }
}
