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
    /** Giao diện Kính: nền gradient xanh đêm (xem GlassBackground), thẻ và nút trong mờ có viền sáng mảnh. */
    static final int BG = 0xff0d1226, PANEL = 0x26ffffff, PANEL_HI = 0x3dffffff,
            TEXT = 0xffffffff, DIM = 0xb3ffffff, MARK = 0xffffc24c, ERROR = 0xffff8585;
    static final int GLASS_BORDER = 0x38ffffff;
    /** Màu nhấn (nút đang chọn, tab, thanh tiến độ): tím. */
    static final int ACCENT = 0xff8b6cff;

    static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    /** Thẻ, nút, ô nhập (màu trong mờ, góc từ 10dp) được viền sáng và bo thêm cho mềm. */
    private static boolean isGlass(int color, int radius) {
        return (color == PANEL || color == PANEL_HI) && radius >= 10;
    }

    private static int shapeRadius(int color, int radius) {
        return isGlass(color, radius) && radius <= 16 ? radius + 6 : radius;
    }

    static Drawable round(Context context, int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(context, shapeRadius(color, radius)));
        if (isGlass(color, radius)) shape.setStroke(Math.max(1, dp(context, 1)), GLASS_BORDER);
        return shape;
    }

    /** Nền bo góc, có hiệu ứng khi chạm. */
    static Drawable pressable(Context context, int color, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x40ffffff),
                round(context, color, radius), round(context, Color.WHITE, shapeRadius(color, radius)));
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
        return clearBox(context, field, onlyWhenFocused, 0);
    }

    /**
     * Như withClearButton nhưng có thêm nút micro cố định ở mép phải, nằm trong ô; nút ✕ nằm ngay bên trái micro.
     * Chữ trong ô luôn chừa chỗ cho micro (và cho ✕ khi nó hiện). Chạm micro gọi onMic.
     */
    static FrameLayout withClearAndMic(final Context context, final EditText field, final boolean onlyWhenFocused,
                                       View.OnClickListener onMic) {
        int micWidth = dp(context, 36);
        field.setPadding(field.getPaddingLeft(), field.getPaddingTop(),
                field.getPaddingRight() + micWidth, field.getPaddingBottom());
        FrameLayout box = clearBox(context, field, onlyWhenFocused, micWidth);
        ImageView mic = icon(context, R.drawable.ic_mic, 0, "Tìm bằng giọng nói", onMic);
        box.addView(mic, new FrameLayout.LayoutParams(micWidth, -1, Gravity.END | Gravity.CENTER_VERTICAL));
        return box;
    }

    /** Phần chung: trailingReserve là bề rộng chừa ở mép phải cho nút khác (micro), nút ✕ nằm sát bên trái phần chừa đó. */
    private static FrameLayout clearBox(final Context context, final EditText field, final boolean onlyWhenFocused,
                                        int trailingReserve) {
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
        FrameLayout.LayoutParams clearParams = new FrameLayout.LayoutParams(buttonWidth, -1, Gravity.END | Gravity.CENTER_VERTICAL);
        clearParams.rightMargin = trailingReserve;
        box.addView(clear, clearParams);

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
