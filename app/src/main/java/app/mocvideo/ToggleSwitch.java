package app.mocvideo;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * Công tắc bật/tắt của màn hình Cài đặt, vẽ bằng code: thanh bo tròn màu nhấn và nút tròn trắng. Chỉ để hiển thị;
 * cả hàng cài đặt là vùng bấm nên công tắc không tự nhận chạm.
 */
final class ToggleSwitch extends View {

    private static final int KNOB = 0xFFFFFFFF;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float density;
    private boolean checked;

    ToggleSwitch(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        setClickable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    boolean isChecked() {
        return checked;
    }

    void setChecked(boolean on) {
        if (on == checked) return;
        checked = on;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(resolveSize(Math.round(56 * density), widthSpec),
                resolveSize(Math.round(32 * density), heightSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float trackW = Math.min(w, 52 * density);
        float trackH = Math.min(h, 30 * density);
        float left = (w - trackW) / 2f;
        float top = (h - trackH) / 2f;
        rect.set(left, top, left + trackW, top + trackH);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(checked ? Ui.ACCENT : 0x40FFFFFF);
        canvas.drawRoundRect(rect, trackH / 2f, trackH / 2f, paint);
        if (!checked) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, density));
            paint.setColor(0x66FFFFFF);
            rect.inset(density / 2f, density / 2f);
            canvas.drawRoundRect(rect, trackH / 2f, trackH / 2f, paint);
        }
        float knobR = trackH / 2f - 4 * density;
        float knobX = checked ? left + trackW - trackH / 2f : left + trackH / 2f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(KNOB);
        canvas.drawCircle(knobX, top + trackH / 2f, knobR, paint);
    }
}
