package app.mocvideo;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Màu sắc và các thành phần giao diện dùng chung. */
final class Ui {
    static final int BG = 0xff0f1116, PANEL = 0xff1a1e27, PANEL_HI = 0xff2a303d, ACCENT = 0xff4c8dff,
            TEXT = 0xffe8eaf0, DIM = 0xff8f97a8, MARK = 0xffffc24c, ERROR = 0xffff8585;

    static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static Drawable round(Context context, int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(context, radius));
        return shape;
    }

    /** Nền bo góc, có hiệu ứng khi chạm. */
    static Drawable pressable(Context context, int color, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x40ffffff),
                round(context, color, radius), round(context, Color.WHITE, radius));
    }

    static LinearLayout column(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    static LinearLayout row(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    static TextView label(Context context, String text, int sp, int color) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(sp);
        view.setTextColor(color);
        return view;
    }

    /** Nút chữ nhỏ gọn. */
    static TextView pill(Context context, String text, int color, View.OnClickListener listener) {
        TextView view = label(context, text, 14, TEXT);
        view.setGravity(Gravity.CENTER);
        view.setSingleLine(true);
        view.setMinWidth(dp(context, 46));
        view.setPadding(dp(context, 12), 0, dp(context, 12), 0);
        view.setBackground(pressable(context, color, 20));
        view.setCompoundDrawablePadding(dp(context, 4));
        view.setOnClickListener(listener);
        return view;
    }

    /** Nút biểu tượng. */
    static ImageView icon(Context context, int drawable, int color, String description,
                          View.OnClickListener listener) {
        ImageView view = new ImageView(context);
        view.setImageResource(drawable);
        view.setScaleType(ImageView.ScaleType.CENTER);
        view.setBackground(pressable(context, color, 20));
        view.setContentDescription(description);
        view.setOnClickListener(listener);
        return view;
    }

    /** Kích thước tính bằng dp; -1 = lấp đầy, -2 = vừa nội dung. */
    static LinearLayout.LayoutParams size(Context context, int width, int height, int leftMargin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                width < 0 ? width : dp(context, width), height < 0 ? height : dp(context, height));
        p.leftMargin = dp(context, leftMargin);
        return p;
    }
}
