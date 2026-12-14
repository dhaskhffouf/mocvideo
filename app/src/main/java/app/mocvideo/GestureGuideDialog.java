package app.mocvideo;

import android.app.Activity;
import android.app.Dialog;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Hộp hướng dẫn cử chỉ dạng kính cho màn hình ngang: nền mờ đậm, chữ to, mũi tên hai đầu minh họa hướng vuốt.
 * Gồm nhiều trang, nội dung ở {@link GestureGuide}. onDone chạy khi hộp đóng, bằng cách nào cũng vậy.
 */
final class GestureGuideDialog {
    private static final int WHITE = 0xFFFFFFFF, SOFT = 0xE6FFFFFF, FAINT = 0xB3FFFFFF;
    /** Kích thước hộp (dp). Chiều cao cố định để các trang không nhảy lên xuống khi chuyển. */
    private static final int MAX_WIDTH_DP = 720, MAX_HEIGHT_DP = 360;
    private static final int ARROW_DP = 44;

    private final Activity activity;
    private final Dialog dialog;
    private final LinearLayout pageBox;
    private final LinearLayout dots;
    private final TextView backButton, nextButton;
    private final int columns;
    private int index;

    private GestureGuideDialog(Activity activity, final Runnable onDone) {
        this.activity = activity;
        dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(false); // chạm nhầm ra ngoài không làm mất hướng dẫn, phải bấm Bỏ qua hoặc Đã hiểu

        DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
        int widthPx = Math.min(dp(MAX_WIDTH_DP), Math.round(metrics.widthPixels * 0.9f));
        columns = GestureGuide.columns(Math.round(widthPx / metrics.density));

        LinearLayout card = Ui.column(activity);
        card.setPadding(dp(24), dp(16), dp(24), dp(14));

        LinearLayout head = Ui.row(activity);
        TextView title = Ui.label(activity, "Cử chỉ khi xem video", 20, WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView skip = Ui.label(activity, "Bỏ qua", 15, SOFT);
        skip.setPadding(dp(12), dp(8), dp(4), dp(8));
        skip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        head.addView(skip);
        card.addView(head);

        pageBox = Ui.column(activity);
        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(pageBox);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(-1, 0, 1);
        scrollParams.topMargin = dp(6);
        card.addView(scroll, scrollParams);

        LinearLayout foot = Ui.row(activity);
        dots = Ui.row(activity);
        foot.addView(dots, new LinearLayout.LayoutParams(0, -2, 1));
        backButton = glassButton("Trước", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                show(GestureGuide.prev(index));
            }
        });
        foot.addView(backButton, Ui.size(activity, -2, 44, 0));
        nextButton = glassButton("Tiếp", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (GestureGuide.isLast(index)) dialog.dismiss();
                else show(GestureGuide.next(index));
            }
        });
        foot.addView(nextButton, Ui.size(activity, -2, 44, 10));
        LinearLayout.LayoutParams footParams = new LinearLayout.LayoutParams(-1, -2);
        footParams.topMargin = dp(10);
        card.addView(foot, footParams);

        dialog.setContentView(card);
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface d) {
                if (onDone != null) onDone.run();
            }
        });
        styleWindow(widthPx, metrics);
        show(0);
    }

    /** Mở hộp hướng dẫn. onDone chạy khi hộp đóng (kể cả bấm Back hay Bỏ qua). */
    static void open(Activity activity, Runnable onDone) {
        if (activity == null || activity.isFinishing()) return;
        new GestureGuideDialog(activity, onDone).dialog.show();
    }

    /** Nền kính: bo góc, tô màu mờ đậm, viền sáng mảnh; Android 12 trở lên và máy bật làm mờ thì làm nhòe mạnh cả phần phía sau. */
    private void styleWindow(int widthPx, DisplayMetrics metrics) {
        Window window = dialog.getWindow();
        if (window == null) return;
        boolean blur = false;
        if (Build.VERSION.SDK_INT >= 31) {
            WindowManager wm = activity.getWindowManager();
            blur = wm != null && wm.isCrossWindowBlurEnabled();
        }
        GradientDrawable glass = new GradientDrawable();
        glass.setColor(blur ? 0x99141C2B : 0xD0141C2B); // có nhòe thật thì để trong hơn; chưa có thì đậm hơn cho dễ đọc
        glass.setCornerRadius(dp(28));
        glass.setStroke(dp(1), 0x66FFFFFF);
        window.setBackgroundDrawable(glass);
        window.setDimAmount(0.22f);
        if (blur) window.setBackgroundBlurRadius(dp(60));
        int heightPx = Math.min(dp(MAX_HEIGHT_DP), Math.round(metrics.heightPixels * 0.92f));
        window.setLayout(widthPx, heightPx);
        window.setGravity(Gravity.CENTER);
    }

    private void show(int page) {
        index = page;
        GestureGuide.Page content = GestureGuide.page(page);
        pageBox.removeAllViews();

        TextView heading = Ui.label(activity, content.title, 18, WHITE);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        pageBox.addView(heading, new LinearLayout.LayoutParams(-1, -2));

        if (content.zones != null) pageBox.addView(zoneMap(content.zones), spaced(12));
        for (GestureGuide.Row[] group : GestureGuide.chunk(content.rows, columns)) {
            LinearLayout line = Ui.row(activity);
            line.setGravity(Gravity.TOP);
            for (int i = 0; i < columns; i++) {
                LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -2, 1);
                if (i > 0) cell.leftMargin = dp(20);
                line.addView(i < group.length ? rowCell(group[i]) : new View(activity), cell);
            }
            pageBox.addView(line, spaced(16));
        }
        if (content.note != null) {
            TextView note = Ui.label(activity, content.note, 14, FAINT);
            pageBox.addView(note, spaced(14));
        }

        pageBox.setAlpha(0f);
        pageBox.animate().alpha(1f).setDuration(140).start();

        dots.removeAllViews();
        for (int i = 0; i < GestureGuide.count(); i++) {
            View dot = new View(activity);
            GradientDrawable shape = new GradientDrawable();
            shape.setShape(GradientDrawable.OVAL);
            shape.setColor(i == page ? WHITE : 0x66FFFFFF);
            dot.setBackground(shape);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(10), dp(10));
            lp.rightMargin = dp(8);
            dots.addView(dot, lp);
        }
        backButton.setVisibility(GestureGuide.isFirst(page) ? View.GONE : View.VISIBLE);
        nextButton.setText(GestureGuide.isLast(page) ? "Đã hiểu" : "Tiếp");
    }

    /** Một dòng: hình minh họa to bên trái, cử chỉ và tác dụng bên phải. */
    private View rowCell(GestureGuide.Row row) {
        LinearLayout cell = Ui.row(activity);
        cell.setGravity(Gravity.CENTER_VERTICAL);
        cell.addView(arrow(row.icon), new LinearLayout.LayoutParams(dp(ARROW_DP), dp(ARROW_DP)));
        LinearLayout text = Ui.column(activity);
        TextView gesture = Ui.label(activity, row.gesture, 17, WHITE);
        gesture.setTypeface(Typeface.DEFAULT_BOLD);
        text.addView(gesture);
        TextView effect = Ui.label(activity, row.effect, 15, SOFT);
        text.addView(effect, spaced(2));
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(0, -2, 1);
        textParams.leftMargin = dp(12);
        cell.addView(text, textParams);
        return cell;
    }

    private ImageView arrow(int icon) {
        ImageView view = new ImageView(activity);
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        view.setImageResource(drawableFor(icon));
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return view;
    }

    private static int drawableFor(int icon) {
        switch (icon) {
            case GestureGuide.ICON_VERTICAL:
                return R.drawable.ic_arrow_vertical;
            case GestureGuide.ICON_HORIZONTAL:
                return R.drawable.ic_arrow_horizontal;
            case GestureGuide.ICON_PINCH_OUT:
                return R.drawable.ic_arrow_pinch_out;
            case GestureGuide.ICON_PINCH_IN:
                return R.drawable.ic_arrow_pinch_in;
            default:
                return R.drawable.ic_gesture_tap;
        }
    }

    /** Bản đồ ba vùng của khung video, độ rộng 30%, 40%, 30% đúng như cách app nhận cử chỉ vuốt dọc. */
    private View zoneMap(GestureGuide.Zone[] zones) {
        LinearLayout map = new LinearLayout(activity);
        GradientDrawable frame = new GradientDrawable();
        frame.setColor(0x26FFFFFF);
        frame.setCornerRadius(dp(18));
        frame.setStroke(dp(1), 0x77FFFFFF);
        map.setBackground(frame);
        for (int i = 0; i < zones.length; i++) {
            if (i > 0) {
                View line = new View(activity);
                line.setBackgroundColor(0x55FFFFFF);
                map.addView(line, new LinearLayout.LayoutParams(dp(1), -1));
            }
            LinearLayout column = Ui.column(activity);
            column.setGravity(Gravity.CENTER);
            column.setPadding(dp(6), dp(10), dp(6), dp(10));
            TextView name = Ui.label(activity, zones[i].name, 16, WHITE);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            name.setGravity(Gravity.CENTER);
            column.addView(name);
            TextView up = Ui.label(activity, "Lên: " + zones[i].up, 14, SOFT);
            up.setGravity(Gravity.CENTER);
            column.addView(up, spaced(6));
            column.addView(arrow(GestureGuide.ICON_VERTICAL), centered(dp(ARROW_DP), dp(ARROW_DP), 4));
            TextView down = Ui.label(activity, "Xuống: " + zones[i].down, 14, SOFT);
            down.setGravity(Gravity.CENTER);
            column.addView(down, spaced(4));
            map.addView(column, new LinearLayout.LayoutParams(0, -2, GestureGuide.ZONE_WEIGHTS[i]));
        }
        return map;
    }

    private TextView glassButton(String text, boolean primary, View.OnClickListener listener) {
        int fill = primary ? ((Ui.ACCENT & 0x00FFFFFF) | 0xE6000000) : 0x40FFFFFF;
        TextView button = Ui.pill(activity, text, fill, listener);
        button.setTextColor(WHITE);
        button.setTextSize(16);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setPadding(dp(20), 0, dp(20), 0);
        return button;
    }

    private LinearLayout.LayoutParams centered(int width, int height, int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(width, height);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.topMargin = dp(topDp);
        return lp;
    }

    private LinearLayout.LayoutParams spaced(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(topDp);
        return lp;
    }

    private int dp(int value) {
        return Ui.dp(activity, value);
    }
}
