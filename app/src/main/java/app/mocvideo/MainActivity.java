package app.mocvideo;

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
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.ParcelFileDescriptor;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.SurfaceHolder;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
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

public class MainActivity extends Activity {
    private static final int BG = 0xff101217, PANEL = 0xff191c24, ACCENT = 0xff4c8dff,
            TEXT = 0xffe8eaf0, DIM = 0xff9aa1b1, MARK = 0xffffc24c, ERROR = 0xffff8585;

    private final Handler handler = new Handler();
    private final Map<String, FbExtractor.Video> resolved = new HashMap<String, FbExtractor.Video>();
    private Store store;

    private LinearLayout inputRow, controls, markRow, details, marksBox, libraryBox;
    private EditText linkInput, noteInput;
    private Button openButton, playButton, markButton, quickMarkButton, downloadButton;
    private FrameLayout stage;
    private VideoView video;
    private SeekBar seekBar;
    private TextView timeLabel, titleLabel, sourceLabel, statusLabel;
    private ProgressBar progressBar;
    private ScrollView scroll;

    private String currentId;
    private MediaPlayer player;
    private boolean ready, pendingSeek, autoPlay, playingLocal, fullscreen, dragging, jobWasRunning;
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
        refreshLibrary();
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
        else super.onBackPressed();
    }

    // ---------------------------------------------------------------- giao diện

    private void buildUi() {
        LinearLayout root = column();
        root.setBackgroundColor(BG);

        inputRow = row();
        inputRow.setPadding(dp(10), dp(8), dp(10), dp(8));
        linkInput = input("Dán link video / reel Facebook");
        linkInput.setImeOptions(EditorInfo.IME_ACTION_GO);
        linkInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int action, KeyEvent event) {
                openLink(linkInput.getText().toString());
                return true;
            }
        });
        inputRow.addView(linkInput, new LinearLayout.LayoutParams(0, dp(46), 1));
        inputRow.addView(button("Dán", PANEL, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ClipboardManager clip = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                ClipData data = clip.getPrimaryClip();
                if (data != null && data.getItemCount() > 0) {
                    CharSequence text = data.getItemAt(0).coerceToText(MainActivity.this);
                    linkInput.setText(text);
                    openLink(String.valueOf(text));
                }
            }
        }));
        openButton = button("Mở", ACCENT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openLink(linkInput.getText().toString());
            }
        });
        inputRow.addView(openButton);
        root.addView(inputRow);

        stage = new FrameLayout(this);
        stage.setBackgroundColor(Color.BLACK);
        video = new VideoView(this);
        stage.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        stage.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePlay();
            }
        });
        stage.setVisibility(View.GONE);
        root.addView(stage, new LinearLayout.LayoutParams(-1, 0, 0.45f));
        setUpPlayer();

        controls = row();
        controls.setPadding(dp(6), dp(2), dp(6), dp(2));
        playButton = button("▶", PANEL, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePlay();
            }
        });
        controls.addView(playButton);
        controls.addView(button("-10", PANEL, jumpBy(-10000)));
        seekBar = new SeekBar(this);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (fromUser) timeLabel.setText(time(value));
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
        controls.addView(seekBar, new LinearLayout.LayoutParams(0, -2, 1));
        timeLabel = label("0:00", 12, DIM);
        controls.addView(timeLabel);
        controls.addView(button("+10", PANEL, jumpBy(10000)));
        quickMarkButton = button("+Mốc", ACCENT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addMark();
            }
        });
        quickMarkButton.setVisibility(View.GONE);
        controls.addView(quickMarkButton);
        controls.addView(button("⛶", PANEL, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setFullscreen(!fullscreen);
            }
        }));
        controls.setVisibility(View.GONE);
        root.addView(controls);

        markRow = row();
        markRow.setPadding(dp(10), dp(4), dp(10), dp(4));
        noteInput = input("Ghi chú cho mốc (không bắt buộc)");
        markRow.addView(noteInput, new LinearLayout.LayoutParams(0, dp(46), 1));
        markButton = button("Đánh dấu", ACCENT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addMark();
            }
        });
        markRow.addView(markButton);
        markRow.setVisibility(View.GONE);
        root.addView(markRow);

        scroll = new ScrollView(this);
        LinearLayout content = column();
        content.setPadding(dp(10), dp(6), dp(10), dp(16));

        details = column();
        titleLabel = label("", 17, TEXT);
        details.addView(titleLabel);
        sourceLabel = label("", 13, DIM);
        details.addView(sourceLabel);
        downloadButton = button("Tải về chất lượng cao", ACCENT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                download();
            }
        });
        details.addView(downloadButton, new LinearLayout.LayoutParams(-1, dp(48)));
        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setVisibility(View.GONE);
        details.addView(progressBar, new LinearLayout.LayoutParams(-1, -2));
        statusLabel = label("", 13, DIM);
        details.addView(statusLabel);
        marksBox = column();
        details.addView(marksBox);
        details.setVisibility(View.GONE);
        content.addView(details);

        content.addView(label("Video đã xem", 14, DIM));
        libraryBox = column();
        content.addView(libraryBox);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 0.55f));

        root.setFocusableInTouchMode(true);   // để bàn phím không tự bật khi mở app
        setContentView(root);
    }

    private void setFullscreen(boolean on) {
        fullscreen = on;
        int visibility = on ? View.GONE : View.VISIBLE;
        inputRow.setVisibility(visibility);
        scroll.setVisibility(visibility);
        markRow.setVisibility(on || currentId == null ? View.GONE : View.VISIBLE);
        quickMarkButton.setVisibility(on ? View.VISIBLE : View.GONE);
        setRequestedOrientation(on && videoWidth > videoHeight ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        getWindow().getDecorView().setSystemUiVisibility(on
                ? View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION : 0);
    }

    // ---------------------------------------------------------------- mở video

    private void openLink(String text) {
        final String link = FbExtractor.findLink(text);
        if (link == null) {
            toast("Hãy dán link Facebook (facebook.com hoặc fb.watch)");
            return;
        }
        hideKeyboard();
        openButton.setEnabled(false);
        openButton.setText("…");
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
        stopPlayer();
        store.savePosition(id, item.position, 0);   // đưa video này lên đầu danh sách
        currentId = id;
        resumeAt = item.position;
        autoPlay = true;
        jobWasRunning = false;
        titleLabel.setText(item.title);
        noteInput.setText("");
        details.setVisibility(View.VISIBLE);
        stage.setVisibility(View.VISIBLE);
        controls.setVisibility(View.VISIBLE);
        markRow.setVisibility(View.VISIBLE);
        seekBar.setMax(Math.max(1, item.duration));
        seekBar.setProgress(item.position);
        timeLabel.setText(time(item.position));
        refreshMarks();
        refreshLibrary();
        scroll.scrollTo(0, 0);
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
        sourceLabel.setText("Đang xem trực tiếp. Tải về để xem bản nét nhất.");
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
                mp.setOnSeekCompleteListener(new MediaPlayer.OnSeekCompleteListener() {
                    @Override
                    public void onSeekComplete(MediaPlayer m) {
                        pendingSeek = false;
                    }
                });
                int duration = video.getDuration();
                if (duration > 0) seekBar.setMax(duration);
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
                        : "Chọn lại video trong danh sách, hoặc tải về rồi xem."));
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
            refreshLibrary();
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
        timeLabel.setText(time(ms));
        store.savePosition(currentId, ms, duration);
    }

    private View.OnClickListener jumpBy(final int delta) {
        return new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (ready) seek(position() + delta);
            }
        };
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
            boolean playing = ready && video.isPlaying();
            if (ready && !dragging) {
                int at = position();
                seekBar.setProgress(at);
                timeLabel.setText(time(at));
                markButton.setText("Đánh dấu " + time(at));
                if (playing && System.currentTimeMillis() - lastSave > 3000) savePosition();
            }
            playButton.setText(playing ? "❚❚" : "▶");
            showJob();
            if (playing || Downloader.anyRunning()) {
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            } else {
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            }
            handler.postDelayed(this, 500);
        }
    };

    // ---------------------------------------------------------------- mốc thời gian

    private void addMark() {
        if (currentId == null || !ready) {
            toast("Đợi video phát rồi đánh dấu");
            return;
        }
        store.addMark(currentId, position(), noteInput.getText().toString().trim());
        noteInput.setText("");
        hideKeyboard();
        refreshMarks();
        toast("Đã lưu mốc");
    }

    private void refreshMarks() {
        marksBox.removeAllViews();
        if (currentId == null) return;
        List<Store.Mark> marks = store.marks(currentId);
        for (final Store.Mark mark : marks) {
            View.OnClickListener jump = new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!ready) return;
                    seek(mark.at);
                    video.start();
                }
            };
            LinearLayout line = card();
            Button chip = button(time(mark.at), BG, jump);
            chip.setTextColor(MARK);
            line.addView(chip);
            TextView note = label(mark.note.length() > 0 ? mark.note : "(không ghi chú)", 15, TEXT);
            note.setOnClickListener(jump);
            line.addView(note, new LinearLayout.LayoutParams(0, -2, 1));
            line.addView(button("✕", PANEL, new View.OnClickListener() {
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
            }));
            marksBox.addView(line, spaced());
        }
    }

    // ---------------------------------------------------------------- thư viện

    private void refreshLibrary() {
        libraryBox.removeAllViews();
        List<Store.Item> items = store.list();
        if (items.isEmpty()) {
            libraryBox.addView(label("Chưa có video. Dán link ở trên, hoặc trong app Facebook bấm "
                    + "Chia sẻ rồi chọn Mốc Video.", 14, DIM));
        }
        for (final Store.Item item : items) {
            LinearLayout line = card();
            if (item.id.equals(currentId)) ((GradientDrawable) line.getBackground()).setStroke(dp(1), ACCENT);
            LinearLayout info = column();
            TextView title = label(item.title, 14, TEXT);
            title.setMaxLines(2);
            info.addView(title);
            info.addView(label(time(item.position) + " / " + time(item.duration)
                    + (fileExists(item.file) ? " · đã tải" : ""), 12, DIM));
            ProgressBar watched = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            watched.setMax(Math.max(1, item.duration));
            watched.setProgress(item.position);
            watched.setProgressTintList(ColorStateList.valueOf(ACCENT));
            info.addView(watched, new LinearLayout.LayoutParams(-1, dp(8)));
            info.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openVideo(item.id);
                }
            });
            line.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
            line.addView(button("✕", PANEL, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    confirm("Xóa video này và các mốc khỏi danh sách? File đã tải vẫn được giữ.", new Runnable() {
                        @Override
                        public void run() {
                            if (item.id.equals(currentId)) closePlayer();
                            store.delete(item.id);
                            resolved.remove(item.id);
                            refreshLibrary();
                        }
                    });
                }
            }));
            libraryBox.addView(line, spaced());
        }
    }

    private void closePlayer() {
        openSequence++;
        sourceSequence++;
        resetOpenButton();
        stopPlayer();
        currentId = null;
        details.setVisibility(View.GONE);
        stage.setVisibility(View.GONE);
        controls.setVisibility(View.GONE);
        markRow.setVisibility(View.GONE);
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
        downloadButton.setText(playingLocal ? "Đã tải về ✓" : "Tải về chất lượng cao");
        progressBar.setVisibility(running ? View.VISIBLE : View.GONE);
        if (running) {
            progressBar.setIndeterminate(job.percent < 0);
            if (job.percent >= 0) progressBar.setProgress(job.percent);
        }
        statusLabel.setTextColor(job != null && job.failed ? ERROR : DIM);
        statusLabel.setText(job == null ? "" : job.step
                + (running && job.percent >= 0 ? " " + job.percent + "%" : "")
                + (running ? "\nGiữ app đang mở cho đến khi tải xong." : ""));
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
                refreshLibrary();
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

    // ---------------------------------------------------------------- tiện ích giao diện

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private LinearLayout card() {
        LinearLayout l = row();
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(PANEL);
        shape.setCornerRadius(dp(8));
        l.setBackground(shape);
        l.setPadding(dp(8), dp(6), dp(4), dp(6));
        return l;
    }

    private LinearLayout.LayoutParams spaced() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(6);
        return p;
    }

    private TextView label(String text, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setPadding(dp(4), dp(3), dp(4), dp(3));
        return t;
    }

    private EditText input(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT);
        e.setTextSize(14);
        e.setTextColor(TEXT);
        e.setHintTextColor(DIM);
        return e;
    }

    private Button button(String text, int color, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(TEXT);
        b.setBackgroundTintList(new ColorStateList(
                new int[][]{{-android.R.attr.state_enabled}, {}}, new int[]{PANEL, color}));
        b.setMinWidth(dp(42));
        b.setMinimumWidth(dp(42));
        b.setPadding(dp(8), 0, dp(8), 0);
        b.setOnClickListener(listener);
        return b;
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
