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
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Hộp hướng dẫn cử chỉ dạng kính: nền mờ trong suốt nên vẫn thấy video phía sau (làm mờ thật nếu máy hỗ trợ).
 * Gồm nhiều trang, nội dung ở {@link GestureGuide}. onDone chạy khi hộp đóng, bằng cách nào cũng vậy.
 */
final class GestureGuideDialog {
    private static final int WHITE = 0xFFFFFFFF, SOFT = 0xCCFFFFFF, FAINT = 0x99FFFFFF;

    private final Activity activity;
    private final Dialog dialog;
    private final LinearLayout pageBox;
    private final LinearLayout dots;
    private final TextView backButton, nextButton;
    private int index;

    private GestureGuideDialog(Activity activity, final Runnable onDone) {
        this.activity = activity;
        dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(false); // chạm nhầm ra ngoài không làm mất hướng dẫn, phải bấm Bỏ qua hoặc Đã hiểu

        LinearLayout card = Ui.column(activity);
        card.setPadding(dp(20), dp(16), dp(20), dp(14));

        LinearLayout head = Ui.row(activity);
        TextView title = Ui.label(activity, "Cử chỉ khi xem video", 17, WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView skip = Ui.label(activity, "Bỏ qua", 13, SOFT);
        skip.setPadding(dp(10), dp(8), dp(4), dp(8));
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
        foot.addView(backButton, Ui.size(activity, -2, 36, 0));
        nextButton = glassButton("Tiếp", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (GestureGuide.isLast(index)) dialog.dismiss();
                else show(GestureGuide.next(index));
            }
        });
        foot.addView(nextButton, Ui.size(activity, -2, 36, 8));
        LinearLayout.LayoutParams footParams = new LinearLayout.LayoutParams(-1, -2);
        footParams.topMargin = dp(12);
        card.addView(foot, footParams);

        dialog.setContentView(card);
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface d) {
                if (onDone != null) onDone.run();
            }
        });
        styleWindow();
        show(0);
    }

    /** Mở hộp hướng dẫn. onDone chạy khi hộp đóng (kể cả bấm Back hay Bỏ qua). */
    static void open(Activity activity, Runnable onDone) {
        if (activity == null || activity.isFinishing()) return;
        new GestureGuideDialog(activity, onDone).dialog.show();
    }

    /** Nền kính: bo góc, tô màu mờ, viền sáng mảnh; Android 12 trở lên và máy bật làm mờ thì làm mờ cả phần phía sau. */
    private void styleWindow() {
        Window window = dialog.getWindow();
        if (window == null) return;
        boolean blur = false;
        if (Build.VERSION.SDK_INT >= 31) {
            WindowManager wm = activity.getWindowManager();
            blur = wm != null && wm.isCrossWindowBlurEnabled();
        }
        GradientDrawable glass = new GradientDrawable();
        glass.setColor(blur ? 0x66141C2B : 0xA0141C2B); // đã làm mờ thì trong hơn; chưa thì đậm hơn một chút cho dễ đọc
        glass.setCornerRadius(dp(26));
        glass.setStroke(dp(1), 0x55FFFFFF);
        window.setBackgroundDrawable(glass);
        window.setDimAmount(0.18f);
        if (blur) window.setBackgroundBlurRadius(dp(28));
        DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
        int width = Math.min(dp(400), Math.round(metrics.widthPixels * 0.92f));
        // Chiều cao theo nội dung; cao hơn màn hình (màn hình ngang) thì phần giữa cuộn, hai nút vẫn thấy
        window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        window.setGravity(Gravity.CENTER);
    }

    private void show(int page) {
        index = page;
        GestureGuide.Page content = GestureGuide.page(page);
        pageBox.removeAllViews();

        TextView heading = Ui.label(activity, content.title, 15, WHITE);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        pageBox.addView(heading, new LinearLayout.LayoutParams(-1, -2));

        if (content.zones != null) pageBox.addView(zoneMap(content.zones), spaced(10));
        for (GestureGuide.Row row : content.rows) {
            LinearLayout line = Ui.column(activity);
            line.addView(Ui.label(activity, row.gesture, 14, WHITE));
            line.addView(Ui.label(activity, row.effect, 13, SOFT));
            pageBox.addView(line, spaced(10));
        }
        if (content.note != null) {
            TextView note = Ui.label(activity, content.note, 12, FAINT);
            pageBox.addView(note, spaced(12));
        }

        pageBox.setAlpha(0f);
        pageBox.animate().alpha(1f).setDuration(140).start();

        dots.removeAllViews();
        for (int i = 0; i < GestureGuide.count(); i++) {
            View dot = new View(activity);
            GradientDrawable shape = new GradientDrawable();
            shape.setShape(GradientDrawable.OVAL);
            shape.setColor(i == page ? WHITE : 0x55FFFFFF);
            dot.setBackground(shape);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(8), dp(8));
            lp.rightMargin = dp(6);
            dots.addView(dot, lp);
        }
        backButton.setVisibility(GestureGuide.isFirst(page) ? View.GONE : View.VISIBLE);
        nextButton.setText(GestureGuide.isLast(page) ? "Đã hiểu" : "Tiếp");
    }

    /** Bản đồ ba vùng của khung video, độ rộng 30%, 40%, 30% đúng như cách app nhận cử chỉ vuốt dọc. */
    private View zoneMap(GestureGuide.Zone[] zones) {
        LinearLayout map = new LinearLayout(activity);
        GradientDrawable frame = new GradientDrawable();
        frame.setColor(0x1FFFFFFF);
        frame.setCornerRadius(dp(14));
        frame.setStroke(dp(1), 0x66FFFFFF);
        map.setBackground(frame);
        for (int i = 0; i < zones.length; i++) {
            if (i > 0) {
                View line = new View(activity);
                line.setBackgroundColor(0x4DFFFFFF);
                map.addView(line, new LinearLayout.LayoutParams(dp(1), -1));
            }
            LinearLayout column = Ui.column(activity);
            column.setGravity(Gravity.CENTER);
            column.setPadding(dp(4), dp(12), dp(4), dp(12));
            TextView name = Ui.label(activity, zones[i].name, 13, WHITE);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            name.setGravity(Gravity.CENTER);
            column.addView(name);
            TextView up = Ui.label(activity, "↑ " + zones[i].up, 11, SOFT);
            up.setGravity(Gravity.CENTER);
            column.addView(up, spaced(8));
            TextView down = Ui.label(activity, "↓ " + zones[i].down, 11, SOFT);
            down.setGravity(Gravity.CENTER);
            column.addView(down, spaced(3));
            map.addView(column, new LinearLayout.LayoutParams(0, -2, GestureGuide.ZONE_WEIGHTS[i]));
        }
        return map;
    }

    private TextView glassButton(String text, boolean primary, View.OnClickListener listener) {
        TextView button = Ui.pill(activity, text, primary ? 0xCC4C8DFF : 0x33FFFFFF, listener);
        button.setTextColor(WHITE);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setPadding(dp(16), 0, dp(16), 0);
        return button;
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
