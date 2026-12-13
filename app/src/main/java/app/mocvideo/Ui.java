package app.mocvideo;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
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

    /**
     * Gắn nút ✕ vào bên phải ô nhập: chạm thì xóa hết chữ và giữ bàn phím để gõ tiếp. Nút chỉ hiện khi ô có chữ;
     * onlyWhenFocused = true thì còn phải đang được chọn (ô địa chỉ, nơi chữ là địa chỉ trang đang xem). Chữ trong ô
     * chừa chỗ cho nút nên không bị che. Trả về khung chứa: thêm khung này vào bố cục thay cho ô nhập.
     */
    static FrameLayout withClearButton(final Context context, final EditText field, final boolean onlyWhenFocused) {
        final int basePaddingRight = field.getPaddingRight();
        final int buttonWidth = dp(context, 36);
        FrameLayout box = new FrameLayout(context);
        box.addView(field, new FrameLayout.LayoutParams(-1, -1));

        final ImageView clear = icon(context, R.drawable.ic_close, 0, "Xóa chữ đã nhập", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                field.setText("");
                field.requestFocus();
                InputMethodManager imm = (InputMethodManager) context.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(field, 0);
            }
        });
        clear.setVisibility(View.GONE);
        box.addView(clear, new FrameLayout.LayoutParams(buttonWidth, -1, Gravity.END | Gravity.CENTER_VERTICAL));

        final Runnable update = new Runnable() {
            @Override
            public void run() {
                boolean show = field.getText().length() > 0 && (!onlyWhenFocused || field.hasFocus());
                if ((clear.getVisibility() == View.VISIBLE) == show) return;
                clear.setVisibility(show ? View.VISIBLE : View.GONE);
                field.setPadding(field.getPaddingLeft(), field.getPaddingTop(),
                        basePaddingRight + (show ? buttonWidth : 0), field.getPaddingBottom());
            }
        };
        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable e) {
                update.run();
            }
        });
        final View.OnFocusChangeListener previous = field.getOnFocusChangeListener();
        field.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (previous != null) previous.onFocusChange(v, hasFocus);
                update.run();
            }
        });
        update.run();
        return box;
    }

    /** Kích thước tính bằng dp; -1 = lấp đầy, -2 = vừa nội dung. */
    static LinearLayout.LayoutParams size(Context context, int width, int height, int leftMargin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                width < 0 ? width : dp(context, width), height < 0 ? height : dp(context, height));
        p.leftMargin = dp(context, leftMargin);
        return p;
    }
}
