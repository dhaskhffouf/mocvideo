package app.mocvideo;

import static app.mocvideo.Ui.*;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.ParcelFileDescriptor;
import android.text.InputType;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.SurfaceHolder;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Hai màn hình: Trang chủ (chọn video) và màn xem. */
public class MainActivity extends Activity {
    private final Handler handler = new Handler();
    private final Map<String, FbExtractor.Video> resolved = new HashMap<String, FbExtractor.Video>();
    private final Map<String, TextView> jobLabels = new HashMap<String, TextView>();
    private Store store;

    // Trang chủ
    private LinearLayout homeScreen, libraryBox;
    private EditText linkInput;
    private TextView openButton, libraryHeader;

    // Màn xem
    private LinearLayout playerScreen, topBar, controls, marksBox;
    private ScrollView detailScroll;
    private FrameLayout stage;
    private VideoView video;
    private SeekBar seekBar;
    private ProgressBar progressBar;
    private ImageView playButton;
    private TextView titleLabel, sourceLabel, statusLabel, marksHeader, downloadButton, timeNow, timeTotal;

    private String currentId;      // null = đang ở Trang chủ
    private MediaPlayer player;
    private boolean ready, pendingSeek, autoPlay, playingLocal, fullscreen, dragging;
    private boolean jobWasRunning, homeWasBusy, showingPause;
    private int resumeAt, videoWidth, videoHeight;
    private long lastSave;
    private int openSequence, sourceSequence;

    // ---------------------------------------------------------------- vòng đời

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        installCrashLog();
        store = Store.get(this);
        buildUi();
        if (!Downloader.anyRunning()) Downloader.delete(new File(getFilesDir(), "tmp"));
        showLastCrash();
        if (state == null) handleShare(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleShare(intent);
    }

    private void handleShare(Intent intent) {
        if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction())) return;
        if ((intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return;
        String text = intent.getStringExtra(Intent.EXTRA_TEXT);
        if (text != null) openLink(text);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (currentId == null) refreshLibrary();
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        savePosition();
        if (ready) video.pause();
        handler.removeCallbacks(tick);
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        if (fullscreen) setFullscreen(false);
        else if (currentId != null) showHome();
        else super.onBackPressed();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && fullscreen) applySystemBars();   // sau khi đóng hộp thoại
    }

    // ---------------------------------------------------------------- dựng giao diện

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        root.setFocusableInTouchMode(true);   // để bàn phím không tự bật khi mở app
        homeScreen = buildHome();
        playerScreen = buildPlayer();
        playerScreen.setVisibility(View.GONE);
        root.addView(homeScreen, new FrameLayout.LayoutParams(-1, -1));
        root.addView(playerScreen, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
    }

    private LinearLayout buildHome() {
        LinearLayout screen = column(this);
        screen.setPadding(dp(14), dp(14), dp(14), 0);

        TextView name = label(this, "Mốc Video", 22, TEXT);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        screen.addView(name);

        LinearLayout inputRow = row(this);
        linkInput = new EditText(this);
        linkInput.setHint("Dán link Facebook");
        linkInput.setSingleLine(true);
        linkInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        linkInput.setTextSize(14);
        linkInput.setTextColor(TEXT);
        linkInput.setHintTextColor(DIM);
        linkInput.setBackground(round(this, PANEL, 20));
        linkInput.setPadding(dp(16), 0, dp(16), 0);
        linkInput.setImeOptions(EditorInfo.IME_ACTION_GO);
        linkInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int action, KeyEvent event) {
                openLink(linkInput.getText().toString());
                return true;
            }
        });
        inputRow.addView(linkInput, new LinearLayout.LayoutParams(0, dp(40), 1));
        inputRow.addView(pill(this, "Dán", PANEL, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pasteAndOpen();
            }
        }), size(this, -2, 40, 8));
        openButton = pill(this, "Mở", ACCENT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openLink(linkInput.getText().toString());
            }
        });
        inputRow.addView(openButton, size(this, -2, 40, 8));
        LinearLayout.LayoutParams below = new LinearLayout.LayoutParams(-1, -2);
        below.topMargin = dp(12);
        screen.addView(inputRow, below);

        libraryHeader = label(this, "Video đã xem", 13, DIM);
        libraryHeader.setPadding(dp(2), dp(18), 0, 0);
        screen.addView(libraryHeader);

        ScrollView scroll = new ScrollView(this);
        libraryBox = column(this);
        libraryBox.setPadding(0, 0, 0, dp(16));
        scroll.addView(libraryBox);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        return screen;
    }

    private LinearLayout buildPlayer() {
        LinearLayout screen = column(this);

        topBar = row(this);
        topBar.setPadding(dp(10), dp(8), dp(10), dp(8));
        TextView back = pill(this, "Trang chủ", PANEL, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showHome();
            }
        });
        back.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_back, 0, 0, 0);
        back.setPadding(dp(8), 0, dp(14), 0);
        topBar.addView(back, size(this, -2, 36, 0));
        titleLabel = label(this, "", 13, DIM);
        titleLabel.setMaxLines(2);
        titleLabel.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, -2, 1);
        titleParams.leftMargin = dp(10);
        topBar.addView(titleLabel, titleParams);
        screen.addView(topBar);

        stage = new FrameLayout(this);
        stage.setBackgroundColor(Color.BLACK);
        video = new VideoView(this);
        stage.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        stage.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!fullscreen) togglePlay();
                else controls.setVisibility(controls.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            }
        });
        screen.addView(stage, new LinearLayout.LayoutParams(-1, dp(220)));
        setUpPlayer();

        controls = buildControls();
        screen.addView(controls);

        detailScroll = new ScrollView(this);
        LinearLayout details = column(this);
        details.setPadding(dp(12), dp(6), dp(12), dp(16));

        downloadButton = pill(this, "Tải về chất lượng cao", PANEL, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                download();
            }
        });
        downloadButton.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_download, 0, 0, 0);
        details.addView(downloadButton, size(this, -2, 38, 0));
        sourceLabel = label(this, "", 12, DIM);
        sourceLabel.setPadding(dp(2), dp(6), 0, 0);
        details.addView(sourceLabel);
        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setVisibility(View.GONE);
        details.addView(progressBar, new LinearLayout.LayoutParams(-1, -2));
        statusLabel = label(this, "", 12, DIM);
        statusLabel.setPadding(dp(2), dp(2), 0, 0);
        details.addView(statusLabel);
        marksHeader = label(this, "", 13, DIM);
        marksHeader.setPadding(dp(2), dp(14), 0, dp(2));
        details.addView(marksHeader);
        marksBox = column(this);
        details.addView(marksBox);

        detailScroll.addView(details);
        screen.addView(detailScroll, new LinearLayout.LayoutParams(-1, 0, 1));
        return screen;
    }

    private LinearLayout buildControls() {
        LinearLayout box = column(this);
        box.setPadding(dp(10), dp(4), dp(10), dp(6));

        LinearLayout seekRow = row(this);
        timeNow = label(this, "0:00", 12, TEXT);
        seekBar = new SeekBar(this);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (fromUser) timeNow.setText(time(value));
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
                dragging = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                dragging = false;
                seek(bar.getProgress());
            }
        });
        timeTotal = label(this, "0:00", 12, DIM);
        seekRow.addView(timeNow);
        seekRow.addView(seekBar, new LinearLayout.LayoutParams(0, -2, 1));
        seekRow.addView(timeTotal);
        box.addView(seekRow, new LinearLayout.LayoutParams(-1, dp(32)));

        LinearLayout buttons = row(this);
        buttons.addView(jumpButton("-10s", -10000), size(this, -2, 40, 0));
        playButton = icon(this, R.drawable.ic_play, ACCENT, "Phát hoặc tạm dừng", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePlay();
            }
        });
        buttons.addView(playButton, size(this, 52, 40, 6));
        buttons.addView(jumpButton("+10s", 10000), size(this, -2, 40, 6));
        buttons.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        TextView mark = pill(this, "Đánh dấu", PANEL, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askMark();
            }
        });
        mark.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_bookmark, 0, 0, 0);
        buttons.addView(mark, size(this, -2, 40, 6));
        buttons.addView(icon(this, R.drawable.ic_expand, PANEL, "Toàn màn hình", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setFullscreen(!fullscreen);
            }
        }), size(this, 40, 40, 6));
        box.addView(buttons);
        return box;
    }

    /** Khung video cao vừa đúng tỉ lệ để không thừa viền đen. */
    private void sizeStage() {
        LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) stage.getLayoutParams();
        if (fullscreen) {
            p.height = 0;
            p.weight = 1;
        } else {
            DisplayMetrics screen = getResources().getDisplayMetrics();
            int width = Math.min(screen.widthPixels, screen.heightPixels);
            int tall = Math.max(screen.widthPixels, screen.heightPixels);
            float ratio = videoWidth > 0 && videoHeight > 0 ? (float) videoHeight / videoWidth : 9f / 16;
            p.height = Math.max(dp(180), Math.round(Math.min(width * ratio, tall * 0.52f)));
            p.weight = 0;
        }
        stage.setLayoutParams(p);
    }

    private void setFullscreen(boolean on) {
        fullscreen = on;
        topBar.setVisibility(on ? View.GONE : View.VISIBLE);
        detailScroll.setVisibility(on ? View.GONE : View.VISIBLE);
        controls.setVisibility(View.VISIBLE);
        setRequestedOrientation(on && videoWidth > videoHeight ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        applySystemBars();
        sizeStage();
    }

    private void applySystemBars() {
        getWindow().getDecorView().setSystemUiVisibility(fullscreen
                ? View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION : 0);
    }

    private void showHome() {
        savePosition();
        if (fullscreen) setFullscreen(false);
        sourceSequence++;
        stopPlayer();
        currentId = null;
        playerScreen.setVisibility(View.GONE);
        homeScreen.setVisibility(View.VISIBLE);
        refreshLibrary();
    }

    // ---------------------------------------------------------------- mở video

    private void pasteAndOpen() {
        ClipboardManager clip = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        ClipData data = clip.getPrimaryClip();
        if (data == null || data.getItemCount() == 0) {
            toast("Chưa sao chép link nào");
            return;
        }
        CharSequence text = data.getItemAt(0).coerceToText(this);
        linkInput.setText(text);
        openLink(String.valueOf(text));
    }

    private void openLink(String text) {
        final String link = FbExtractor.findLink(text);
        if (link == null) {
            toast("Hãy dán link Facebook (facebook.com hoặc fb.watch)");
            return;
        }
        hideKeyboard();
        openButton.setEnabled(false);
        openButton.setText("…");
        if (currentId != null) toast("Đang mở video mới…");
        final int sequence = ++openSequence;
        new Thread() {
            @Override
            public void run() {
                FbExtractor.Video result = null;
                String error = null;
                try {
                    result = FbExtractor.extract(link);
                } catch (Throwable e) {
                    error = message(e);
                }
                final FbExtractor.Video found = result;
                final String problem = error;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || sequence != openSequence) return;
                        resetOpenButton();
                        if (found == null) {
                            showError("Không mở được video", problem + "\n\n" + link);
                            return;
                        }
                        savePosition();
                        resolved.put(found.id, found);
                        store.upsert(found.id, link, found.title, found.durationMs);
                        fetchThumbnail(found.id, found.thumbnail);
                        linkInput.setText("");
                        openVideo(found.id);
                    }
                });
            }
        }.start();
    }

    private void resetOpenButton() {
        openButton.setEnabled(true);
        openButton.setText("Mở");
    }

    private void openVideo(String id) {
        savePosition();
        Store.Item item = store.item(id);
        if (item == null) return;
        if (fullscreen) setFullscreen(false);
        openSequence++;
        sourceSequence++;
        resetOpenButton();
        hideKeyboard();
        stopPlayer();
        store.savePosition(id, item.position, 0);   // đưa video này lên đầu danh sách
        currentId = id;
        resumeAt = item.position;
        autoPlay = true;
        jobWasRunning = false;
        videoWidth = 0;
        videoHeight = 0;
        titleLabel.setText(FbExtractor.cleanTitle(item.title));
        homeScreen.setVisibility(View.GONE);
        playerScreen.setVisibility(View.VISIBLE);
        sizeStage();
        seekBar.setMax(Math.max(1, item.duration));
        seekBar.setProgress(item.position);
        timeNow.setText(time(item.position));
        timeTotal.setText(time(item.duration));
        refreshMarks();
        detailScroll.scrollTo(0, 0);
        loadSource(item);
        showJob();
    }

    private void loadSource(final Store.Item item) {
        sourceLabel.setTextColor(DIM);
        playingLocal = fileExists(item.file);
        if (playingLocal) {
            sourceLabel.setText("Đang xem file đã tải (nét nhất)");
            video.setVisibility(View.VISIBLE);
            if (item.file.startsWith("content:")) video.setVideoURI(Uri.parse(item.file));
            else video.setVideoPath(item.file);
            return;
        }
        FbExtractor.Video known = resolved.get(item.id);
        if (known != null) {
            playStream(known);
            return;
        }
        sourceLabel.setText("Đang lấy video…");
        final int sequence = sourceSequence;
        new Thread() {
            @Override
            public void run() {
                FbExtractor.Video result = null;
                String error = null;
                try {
                    result = FbExtractor.extract(item.url);
                } catch (Throwable e) {
                    error = message(e);
                }
                final FbExtractor.Video found = result;
                final String problem = error;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || sequence != sourceSequence) return;
                        if (found == null) {
                            sourceLabel.setTextColor(ERROR);
                            sourceLabel.setText(problem);
                        } else {
                            resolved.put(item.id, found);
                            fetchThumbnail(item.id, found.thumbnail);
                            playStream(found);
                        }
                    }
                });
            }
        }.start();
    }

    private void playStream(FbExtractor.Video found) {
        String url = found.hdUrl != null ? found.hdUrl : found.sdUrl;
        if (url == null) {
            sourceLabel.setText("Video này không xem trực tiếp được. Bấm tải về rồi xem.");
            return;
        }
        sourceLabel.setText("Đang xem trực tiếp · tải về để xem nét nhất");
        video.setVisibility(View.VISIBLE);
        video.setVideoURI(Uri.parse(url));
    }

    // ---------------------------------------------------------------- trình phát

    private void setUpPlayer() {
        video.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
            @Override
            public void onPrepared(MediaPlayer mp) {
                player = mp;
                ready = true;
                pendingSeek = false;
                videoWidth = mp.getVideoWidth();
                videoHeight = mp.getVideoHeight();
                sizeStage();
                mp.setOnSeekCompleteListener(new MediaPlayer.OnSeekCompleteListener() {
                    @Override
                    public void onSeekComplete(MediaPlayer m) {
                        pendingSeek = false;
                    }
                });
                int duration = video.getDuration();
                if (duration > 0) {
                    seekBar.setMax(duration);
                    timeTotal.setText(time(duration));
                }
                // xem gần hết rồi thì phát lại từ đầu
                if (resumeAt > 0 && (duration <= 0 || resumeAt < duration - 3000)) seek(resumeAt);
                if (autoPlay) video.start();
                autoPlay = false;
            }
        });
        video.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            @Override
            public boolean onError(MediaPlayer mp, int what, int extra) {
                ready = false;
                player = null;
                if (currentId != null) resolved.remove(currentId);   // link tạm có thể đã hết hạn
                sourceLabel.setTextColor(ERROR);
                sourceLabel.setText("Không phát được (mã " + what + "/" + extra + "). "
                        + (playingLocal ? "Hãy mở file trong Thư viện của máy."
                        : "Về Trang chủ rồi chọn lại, hoặc tải về rồi xem."));
                return true;
            }
        });
        video.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override
            public void surfaceCreated(SurfaceHolder holder) {
            }

            @Override
            public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
            }

            @Override
            public void surfaceDestroyed(SurfaceHolder holder) {
                ready = false;   // khi quay lại, trình phát chuẩn bị lại rồi tua đến resumeAt
                player = null;
            }
        });
    }

    private void stopPlayer() {
        ready = false;
        player = null;
        pendingSeek = false;
        video.stopPlayback();
        video.setVisibility(View.INVISIBLE);   // xóa khung hình cũ
    }

    private void togglePlay() {
        if (!ready) return;
        if (video.isPlaying()) {
            video.pause();
            savePosition();
        } else {
            video.start();
        }
    }

    private int position() {
        return pendingSeek ? resumeAt : video.getCurrentPosition();
    }

    private void seek(int ms) {
        if (!ready || player == null) return;
        int duration = video.getDuration();
        ms = Math.max(0, duration > 0 ? Math.min(ms, duration) : ms);
        resumeAt = ms;
        pendingSeek = true;
        try {
            // SEEK_CLOSEST (Android 8+): tua đúng giây thay vì nhảy về khung chính gần nhất
            MediaPlayer.class.getMethod("seekTo", long.class, int.class).invoke(player, (long) ms, 3);
        } catch (Exception e) {
            video.seekTo(ms);
        }
        seekBar.setProgress(ms);
        timeNow.setText(time(ms));
        store.savePosition(currentId, ms, duration);
    }

    private TextView jumpButton(String text, final int delta) {
        TextView button = pill(this, text, PANEL, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (ready) seek(position() + delta);
            }
        });
        button.setPadding(dp(8), 0, dp(8), 0);
        return button;
    }

    private void savePosition() {
        if (currentId == null || !ready) return;
        resumeAt = position();
        store.savePosition(currentId, resumeAt, video.getDuration());
        lastSave = System.currentTimeMillis();
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            boolean playing = false;
            if (currentId == null) {
                updateHomeJobs();
                boolean busy = Downloader.anyRunning();
                if (homeWasBusy && !busy) refreshLibrary();
                homeWasBusy = busy;
            } else {
                playing = ready && video.isPlaying();
                if (ready && !dragging) {
                    int at = position();
                    seekBar.setProgress(at);
                    timeNow.setText(time(at));
                    if (playing && System.currentTimeMillis() - lastSave > 3000) savePosition();
                }
                if (playing != showingPause) {
                    showingPause = playing;
                    playButton.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
                }
                showJob();
            }
            if (playing || Downloader.anyRunning()) {
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            } else {
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            }
            handler.postDelayed(this, 500);
        }
    };

    // ---------------------------------------------------------------- mốc thời gian

    /** Ghi lại thời điểm ngay khi bấm, rồi mới hỏi ghi chú. */
    private void askMark() {
        if (currentId == null || !ready) {
            toast("Đợi video phát rồi đánh dấu");
            return;
        }
        final String id = currentId;
        final int at = position();
        final boolean wasPlaying = video.isPlaying();
        if (wasPlaying) video.pause();

        final EditText note = new EditText(this);
        note.setHint("Ghi chú (không bắt buộc)");
        note.setSingleLine(true);
        note.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        note.setImeOptions(EditorInfo.IME_ACTION_DONE);
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(dp(20), dp(4), dp(20), 0);
        wrap.addView(note);

        final Runnable save = new Runnable() {
            @Override
            public void run() {
                store.addMark(id, at, note.getText().toString().trim());
                if (id.equals(currentId)) refreshMarks();
                toast("Đã lưu mốc " + time(at));
            }
        };
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Đánh dấu " + time(at))
                .setView(wrap)
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Lưu", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        save.run();
                    }
                })
                .create();
        note.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int action, KeyEvent event) {
                if (dialog.isShowing()) {
                    save.run();
                    dialog.dismiss();
                }
                return true;
            }
        });
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface d) {
                if (wasPlaying && ready && id.equals(currentId)) video.start();
            }
        });
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        note.requestFocus();
        dialog.show();
    }

    private void refreshMarks() {
        marksBox.removeAllViews();
        if (currentId == null) return;
        List<Store.Mark> marks = store.marks(currentId);
        marksHeader.setText(marks.isEmpty() ? "Chưa có mốc. Bấm \"Đánh dấu\" khi đang xem."
                : "Mốc đã lưu (" + marks.size() + ")");
        for (final Store.Mark mark : marks) {
            LinearLayout line = row(this);
            line.setBackground(pressable(this, PANEL, 10));
            line.setPadding(dp(12), dp(2), dp(4), dp(2));
            line.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!ready) return;
                    seek(mark.at);
                    video.start();
                }
            });
            TextView at = label(this, time(mark.at), 13, MARK);
            at.setTypeface(Typeface.DEFAULT_BOLD);
            at.setMinWidth(dp(56));
            line.addView(at);
            TextView note = label(this, mark.note.length() > 0 ? mark.note : "(không ghi chú)", 14,
                    mark.note.length() > 0 ? TEXT : DIM);
            note.setPadding(dp(6), dp(6), 0, dp(6));
            line.addView(note, new LinearLayout.LayoutParams(0, -2, 1));
            line.addView(icon(this, R.drawable.ic_close, 0, "Xóa mốc", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    confirm("Xóa mốc " + time(mark.at) + "?", new Runnable() {
                        @Override
                        public void run() {
                            store.deleteMark(mark.id);
                            refreshMarks();
                        }
                    });
                }
            }), size(this, 36, 36, 0));
            marksBox.addView(line, spaced(6));
        }
    }

    // ---------------------------------------------------------------- danh sách ở Trang chủ

    private void refreshLibrary() {
        libraryBox.removeAllViews();
        jobLabels.clear();
        List<Store.Item> items = store.list();
        libraryHeader.setText(items.isEmpty() ? "Video đã xem" : "Video đã xem (" + items.size() + ")");
        if (items.isEmpty()) {
            TextView hint = label(this, "Chưa có video. Dán link ở trên, hoặc trong app Facebook bấm "
                    + "Chia sẻ rồi chọn Mốc Video.", 14, DIM);
            hint.setPadding(dp(2), dp(10), 0, 0);
            libraryBox.addView(hint);
        }
        for (Store.Item item : items) libraryBox.addView(libraryCard(item), spaced(8));
        updateHomeJobs();
    }

    private View libraryCard(final Store.Item item) {
        LinearLayout card = row(this);
        card.setBackground(pressable(this, PANEL, 12));
        card.setPadding(dp(8), dp(8), dp(2), dp(8));
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openVideo(item.id);
            }
        });

        ImageView picture = new ImageView(this);
        picture.setBackground(round(this, PANEL_HI, 8));
        picture.setClipToOutline(true);
        Bitmap bitmap = thumbnail(item.id);
        if (bitmap != null) {
            picture.setScaleType(ImageView.ScaleType.CENTER_CROP);
            picture.setImageBitmap(bitmap);
        } else {
            picture.setScaleType(ImageView.ScaleType.CENTER);
            picture.setImageResource(R.drawable.ic_play);
        }
        card.addView(picture, size(this, 104, 64, 0));

        LinearLayout info = column(this);
        TextView title = label(this, FbExtractor.cleanTitle(item.title), 14, TEXT);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(title);
        info.addView(label(this, time(item.position) + " / " + time(item.duration)
                + (fileExists(item.file) ? " · đã tải" : ""), 12, DIM));
        TextView job = label(this, "", 12, ACCENT);
        job.setVisibility(View.GONE);
        info.addView(job);
        jobLabels.put(item.id, job);

        float watched = item.duration > 0 ? Math.min(1f, (float) item.position / item.duration) : 0f;
        LinearLayout bar = row(this);
        bar.setBackground(round(this, PANEL_HI, 2));
        View done = new View(this);
        done.setBackground(round(this, ACCENT, 2));
        bar.addView(done, new LinearLayout.LayoutParams(0, -1, watched));
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, -1, 1f - watched));
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(-1, dp(3));
        barParams.topMargin = dp(5);
        info.addView(bar, barParams);

        LinearLayout.LayoutParams infoParams = new LinearLayout.LayoutParams(0, -2, 1);
        infoParams.leftMargin = dp(10);
        card.addView(info, infoParams);

        card.addView(icon(this, R.drawable.ic_close, 0, "Xóa video", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirm("Xóa video này và các mốc khỏi danh sách? File đã tải vẫn được giữ.", new Runnable() {
                    @Override
                    public void run() {
                        store.delete(item.id);
                        resolved.remove(item.id);
                        thumbFile(item.id).delete();
                        refreshLibrary();
                    }
                });
            }
        }), size(this, 36, 36, 0));
        return card;
    }

    private void updateHomeJobs() {
        for (Map.Entry<String, TextView> entry : jobLabels.entrySet()) {
            Downloader.Job job = Downloader.jobs.get(entry.getKey());
            boolean show = job != null && (job.running || job.failed);
            TextView view = entry.getValue();
            view.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show) {
                view.setTextColor(job.failed ? ERROR : ACCENT);
                view.setText(job.step + (job.running && job.percent >= 0 ? " " + job.percent + "%" : ""));
            }
        }
    }

    private File thumbFile(String id) {
        return new File(getFilesDir(), "thumbs/" + id + ".jpg");
    }

    private Bitmap thumbnail(String id) {
        File file = thumbFile(id);
        if (!file.isFile()) return null;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), options);
        options.inSampleSize = 1;
        while (options.outWidth / (options.inSampleSize * 2) >= dp(104)) options.inSampleSize *= 2;
        options.inJustDecodeBounds = false;
        return BitmapFactory.decodeFile(file.getPath(), options);
    }

    private void fetchThumbnail(String id, final String url) {
        final File target = thumbFile(id);
        if (url == null || target.isFile()) return;
        new Thread() {
            @Override
            public void run() {
                File part = new File(target.getPath() + ".part");
                try {
                    target.getParentFile().mkdirs();
                    Http.download(url, part, null);
                    if (!part.renameTo(target)) return;
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (!isFinishing() && currentId == null) refreshLibrary();
                        }
                    });
                } catch (Exception ignored) {
                    part.delete();   // không có ảnh thì hiện biểu tượng
                }
            }
        }.start();
    }

    // ---------------------------------------------------------------- tải về

    private void download() {
        if (currentId == null) return;
        if (Build.VERSION.SDK_INT < 29 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
            return;
        }
        Store.Item item = store.item(currentId);
        if (item == null) return;
        Downloader.start(getApplicationContext(), item.id, item.url);
        showJob();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        if (code == 1 && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) download();
    }

    private void showJob() {
        if (currentId == null) return;
        Downloader.Job job = Downloader.jobs.get(currentId);
        boolean running = job != null && job.running;
        downloadButton.setEnabled(!running && !playingLocal);
        downloadButton.setAlpha(running || playingLocal ? 0.55f : 1f);
        downloadButton.setText(playingLocal ? "Đã tải về" : running ? "Đang tải…" : "Tải về chất lượng cao");
        progressBar.setVisibility(running ? View.VISIBLE : View.GONE);
        if (running) {
            progressBar.setIndeterminate(job.percent < 0);
            if (job.percent >= 0) progressBar.setProgress(job.percent);
        }
        statusLabel.setVisibility(job == null ? View.GONE : View.VISIBLE);
        if (job != null) {
            statusLabel.setTextColor(job.failed ? ERROR : DIM);
            statusLabel.setText(job.step + (running && job.percent >= 0 ? " " + job.percent + "%" : "")
                    + (running ? "\nGiữ app đang mở cho đến khi tải xong." : ""));
        }
        // Tải xong: chuyển sang file nét mà không mất chỗ đang xem
        if (jobWasRunning && !running && job != null && !job.failed) {
            jobWasRunning = false;
            Store.Item item = store.item(currentId);
            if (item != null && fileExists(item.file)) {
                boolean wasPlaying = ready && video.isPlaying();
                savePosition();
                stopPlayer();
                autoPlay = wasPlaying;
                loadSource(item);
            }
        }
        jobWasRunning = running;
    }

    private boolean fileExists(String file) {
        if (file == null) return false;
        if (!file.startsWith("content:")) return new File(file).isFile();
        try {
            ParcelFileDescriptor fd = getContentResolver().openFileDescriptor(Uri.parse(file), "r");
            if (fd == null) return false;
            fd.close();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ---------------------------------------------------------------- báo lỗi

    private void installCrashLog() {
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        if (previous instanceof CrashLog) return;
        Thread.setDefaultUncaughtExceptionHandler(new CrashLog(new File(getFilesDir(), "crash.txt"), previous));
    }

    private static final class CrashLog implements Thread.UncaughtExceptionHandler {
        private final File file;
        private final Thread.UncaughtExceptionHandler next;

        CrashLog(File file, Thread.UncaughtExceptionHandler next) {
            this.file = file;
            this.next = next;
        }

        @Override
        public void uncaughtException(Thread thread, Throwable error) {
            try {
                PrintWriter out = new PrintWriter(new FileOutputStream(file));
                out.println("Android " + Build.VERSION.RELEASE + ", " + Build.MODEL);
                error.printStackTrace(out);
                out.close();
            } catch (IOException ignored) {
                // không ghi được thì thôi
            }
            if (next != null) next.uncaughtException(thread, error);
        }
    }

    private void showLastCrash() {
        File file = new File(getFilesDir(), "crash.txt");
        if (!file.isFile()) return;
        try {
            byte[] data = new byte[(int) Math.min(file.length(), 6000)];
            FileInputStream in = new FileInputStream(file);
            int n = in.read(data);
            in.close();
            showError("Lần trước app bị lỗi", new String(data, 0, Math.max(0, n), "UTF-8"));
        } catch (IOException ignored) {
            // bỏ qua
        }
        file.delete();
    }

    private void showError(String title, final String text) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(text)
                .setPositiveButton("Đóng", null)
                .setNeutralButton("Sao chép", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        ClipboardManager clip = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                        clip.setPrimaryClip(ClipData.newPlainText("lỗi", text));
                    }
                }).show();
    }

    private static String message(Throwable e) {
        if (e instanceof java.net.UnknownHostException) return "Không có mạng.";
        return e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
    }

    // ---------------------------------------------------------------- tiện ích

    private int dp(int value) {
        return Ui.dp(this, value);
    }

    private LinearLayout.LayoutParams spaced(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(top);
        return p;
    }

    private void confirm(String question, final Runnable action) {
        new AlertDialog.Builder(this).setMessage(question)
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Xóa", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        action.run();
                    }
                }).show();
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    private void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus == null) return;
        ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(focus.getWindowToken(), 0);
        focus.clearFocus();
    }

    private static String time(int ms) {
        int s = ms / 1000;
        int h = s / 3600, m = s % 3600 / 60;
        String sec = (s % 60 < 10 ? "0" : "") + s % 60;
        return h > 0 ? h + ":" + (m < 10 ? "0" : "") + m + ":" + sec : m + ":" + sec;
    }
}
