package app.mocvideo;

import static app.mocvideo.Ui.*;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.TrafficStats;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.PowerManager;
import android.os.SystemClock;
import android.os.ParcelFileDescriptor;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.DisplayMetrics;
import android.view.DisplayCutout;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.animation.DecelerateInterpolator;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.view.ViewOutlineProvider;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.TransferListener;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.MergingMediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.webkit.ScriptHandler;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

/** Hai màn hình: Trang chủ (các tab Facebook / YouTube / Trình duyệt + ô dán link) và màn xem. */
public class MainActivity extends Activity {
    private static final String STREAM_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
            + "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36";
    private static final String PREFS_NAME = "mocvideo_prefs";
    private static final String KEY_PLAYBACK_SPEED = "playback_speed";
    private static final String KEY_YT_BG_PLAY = "yt_background_play";
    private static final String KEY_AUTO_NEXT = "auto_next";
    private static final String KEY_LIBRARY_GROUP = "library_group";
    private static final String KEY_YT_WARM = "yt_warm";
    private static final String KEY_BG_LOW = "bg_low_quality";
    private static final String KEY_BLUE_ON = "blue_light_on";
    private static final String KEY_COUNTDOWN = "auto_next_countdown";
    private static final String KEY_NEW_EP = "new_episode_alerts_on";
    private static final String KEY_NEW_EP_LAST = "new_episode_last_check";
    private static final String KEY_BLUE_LEVEL = "blue_light_level";
    /** Bản thử: mốc giờ của lần thoát gần nhất đã ghi vào nhật ký (để không ghi trùng ở lần mở sau). */
    private static final String KEY_DIAG_EXIT_SEEN = "diag_exit_seen";
    private static final String KEY_YT_CUT = "yt_ad_cut";
    private static final String KEY_SEARCH_HISTORY = "search_history";
    private static final String KEY_BG_TIP_SEEN = "bg_tip_seen"; // đã xét hộp hướng dẫn giữ nghe nền lần đầu
    private static final String KEY_IDLE_STOP_ON = "idle_stop_on";
    private static final String KEY_IDLE_STOP_MINUTES = "idle_stop_minutes";
    private static final String IDLE_CHANNEL_ID = "idle_stop";
    private static final int IDLE_NOTIFICATION_ID = 7002;
    private static final String ACTION_IDLE_CONTINUE = "app.mocvideo.IDLE_CONTINUE";
    /** Context.RECEIVER_NOT_EXPORTED (Android 13+), viết số để máy cũ không cần biết hằng số này. */
    private static final int RECEIVER_NOT_EXPORTED_FLAG = 0x4;
    private static final String KEY_UPDATE_LAST_CHECK = "update_last_check";
    private static final String KEY_UPDATE_TAG = "update_available_tag";
    private static final String KEY_UPDATE_NOTIFIED = "update_notified_tag";
    private static final String KEY_UPDATE_NOTIF_ASKED = "update_notif_asked";
    private static final String UPDATE_CHANNEL_ID = "update";
    private static final int UPDATE_NOTIFICATION_ID = 7001;
    private static final String ACTION_SHOW_UPDATE = "app.mocvideo.SHOW_UPDATE";
    /** Khóa mới (hướng dẫn chỉ hiện khi xoay ngang): máy đã xem bản cũ ở chế độ dọc vẫn được hiện lại một lần. */
    private static final String KEY_GESTURE_GUIDE_SEEN = "gesture_guide_seen_landscape";
    private static final int SEEK_STEP_MS = 10000;
    private static final int REQ_BACKUP_EXPORT = 21, REQ_BACKUP_IMPORT = 22;

    private final Handler handler = new Handler();
    private final Map<String, FbExtractor.Video> resolved = new HashMap<String, FbExtractor.Video>();
    private final Map<String, TextView> jobLabels = new HashMap<String, TextView>();
    private Store store;
    private SharedPreferences prefs;

    // Trang chủ & 2 Tab nền tảng
    private LinearLayout homeScreen, libraryBox, homeTitleRow, homeInputRow;
    private ScrollView libraryScroll;
    private EditText linkInput;
    private TextView updateBanner;
    /** Thẻ phát hành của bản mới đã tìm thấy (null nếu đang dùng bản mới nhất hoặc chưa biết). */
    private String updateAvailableTag;
    private final Updater.Listener updateListener = new Updater.Listener() {
        @Override
        public void onChecked(String newerTag) {
            applyUpdateState(newerTag, true);
        }
    };
    private TextView openButton, libraryHeader, tabFbButton, tabYtButton, tabWebButton;
    private String activeTab = "fb"; // "fb" hoặc "yt" (trình duyệt là màn hình phủ riêng, không phải một tab của trang chủ)
    private WebTab webTab; // tạo khi mở trình duyệt lần đầu
    private FrameLayout browserScreen; // trình duyệt toàn màn hình, phủ lên trang chủ Mốc Video

    // Màn xem
    private LinearLayout playerScreen, topBar, controls, marksBox, centerOverlay, relatedBox;
    private ScrollView detailScroll;
    private FrameLayout stage;
    private SurfaceView videoSurface;
    private WebView ytWebPlayer;
    private View touchShield;
    /** Khung xem thu nhỏ (vuốt xuống như app YouTube): video thu nhỏ thành khung nổi, phía sau hiện danh sách. */
    private FrameLayout overlayLayer, miniLayer;
    private ImageView miniChevron, miniPlayButton;
    private boolean miniMode;
    // Vị trí khung nhỏ do người dùng kéo: hít mép trái/phải, độ cao theo tỉ lệ (âm là chưa kéo, dùng chỗ mặc định)
    private boolean miniSnapRight = true, miniMoving;
    private float miniYFrac = -1f, miniDownRawX, miniDownRawY, miniStartTx, miniStartTy;
    /** Đang kéo (hoặc đang chạy hiệu ứng) giữa xem đầy đủ và khung nhỏ: khung video đi theo tay. */
    private boolean miniDragging;
    private float miniProgress, miniVel, miniLastY, touchStartRawY, miniDragRange;
    private long miniLastT;
    private ValueAnimator miniAnim;
    private GlassBackground miniBackdrop;
    private SeekBar seekBar;
    private ProgressBar progressBar;
    private ImageView playButton, centerPlayButton;
    private TextView titleLabel, sourceLabel, statusLabel, marksHeader, relatedHeader, downloadButton, timeNow, timeTotal, hudLabel;
    private TextView qualityButton, speedButton;

    // Trạng thái trình phát YouTube WebView
    private boolean usingYtWeb = false;
    private int ytWebPosMs = 0;
    private int ytWebDurMs = 0;
    private boolean ytWebPlaying = false;
    private boolean ytWebUserPaused = false;
    private boolean ytWebSeekApplied = false;
    private boolean inBackgroundMode = false;
    private String ytSelectedQuality = "auto";
    private long bgSince;
    /** Bao lâu sau khi rời app hoặc chuyển bài lúc chạy nền thì còn nhắc trang YouTube phát lại. */
    private long bgGraceMs = 4000;
    /** Tạm dừng quá lâu lúc chạy nền thì nhả thông báo và trang YouTube cho đỡ tốn pin. */
    private static final long BG_IDLE_MS = 60 * 60 * 1000L;
    /** Video YouTube vừa mở, đang chờ lấy tiêu đề. */
    private final Set<String> pendingYtInfo = new HashSet<String>();

    // Hẹn giờ ngủ
    private static final int SLEEP_NONE = 0, SLEEP_MINUTES = 1, SLEEP_END = 2;
    private static final int[] SLEEP_CHOICES = {5, 10, 15, 20, 30, 45, 60, 90, 120};
    private int sleepMode = SLEEP_NONE;
    private long sleepDeadline; // SystemClock.elapsedRealtime() lúc dừng, khi sleepMode = SLEEP_MINUTES
    private boolean sleepShownOn, resumed;
    private TextView sleepButton;

    // Tự dừng khi ngủ quên (xem IdleStop) và màn hình Cài đặt
    private IdleStop idleStop;
    private boolean idleStopOn = true;
    private int idleStopMinutes = IdleStop.DEFAULT_MINUTES;
    private boolean idleNotified;
    private LinearLayout idleBanner, settingsScreen;
    private TextView idleBannerText, setIdleValue, setUpdateValue, setYtAccountValue, setUsageValue;
    private View settingsGearDot, setIdleRow, setMinutesRow, setAutoNextRow, setBgRow, setGroupRow;
    private ToggleSwitch setIdleSwitch, setAutoNextSwitch, setBgSwitch, setGroupSwitch, setWarmSwitch, setCutSwitch, setBgLowSwitch, setBlueSwitch;
    private View blueLightOverlay; // lớp phủ màu hổ phách của bộ lọc ánh sáng xanh, nằm trên cùng cửa sổ
    private boolean blueLightOn;
    // Đếm ngược trước khi tự sang tập tiếp theo
    private boolean countdownOn = true;
    private LinearLayout autoNextBar;
    private TextView autoNextBarText;
    private FbExtractor.RelatedItem countdownItem;
    private int countdownLeft;
    private final Runnable countdownTick = new Runnable() {
        @Override
        public void run() {
            if (countdownItem == null) return;
            countdownLeft--;
            // Hết giờ, hoặc app vừa rời màn hình (không ai nhìn để bấm Hủy): sang tập sau
            if (countdownLeft <= 0 || !resumed || inBackgroundMode || miniMode) {
                // Video không được chạy nền (Facebook) mà app đã rời màn hình: chỉ hủy đếm, không phát tập sau
                finishAutoNextCountdown(BackgroundPolicy.mayAutoNext(resumed, canKeepPlayingInBackground()));
            } else {
                autoNextBarText.setText(AutoNextCountdown.label(FbExtractor.cleanTitle(countdownItem.title), countdownLeft));
                handler.postDelayed(this, 1000);
            }
        }
    };
    // Báo tập mới của phim đang xem dở
    private boolean newEpOn = true;
    private boolean newEpChecking;
    private NewEpisodes.AlertStore newEpStore;
    private LinearLayout newEpBox;
    private ToggleSwitch setCountdownSwitch, setNewEpSwitch;
    private View setCountdownRow, setNewEpRow;
    private int blueLightLevel = BlueLight.DEFAULT_LEVEL;
    private LinearLayout setBlueSliderRow;
    private SeekBar setBlueSeek;
    private TextView setBlueValue;
    private ScrollView settingsScroll;
    private static final long SLEEP_FADE_MS = 30000; // âm lượng nhỏ dần trong 30 giây cuối
    private boolean sleepFading;

    // Video tiếp theo / trước đó (nút trong thông báo, tai nghe)
    private List<FbExtractor.RelatedItem> relatedItems = new ArrayList<FbExtractor.RelatedItem>();
    private SeriesMemory seriesMemory;

    // Kết quả tìm kiếm YouTube trên tab YouTube (searchQuery null = đang hiện thư viện)
    private String searchQuery, searchToken, searchError;
    private List<YtExtractor.SearchItem> searchItems = new ArrayList<YtExtractor.SearchItem>();
    private boolean searchLoading;
    private int searchSeq;

    // Lịch sử xem của tài khoản YouTube (chỉ đọc), nằm trong mục xổ xuống của tab YouTube khi đã đăng nhập
    private boolean ytHistoryMode;   // đang chọn chip "Lịch sử YouTube"
    private boolean historyShown;    // lần dựng danh sách gần nhất có hiện lịch sử (chip nào đang sáng)
    private boolean historyLoading, historyLoaded, historyLoginSeen;
    private String historyToken, historyError;
    private List<YtExtractor.SearchItem> historyItems = new ArrayList<YtExtractor.SearchItem>();
    private int historySeq;

    // Gợi ý từ khóa dưới ô nhập và ảnh bìa kết quả
    private LinearLayout suggestBox;
    private int suggestSeq;
    private boolean suppressSuggest;
    private static final int SUGGEST_MAX = 8;       // số dòng tối đa trong hộp gợi ý (lịch sử + gợi ý YouTube)
    private SearchHistory searchHistory;            // từ khóa đã tìm ở tab YouTube (chỉ lưu trên máy)
    private List<String> ytSuggest = new ArrayList<String>(); // gợi ý YouTube gần nhất cho chữ đang gõ
    private ThumbLoader thumbs;
    private final Runnable suggestRunnable = new Runnable() {
        @Override
        public void run() {
            if (linkInput != null) fetchSuggestions(linkInput.getText().toString().trim());
        }
    };
    private final ArrayList<String> playHistory = new ArrayList<String>();
    private boolean skippingBack;

    // Cử chỉ & Tai nghe Bluetooth
    private AudioManager audioManager;
    /** Lúc vừa bấm phát (nút, tai nghe, thông báo, mở video). Tín hiệu "đổi đường ra âm thanh" ngay sau đó là tai nghe/Bluetooth chập chờn, không phải rút tai nghe thật. */
    private long lastPlayRequestAt;
    private static final long NOISY_GRACE_MS = 4000;
    /** Chỉ dùng cho bản thử (DEMO): giúp tìm lý do video tự dừng. */
    private long lastDiagAt, lastAppPauseAt;
    private int ytPauseSeen, ytConfirmSeen;
    /** Bản thử: gộp log lệnh dừng bị chặn, tự phát lại khi quay lại app, ghi lúc vị trí đi qua mốc quảng cáo đã cắt. */
    private final PauseBlockLog pauseBlockLog = new PauseBlockLog();
    private final ReturnResume returnResume = new ReturnResume();
    private final CueTracker cueTracker = new CueTracker();
    /** Bản thử: chẩn đoán khi video dừng lúc chạy nền (chỉ ghi nhật ký, không đổi cách chạy). */
    private final BgStopDiag.RecentCount bgBlockCounts = new BgStopDiag.RecentCount();
    private long bgEnterAt, bgStopAt, bgStopLoggedAt;
    private JSONObject bgLastObj;
    /** Số luồng âm thanh trên máy qua các lần thăm dò nền, và số luồng ở lần thăm dò ngay trước lúc dừng. */
    private final BgStopDiag.StreamTrend streamTrend = new BgStopDiag.StreamTrend();
    private int bgStopCountBefore = -1;
    private MediaSession mediaSession;
    private float touchStartX, touchStartY, startBrightness;
    private float touchStartBrightnessRaw = -1f; // giá trị screenBrightness gốc (âm = theo hệ thống)
    private boolean brightnessLeftAuto; // lần vuốt độ sáng này đã rời chế độ Tự động (không quay về Tự động giữa chừng)
    private boolean touchInDeadZone;
    // Bấm đúp hai bên khung video để tua
    private final TapGesture tapGesture = new TapGesture(ViewConfiguration.getDoubleTapTimeout(), 750, 0.4f);
    private TextView seekHint, episodesButton, episodesTitle;
    private AutoNextSwitch autoNextSwitch;
    private WatchQueue queue; // hàng đợi "Xem sau"
    private ImageView loopButton, copyButton;
    private boolean loopEnabled; // lặp video đang xem; tự tắt khi mở video khác
    private final Set<String> expandedTitles = new HashSet<String>(); // dòng đang mở rộng tên trong danh sách tập
    private int libraryFilter = LibraryFilter.UNFINISHED; // Chưa xong hoặc Đã xong (không có mục Tất cả)
    private boolean libraryFiltersOpen; // mũi tên ▼ cạnh "đã xem (N)": mở bộ lọc và nút dọn; chỉ nhớ khi app còn chạy
    private boolean libraryGroupEnabled = true; // gộp các tập cùng bộ phim thành một nhóm
    private final Set<String> expandedGroups = new HashSet<String>(); // nhóm đang mở trong thư viện
    // Vòng quay giữa khung video khi mạng chậm phải đợi dữ liệu
    private FrameLayout bufferSpinner;
    private boolean bufferingWanted;
    // Dòng số liệu dưới vòng quay khi đệm lâu (chỉ để chẩn đoán, không đổi cách phát)
    private TextView bufferInfo;
    private long bufferSince, bufferBytesAtStart;
    private final AtomicLong netBytes = new AtomicLong(); // byte ExoPlayer đã tải từ mạng, đếm ở mọi luồng tải
    private final TransferListener netCounter = new TransferListener() {
        @Override
        public void onTransferInitializing(DataSource source, DataSpec dataSpec, boolean isNetwork) {
        }

        @Override
        public void onTransferStart(DataSource source, DataSpec dataSpec, boolean isNetwork) {
        }

        @Override
        public void onBytesTransferred(DataSource source, DataSpec dataSpec, boolean isNetwork, int bytesTransferred) {
            if (isNetwork) netBytes.addAndGet(bytesTransferred);
        }

        @Override
        public void onTransferEnd(DataSource source, DataSpec dataSpec, boolean isNetwork) {
        }
    };
    // Bảng "Danh sách tập" trượt từ bên phải khi xem toàn màn hình (ngang)
    private FrameLayout episodesLayer;
    private LinearLayout episodesPanel, episodesList;
    private View episodesScrim;
    private boolean episodesOpen;
    private boolean relatedLoading, relatedYoutube; // trạng thái tải danh sách liên quan, dùng cho bảng danh sách tập
    private final RelatedGate relatedGate = new RelatedGate(); // quét tập kế sau khi video đã chạy
    private FbExtractor.Video relatedPending; // video đang đợi cổng để quét tập kế
    private FbExtractor.Video relatedSource; // video đã dùng để quét danh sách liên quan, để bấm "Quét lại"
    private String relatedTitle; // tiêu đề dùng để xếp tập và chọn tập kế tiếp
    private boolean filterSameChannel, filterHideShort; // bộ lọc hiển thị danh sách phần tiếp theo
    private LinearLayout relatedTools, episodesTools; // hàng bộ lọc và nút "Tìm tập N" (trang chi tiết, bảng tập)
    private int findingEpisode; // số tập đang được tìm riêng (0 là không)
    private TextView rescanButton, episodesRescanButton, relatedHint, episodesHint;
    private String relatedHintText; // thông báo thiếu tập / tập cuối dưới tiêu đề danh sách
    // Tự phát video tiếp theo khi hết video
    private boolean autoNext = true;
    private String autoNextDoneFor; // video đã tự chuyển tiếp một lần (tránh chuyển lặp khi trang vẫn báo đứng ở cuối)
    private boolean autoNextOpening; // đang tự mở video tiếp: giữ nguyên toàn màn hình
    private int startVolume, touchSlop;
    private boolean isSwiping;
    // Vuốt ngang để tua, giữ ngón để tua nhanh
    private boolean isSeekSwiping, longPressActive, holdBoost;
    private int seekSwipeStartMs, seekSwipeTargetMs;
    private static final float HOLD_SPEED = 2f;
    private static final String HOLD_HUD = "Tua nhanh 2x »";

    // Chất lượng & Tốc độ phát & Tràn viền & Chạy nền YouTube
    private String selectedQuality;
    private float playbackSpeed = 1.0f; // tốc độ đã lưu, chỉ dùng cho phim/truyện
    private float musicSpeed = 1.0f; // nhạc luôn bắt đầu 1x, chỉnh giữa chừng chỉ áp cho bài đang nghe
    private boolean currentIsMusic;
    private boolean cropToFill = true;
    private final PinchZoom pinchZoom = new PinchZoom();
    private ScaleGestureDetector scaleDetector;
    private LinearLayout stageTopBar; // tên phim ở góc trên khi xem toàn màn hình, như YouTube
    private TextView stageTitle;
    private ImageView fullscreenButton;
    private boolean controlsOverlay; // hàng điều khiển đang nổi trên video (toàn màn hình), không còn nền riêng
    private boolean guideShowing;
    private boolean hintShowing; // hudLabel đang hiện chữ báo ngắn (hideHintRunnable sẽ ẩn)
    private boolean pinching; // đang chạm hai ngón: các cử chỉ một ngón tạm bỏ qua cho tới khi nhấc hết ngón
    private boolean ytBgPlayEnabled = true;
    private boolean currentIsYoutube = false;
    private static final float[] SPEEDS = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f};
    private static final String[] SPEED_LABELS = {"0.5x", "0.75x", "1x", "1.25x", "1.5x", "2x"};

    private String currentId;
    private ExoPlayer exoPlayer;
    private DefaultHttpDataSource.Factory httpDataSourceFactory;
    private DefaultDataSource.Factory dataSourceFactory;
    private boolean ready, autoPlay, playingLocal, fullscreen, dragging;
    private boolean jobWasRunning, homeWasBusy, showingPause;
    private int resumeAt, videoWidth, videoHeight;
    private int fsOrientation; // hướng màn hình đã yêu cầu gần nhất (FullscreenOrientation.*), 0 là chưa yêu cầu
    private long lastSave;
    // Thẻ điều khiển phát nhạc của hệ thống (màn hình khóa, thanh thông báo): ảnh bìa đã đọc và lần làm mới gần nhất
    private Bitmap cardArt;
    private String cardArtId, cardMetaKey;
    private long lastCardAt = -1;
    // Sau khi bỏ qua quảng cáo YouTube: tự phát lại nếu trang để video dừng; adLabelShown = dòng chữ "đang bỏ qua" còn trên màn hình
    private final AdResume adResume = new AdResume();
    /** Bản thử: ghi thời gian mỗi lần có quảng cáo (video đứng bao lâu). Không đổi cách phát. */
    private final AdTimeline adTimeline = new AdTimeline();
    /** Giữ vị trí xem: sau quảng cáo, nếu trang tua video chính lùi về mốc bắt đầu của link thì tua lại vị trí cũ. */
    private final PositionGuard posGuard = new PositionGuard();
    /** Bản thử: nhật ký các bất thường khi xem (vị trí nhảy, đổi video, đứng hình, tự dừng, quảng cáo...). */
    private static final DiagLog ANOM_LOG = new DiagLog(150);
    private final PlaybackWatch watch = new PlaybackWatch();
    private boolean adLabelShown;
    private boolean adProbed;   // bản thử: đã đọc dữ liệu quảng cáo của trang cho đợt quảng cáo này
    /** Cắt mốc quảng cáo khỏi dữ liệu trang (xem {@link YtAdCut}); mọi bản đều có công tắc trong Cài đặt, mặc định bật. */
    private boolean ytCutEnabled = true;
    private ScriptHandler ytCutHandler;      // script đầu trang đã nạp (null nếu WebView không hỗ trợ hoặc đang tắt)
    private final AdRequestCount adCount = new AdRequestCount();
    private boolean adEpisode;               // đang trong một đợt quảng cáo, chờ ghi số yêu cầu quảng cáo bị chặn
    private final java.util.HashSet<String> cardArtAsked = new java.util.HashSet<String>();
    private final java.util.Set<String> thumbBusy = java.util.Collections.synchronizedSet(new java.util.HashSet<String>());
    private int openSequence, sourceSequence;

    // ---------------------------------------------------------------- vòng đời

    /**
     * Rút tai nghe (hoặc mất kết nối tai nghe không dây ở máy có báo): app dừng cả Facebook lẫn YouTube để âm thanh
     * không bật ra loa ngoài. Tín hiệu đến ngay sau khi vừa bấm phát thì bỏ qua (xem NOISY_GRACE_MS).
     */
    private final BroadcastReceiver noisyReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || !AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction()) || !isPlayingNow()) {
                return;
            }
            if (SystemClock.elapsedRealtime() - lastPlayRequestAt < NOISY_GRACE_MS) {
                diag("Bỏ qua tín hiệu đổi đường âm thanh (tai nghe hoặc Bluetooth chập chờn) ngay sau khi bấm phát");
                return;
            }
            diag("Tự dừng vì đường âm thanh vừa đổi (tai nghe hoặc Bluetooth)");
            togglePlay();
        }
    };

    /** Nhật ký chẩn đoán của bản thử (xem ở Cài đặt, mục Nhật ký chẩn đoán). */
    private static final DiagLog DIAG_LOG = new DiagLog(60);

    /** Thời gian mở video YouTube (bản thử): ghi riêng vì nhật ký chung bị dòng "chặn lệnh dừng" tràn rất nhanh. */
    private static final DiagLog OPEN_LOG = new DiagLog(40);

    /** Đo pin, thời gian và data theo phiên (chỉ bản thử, xem UsageMeter). Static để sống qua việc dựng lại màn hình. */
    private static final UsageMeter USAGE_METER = new UsageMeter();
    private static final DiagLog USAGE_LOG = new DiagLog(30);
    private static final long USAGE_TICK_MS = 60_000L;
    private ConnectivityManager.NetworkCallback usageNetCallback;
    private boolean usageScreenListening;
    private final OpenTimer openTimer = new OpenTimer();
    /** Đã mở video YouTube nào kể từ lúc mở app chưa (để biết video đang đo có phải lần đầu không). */
    private boolean ytOpenedSinceLaunch;
    /** Khởi động sẵn WebView YouTube lúc mở app (chỉ bản thử; bản chính thức luôn tắt), và lúc đã chạy (0 = chưa). */
    private boolean ytWarmEnabled = true;
    /** Bản thử: nghe nền thì hạ hình xuống thấp nhất để đỡ tốn data; quay lại app thì trả về mức đã chọn. */
    private boolean ytBgLowEnabled;
    private boolean bgLowApplied;
    private boolean bgLowTouched;
    private int bgLowLogs;
    private long ytWarmAt;
    private static final String WARM_HTML = "<!doctype html><meta charset=\"utf-8\">"
            + "<link rel=\"preconnect\" href=\"https://m.youtube.com\">"
            + "<link rel=\"preconnect\" href=\"https://i.ytimg.com\">";

    /**
     * Sau khi app dựng xong thì cho WebView YouTube khởi động sẵn tiến trình trang và nối sẵn tới m.youtube.com,
     * i.ytimg.com, để video YouTube đầu tiên không phải chờ phần này. Bỏ qua nếu người dùng đã mở video YouTube.
     */
    /** Hộp hướng dẫn giữ nghe nền, chỉ lần mở đầu tiên sau khi cài mới. */
    private final Runnable bgTipRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isFinishing() && !isDestroyed()) maybeShowBackgroundTip();
        }
    };
    private final Runnable warmUpYt = new Runnable() {
        @Override
        public void run() {
            if (!ytWarmEnabled || isFinishing() || ytWebPlayer == null || usingYtWeb || ytWarmAt != 0) return;
            ytWarmAt = SystemClock.elapsedRealtime();
            ytWebPlayer.loadDataWithBaseURL("https://m.youtube.com/", WARM_HTML, "text/html", "UTF-8", null);
            openLog("Đã khởi động sẵn WebView YouTube");
        }
    };

    /** Chỉ bản thử: ghi một dòng vào nhật ký thời gian mở video, không hiện thông báo nổi. */
    private void openLog(String line) {
        if (line == null || !Updater.isDemoBuild(this)) return;
        OPEN_LOG.add(System.currentTimeMillis(), line);
    }

    /** Chỉ bản thử: ghi một dòng vào nhật ký bất thường khi xem. */
    private void anomLog(String line) {
        if (line == null || !Updater.isDemoBuild(this)) return;
        ANOM_LOG.add(System.currentTimeMillis(), line);
    }

    /**
     * Chỉ bản thử: lưu nhật ký ra file riêng của app để app bị hệ thống tắt hẳn rồi mở lại vẫn còn dòng cũ, và ghi
     * lý do lần chạy trước kết thúc. Chỉ làm một lần cho mỗi tiến trình (màn hình dựng lại thì bỏ qua).
     */
    private void startDiagPersistence() {
        if (!Updater.isDemoBuild(this)) return;
        try {
            int oldLines = ANOM_LOG.attach(new File(getFilesDir(), "diag_anom.txt"));
            OPEN_LOG.attach(new File(getFilesDir(), "diag_open.txt"));
            DIAG_LOG.attach(new File(getFilesDir(), "diag_other.txt"));
            USAGE_LOG.attach(new File(getFilesDir(), "diag_usage.txt"));
            if (oldLines < 0) return; // cùng tiến trình, đã gắn rồi
            anomLog(ProcessDiag.restartLine(oldLines));
            logPreviousExit();
        } catch (RuntimeException ignored) {
            // chỉ là chẩn đoán, không để làm hỏng việc mở app
        }
    }

    /** Chỉ bản thử: ghi lý do hệ thống cho biết về các lần chạy trước đã kết thúc (Android 11 trở lên). */
    private void logPreviousExit() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return;
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return;
        List<ApplicationExitInfo> exits = am.getHistoricalProcessExitReasons(null, 0, 3);
        if (exits == null) return;
        long seen = prefs.getLong(KEY_DIAG_EXIT_SEEN, 0L);
        long newest = seen;
        long now = System.currentTimeMillis();
        // Danh sách mới nhất trước; ghi cũ trước để dòng mới nhất nằm trên cùng khi xem nhật ký
        for (int i = exits.size() - 1; i >= 0; i--) {
            ApplicationExitInfo info = exits.get(i);
            if (info.getTimestamp() <= seen) continue;
            anomLog(ProcessDiag.exitLine(info.getReason(), info.getStatus(), info.getImportance(), info.getTimestamp(),
                    info.getRss(), info.getDescription(), now, java.util.TimeZone.getDefault()));
            newest = Math.max(newest, info.getTimestamp());
        }
        if (newest > seen) prefs.edit().putLong(KEY_DIAG_EXIT_SEEN, newest).apply();
    }

    /** Chỉ bản thử: hệ thống báo thiếu bộ nhớ thì ghi lại mức báo, đang chạy nền hay không và bộ nhớ Java đang dùng. */
    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (!Updater.isDemoBuild(this) || !ProcessDiag.shouldLogTrim(level)) return;
        Runtime rt = Runtime.getRuntime();
        anomLog(ProcessDiag.trimLine(level, inBackgroundMode, (rt.totalMemory() - rt.freeMemory()) >> 20, rt.maxMemory() >> 20));
    }

    /**
     * Chỉ bản thử: đọc (không đổi gì) dữ liệu video mà trang YouTube đã có sẵn để xem trang có cho biết trước mốc ngắt
     * quảng cáo không, rồi ghi một dòng vào nhật ký bất thường. Không ghi link, cookie hay mã (xem {@link AdProbe}).
     */
    private void probeAdData(final String when, final boolean withBlockedCount) {
        if (!Updater.isDemoBuild(this) || !usingYtWeb || ytWebPlayer == null) return;
        try {
            ytWebPlayer.evaluateJavascript(AdProbe.JS, new ValueCallback<String>() {
                @Override
                public void onReceiveValue(String value) {
                    try {
                        long[] probedCues = CueTracker.parseProbe(value);
                        if (probedCues.length > 0) cueTracker.setCues(probedCues);
                        anomLog(AdProbe.describe(when, value)
                                + (withBlockedCount ? " | " + adCount.peek() + " từ lúc trang bắt đầu tải" : ""));
                    } catch (Throwable ignored) {
                        // chẩn đoán không bao giờ được làm hỏng việc phát video
                    }
                }
            });
        } catch (Throwable ignored) {
            // như trên
        }
    }

    /** Chỉ bản thử: đưa một lần thăm dò (JSON từ trang) cho bộ phát hiện bất thường và ghi các dòng nó trả về. */
    private void feedWatch(JSONObject o, boolean background) {
        if (!Updater.isDemoBuild(this)) return;
        try {
            feedWatchUnsafe(o, background);
        } catch (Throwable ignored) {
            // chẩn đoán không bao giờ được làm hỏng việc phát video
        }
    }

    private void feedWatchUnsafe(JSONObject o, boolean background) {
        PlaybackWatch.Sample s = new PlaybackWatch.Sample();
        s.now = SystemClock.elapsedRealtime();
        s.background = background;
        s.loop = loopEnabled;
        s.userPaused = ytWebUserPaused;
        s.wantedRate = effectiveSpeed();
        if (o.optInt("ad", 0) == 1) {
            s.adFlag = true;
            s.adDur = o.optLong("adDur", 0);
            s.skipButton = o.optInt("sk", 0) == 1;
            s.cur = Math.max(0, ytWebPosMs);   // vị trí video chính đang đứng chờ
            s.dur = Math.max(0, ytWebDurMs);
        } else {
            s.videoId = o.optString("id", "");
            s.cur = o.optLong("cur", 0);
            s.dur = o.optLong("dur", 0);
            s.paused = o.optBoolean("paused", true);
            s.buffering = o.optBoolean("buf", false);
            s.readyState = o.optInt("ready", 0);
            s.errorCode = o.optInt("err", 0);
            s.rate = o.optDouble("wr", 1);
            s.muted = o.optInt("wm", 0) == 1;
            s.hidden = o.optInt("hid", 0) == 1;
            s.pageUptime = o.optLong("up", -1);
            s.adLingering = o.optInt("lag", 0) == 1;
        }
        for (String line : watch.observe(s)) ANOM_LOG.add(System.currentTimeMillis(), line);
    }

    private void watchUser(String what) {
        watch.userAction(SystemClock.elapsedRealtime(), what);
    }

    private String warmNote(long now) {
        if (!ytWarmEnabled) return "khởi động sẵn: tắt";
        if (ytWarmAt == 0) return "khởi động sẵn: bật nhưng chưa kịp chạy";
        return "khởi động sẵn: đã chạy " + OpenTimer.seconds(now - ytWarmAt) + " trước lúc bấm";
    }

    /** Đang đo thời gian mở video mà không còn mở nữa (đóng trình phát, chuyển sang video khác loại): ghi dòng bỏ dở. */
    private void abandonOpenTimer() {
        openLog(openTimer.abandon(SystemClock.elapsedRealtime()));
        openLog(adTimeline.abandon(SystemClock.elapsedRealtime(), java.util.TimeZone.getDefault()));
    }

    private void toggleBgLow() {
        ytBgLowEnabled = !ytBgLowEnabled;
        prefs.edit().putBoolean(KEY_BG_LOW, ytBgLowEnabled).apply();
        if (!ytBgLowEnabled) restoreFromBgLow();
        toast(ytBgLowEnabled ? "Bật giảm chất lượng khi nghe nền, áp dụng từ lần vào nền sau" : "Tắt giảm chất lượng khi nghe nền");
    }

    /** Bật hoặc tắt bộ lọc ánh sáng xanh. Lần đầu bật mà độ mạnh đang bằng 0 thì đặt về mức mặc định. */
    private void toggleBlueLight() {
        blueLightOn = !blueLightOn;
        if (blueLightOn && blueLightLevel <= BlueLight.MIN_LEVEL) blueLightLevel = BlueLight.DEFAULT_LEVEL;
        prefs.edit().putBoolean(KEY_BLUE_ON, blueLightOn).putInt(KEY_BLUE_LEVEL, blueLightLevel).apply();
        applyBlueLight();
    }

    /** Đặt độ mạnh mới của bộ lọc (kéo thanh trượt trong Cài đặt), áp dụng ngay để xem thử. */
    private void setBlueLightLevel(int level, boolean save) {
        blueLightLevel = BlueLight.clamp(level);
        if (save) prefs.edit().putInt(KEY_BLUE_LEVEL, blueLightLevel).apply();
        applyBlueLight();
    }

    /** Đặt màu và hiện hoặc ẩn lớp phủ theo cài đặt hiện tại. */
    private void applyBlueLight() {
        if (blueLightOverlay == null) return;
        if (BlueLight.isActive(blueLightOn, blueLightLevel)) {
            blueLightOverlay.setBackgroundColor(BlueLight.overlayColor(blueLightLevel));
            blueLightOverlay.setVisibility(View.VISIBLE);
        } else {
            blueLightOverlay.setVisibility(View.GONE);
        }
    }

    /** Mức sáng hiện tại theo cài đặt của máy, từ 0 đến 1 (xấp xỉ; mỗi hãng đặt thang tối đa khác nhau). */
    private float systemBrightnessLevel() {
        int setting = -1;
        try {
            setting = android.provider.Settings.System.getInt(getContentResolver(), android.provider.Settings.System.SCREEN_BRIGHTNESS);
        } catch (Exception e) {
            setting = -1;
        }
        int min = 0;
        int max = 255;
        try {
            android.content.res.Resources sys = android.content.res.Resources.getSystem();
            int maxId = sys.getIdentifier("config_screenBrightnessSettingMaximum", "integer", "android");
            if (maxId != 0) max = sys.getInteger(maxId);
            int minId = sys.getIdentifier("config_screenBrightnessSettingMinimum", "integer", "android");
            if (minId != 0) min = sys.getInteger(minId);
        } catch (Exception e) {
            min = 0;
            max = 255;
        }
        return BrightnessGesture.systemLevel(setting, min, max);
    }

    private void toggleYtWarm() {
        ytWarmEnabled = !ytWarmEnabled;
        prefs.edit().putBoolean(KEY_YT_WARM, ytWarmEnabled).apply();
        toast(ytWarmEnabled ? "Bật khởi động sẵn, áp dụng từ lần mở app sau" : "Tắt khởi động sẵn, áp dụng từ lần mở app sau");
    }

    /** Chỉ khi công tắc bật: cắt mốc quảng cáo khỏi dữ liệu trang YouTube. */
    private boolean ytCutActive() {
        return ytCutEnabled;
    }

    /**
     * Nạp đoạn cắt mốc quảng cáo chạy từ đầu trang (trước khi trang gán dữ liệu video). WebView cũ không hỗ trợ thì để
     * onPageStarted nạp muộn hơn (có thể không kịp cắt dữ liệu gán sẵn trong trang, nhưng vẫn cắt được dữ liệu nạp sau).
     */
    private void installYtCut(WebView wv) {
        if (wv == null || !ytCutActive() || ytCutHandler != null) return;
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                ytCutHandler = WebViewCompat.addDocumentStartJavaScript(wv, YtAdCut.JS,
                        new HashSet<String>(Arrays.asList("https://m.youtube.com", "https://www.youtube.com")));
                anomLog("Cắt mốc quảng cáo: bật, nạp từ đầu mỗi trang YouTube");
                return;
            }
        } catch (Throwable ignored) {
            // chẩn đoán và thử nghiệm không bao giờ được làm hỏng việc phát video
        }
        ytCutHandler = null;
        anomLog("Cắt mốc quảng cáo: bật, nhưng WebView không hỗ trợ nạp từ đầu trang nên nạp muộn hơn");
    }

    private void removeYtCut() {
        ScriptHandler h = ytCutHandler;
        ytCutHandler = null;
        if (h == null) return;
        try {
            h.remove();
        } catch (Throwable ignored) {
        }
    }

    private void toggleYtCut() {
        ytCutEnabled = !ytCutEnabled;
        prefs.edit().putBoolean(KEY_YT_CUT, ytCutEnabled).apply();
        if (ytCutEnabled) installYtCut(ytWebPlayer);
        else {
            removeYtCut();
            anomLog("Cắt mốc quảng cáo: tắt");
        }
        toast(ytCutEnabled ? "Bật cắt mốc quảng cáo, áp dụng từ video kế tiếp" : "Tắt cắt mốc quảng cáo, áp dụng từ video kế tiếp");
    }

    /** Chỉ bản thử: ghi số yêu cầu quảng cáo đã bị chặn (chỉ số đếm theo loại, không ghi đường dẫn). */
    private void logBlockedAdRequests(String when) {
        if (!Updater.isDemoBuild(this)) return;
        anomLog(when + ": " + adCount.takeAndReset());
    }

    /** Chỉ bản thử: báo cáo số yêu cầu quảng cáo bị chặn khi đợt quảng cáo vừa xong (video chính đã trở lại). */
    private void reportAdEpisodeEnd() {
        if (!adEpisode || watch.adTransition()) return;
        adEpisode = false;
        logBlockedAdRequests("Trong đợt quảng cáo vừa rồi");
    }

    /** Chỉ bản thử: báo lý do video tự dừng, tối đa một lần mỗi 3 giây (nhật ký thì ghi đủ). Bản chính thức không hiện gì. */
    private void diag(String reason) {
        if (!Updater.isDemoBuild(this)) return;
        DIAG_LOG.add(System.currentTimeMillis(), reason); // nhật ký ghi hết, thông báo nổi thì giãn cách
        long now = SystemClock.elapsedRealtime();
        if (now - lastDiagAt < 3000) return;
        lastDiagAt = now;
        toast("[Chẩn đoán] " + reason);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        installCrashLog();
        CookieManager.getInstance().setAcceptCookie(true);
        store = Store.get(this);
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        startDiagPersistence();
        resumeUsageMeterAfterRebuild();
        thumbs = new ThumbLoader();
        seriesMemory = new SeriesMemory(new SeriesMemory.Storage() {
            @Override
            public String load() {
                return prefs.getString("series_memory", null);
            }

            @Override
            public void save(String json) {
                prefs.edit().putString("series_memory", json).apply();
            }
        });
        queue = new WatchQueue(new WatchQueue.Storage() {
            @Override
            public String load() {
                return prefs.getString("watch_queue", null);
            }

            @Override
            public void save(String json) {
                prefs.edit().putString("watch_queue", json).apply();
            }
        });
        newEpStore = new NewEpisodes.AlertStore(new SeriesMemory.Storage() {
            @Override
            public String load() {
                return prefs.getString("new_episode_alerts", null);
            }

            @Override
            public void save(String json) {
                prefs.edit().putString("new_episode_alerts", json).apply();
            }
        });
        countdownOn = prefs.getBoolean(KEY_COUNTDOWN, true);
        newEpOn = prefs.getBoolean(KEY_NEW_EP, true);
        playbackSpeed = prefs.getFloat(KEY_PLAYBACK_SPEED, 1.0f);
        ytBgPlayEnabled = prefs.getBoolean(KEY_YT_BG_PLAY, true);
        autoNext = prefs.getBoolean(KEY_AUTO_NEXT, true);
        libraryGroupEnabled = prefs.getBoolean(KEY_LIBRARY_GROUP, true);
        ytWarmEnabled = Updater.isDemoBuild(this) && prefs.getBoolean(KEY_YT_WARM, true); // bản chính thức không khởi động sẵn
        ytCutEnabled = prefs.getBoolean(KEY_YT_CUT, true);
        ytBgLowEnabled = prefs.getBoolean(KEY_BG_LOW, true);
        blueLightOn = prefs.getBoolean(KEY_BLUE_ON, false);
        blueLightLevel = BlueLight.clamp(prefs.getInt(KEY_BLUE_LEVEL, BlueLight.DEFAULT_LEVEL));
        searchHistory = new SearchHistory(new WebHistory.Storage() {
            @Override
            public String load() {
                return prefs.getString(KEY_SEARCH_HISTORY, null);
            }

            @Override
            public void save(String json) {
                prefs.edit().putString(KEY_SEARCH_HISTORY, json).apply();
            }
        });
        idleStopOn = prefs.getBoolean(KEY_IDLE_STOP_ON, true);
        idleStopMinutes = IdleStop.clampMinutes(prefs.getInt(KEY_IDLE_STOP_MINUTES, IdleStop.DEFAULT_MINUTES));
        idleStop = new IdleStop(idleStopOn ? idleStopMinutes : 0);
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        initExoPlayer();
        buildUi();
        try {
            registerReceiver(noisyReceiver, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
        } catch (RuntimeException ignored) {
        }
        try {
            IntentFilter idleFilter = new IntentFilter(ACTION_IDLE_CONTINUE);
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(idleReceiver, idleFilter, RECEIVER_NOT_EXPORTED_FLAG);
            else registerReceiver(idleReceiver, idleFilter);
        } catch (RuntimeException ignored) {
        }
        handler.removeCallbacks(idleTick);
        handler.postDelayed(idleTick, 5000);
        setupMediaSession();
        setupBackgroundServiceListener();
        if (!Downloader.anyRunning()) Downloader.delete(new File(getFilesDir(), "tmp"));
        showLastCrash();
        restoreUpdateState();
        handler.postDelayed(warmUpYt, 1500); // đợi giao diện vẽ xong rồi mới khởi động sẵn, để không làm chậm lúc mở app
        handler.postDelayed(bgTipRunnable, 1200);
        if (state == null) {
            handleShare(getIntent());
            checkUpdateNow(true);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleShare(intent);
        if (intent != null && ACTION_SHOW_UPDATE.equals(intent.getAction())) {
            intent.setAction(null);   // bấm thông báo: mở hộp thoại cập nhật
            Updater.check(this, true, true, updateListener);
        }
    }

    /** Nhận link từ nút Chia sẻ (ACTION_SEND) hoặc khi bấm link YouTube/Facebook rồi chọn mở bằng Mốc Video (ACTION_VIEW). */
    private void handleShare(Intent intent) {
        if (intent == null) return;
        if ((intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return;
        String action = intent.getAction();
        String text = null;
        if (Intent.ACTION_SEND.equals(action)) text = intent.getStringExtra(Intent.EXTRA_TEXT);
        else if (Intent.ACTION_VIEW.equals(action)) text = intent.getDataString();
        if (text != null) openLink(text);
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        maybeCheckNewEpisodes(false);
        usageSample();
        if (UpdatePolicy.shouldRecheck(System.currentTimeMillis(), prefs.getLong(KEY_UPDATE_LAST_CHECK, 0),
                UpdatePolicy.RECHECK_INTERVAL_MS)) {
            checkUpdateNow(false);
        }
        if (sleepMode == SLEEP_MINUTES) {
            handler.removeCallbacks(sleepTick);
            handler.post(sleepTick); // đồng hồ trên nút chạy từng giây khi đang mở app
        }
        clearIdleNotification(); // quay lại app là đã thấy thông báo; đang nhắc thì thẻ trên video thay thế
        boolean wasBackground = inBackgroundMode;
        inBackgroundMode = false;
        if (wasBackground && usingYtWeb && Updater.isDemoBuild(this)) {
            anomLog(BgStopDiag.edgeLine("lúc quay lại", systemSnapshot()));
        }
        bgStopReset();
        if (Updater.isDemoBuild(this) && wasBackground && usingYtWeb && currentIsYoutube && currentId != null && ready
                && ytWebPlaying && !ytWebUserPaused) {
            returnResume.arm(SystemClock.elapsedRealtime()); // video đang chạy nền mà không do bạn dừng: canh chừng vài giây
        } else {
            returnResume.reset();
        }
        handler.removeCallbacks(bgKeepAliveRunnable);
        handler.removeCallbacks(bgIdleRunnable);
        restoreFromBgLow();
        if (ytWebPlayer != null) {
            ytWebPlayer.onResume();
            ytWebPlayer.resumeTimers();
        }
        if (webTab != null) webTab.onAppResume();
        if (currentId == null) {
            refreshLibrary();
            updateLoginVisuals();
        } else {
            if (mediaSession != null) mediaSession.setActive(true);
            if (!usingYtWeb && exoPlayer != null && videoSurface != null) {
                exoPlayer.setVideoSurfaceView(videoSurface);
            }
            if (usingYtWeb) {
                sizeStage();
            }
            if (!isPlayingNow()) {
                PlaybackService.stop(this);
            }
        }
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        resumed = false;
        usageSample();
        handler.removeCallbacks(longPressRunnable);
        longPressActive = false;
        endHoldBoost();
        savePosition();
        boolean keepBackground = currentId != null && currentIsYoutube && ytBgPlayEnabled && ready
                && (isPlayingNow() || (usingYtWeb && !ytWebUserPaused));
        if (keepBackground) {
            inBackgroundMode = true;
            bgSince = SystemClock.elapsedRealtime();
            bgGraceMs = 4000;
            bgEnterAt = bgSince;
            bgStopReset();
            if (Updater.isDemoBuild(this) && usingYtWeb) anomLog(BgStopDiag.edgeLine("lúc vào chạy nền", systemSnapshot()));
            if (usingYtWeb && ytWebPlayer != null) {
                ytWebPlayer.onResume();
                ytWebPlayer.resumeTimers();
                evalYtJs("var v=document.querySelector('video');if(v){v.muted=false;if(v.paused)v.play();}");
                handler.removeCallbacks(bgKeepAliveRunnable);
                handler.postDelayed(bgKeepAliveRunnable, 250);
                startBgLowQuality();
            } else if (exoPlayer != null) {
                exoPlayer.clearVideoSurface();
            }
            bgNotify(true);
        } else {
            inBackgroundMode = false;
            handler.removeCallbacks(bgKeepAliveRunnable);
            if (usingYtWeb && ytWebPlayer != null) {
                evalYtJs("var v=document.querySelector('video');if(v&&!v.paused)v.pause();");
                ytWebPlaying = false;
                syncPlayState(false, false);
                ytWebPlayer.onPause();
            } else if (exoPlayer != null) {
                // Facebook không chạy nền: dừng cả khi đang đệm dở (đã đặt sẵn "phát khi đủ dữ liệu") để tải xong không tự phát
                if (BackgroundPolicy.mustPauseOnLeave(exoPlayer.isPlaying(), exoPlayer.getPlayWhenReady())) {
                    exoPlayer.pause();
                    syncPlayState(false, false);
                }
                autoPlay = false;
            }
            PlaybackService.stop(this);
        }
        handler.removeCallbacks(tick);
        super.onPause();
    }

    /**
     * Theo dõi video khi chạy nền: lưu vị trí, cập nhật thông báo. Chỉ nhắc phát lại trong vài giây đầu
     * (lúc vừa rời app); sau đó để yên, tránh phát đè lên cuộc gọi hay app khác.
     */
    /** Đang nghe nền YouTube và bật giảm chất lượng. */
    private boolean bgLowQualityActive() {
        return ytBgLowEnabled && inBackgroundMode && usingYtWeb && currentIsYoutube && ytWebPlayer != null;
    }

    /**
     * Cứ vài giây kiểm tra: hình đang cao hơn 144p thì hạ xuống (trang chuyển video mới hoặc tự đẩy lên lại cũng hạ lại).
     * Tiếng nằm ở luồng riêng nên không đổi. Mỗi lần hạ ghi nhật ký (tối đa vài dòng một phiên nền) để biết YouTube có nghe không.
     */
    private final Runnable bgLowQualityRunnable = new Runnable() {
        @Override
        public void run() {
            if (!bgLowQualityActive()) {
                // Đang chuyển video (tự phát tiếp) nên trình phát tạm chưa sẵn sàng: đợi rồi kiểm tra lại, đừng bỏ vòng lặp
                if (ytBgLowEnabled && inBackgroundMode) handler.postDelayed(this, 3000);
                return;
            }
            String js = "(function(){var p=document.getElementById('movie_player')||document.querySelector('.html5-video-player');"
                    + "if(!p||!p.getPlaybackQuality)return '';var c=p.getPlaybackQuality();"
                    + "if(c&&c!=='tiny'&&c!=='unknown'){if(p.setPlaybackQualityRange)p.setPlaybackQualityRange('tiny','tiny');"
                    + "if(p.setPlaybackQuality)p.setPlaybackQuality('tiny');}return c||'';})();";
            ytWebPlayer.evaluateJavascript(js, new ValueCallback<String>() {
                @Override
                public void onReceiveValue(String value) {
                    String before = value == null ? "" : value.replace("\"", "");
                    if (before.isEmpty() || "null".equals(before) || "tiny".equals(before) || "unknown".equals(before)) return;
                    bgLowApplied = true;
                    if (bgLowLogs < 6) {
                        bgLowLogs++;
                        diag("Nghe nền: hạ chất lượng hình " + ytQualityLabel(before) + " → 144p (lần " + bgLowLogs
                                + "; nếu dòng này lặp lại liên tục là YouTube không nghe theo)");
                    }
                }
            });
            handler.postDelayed(this, 10_000);
        }
    };

    private void startBgLowQuality() {
        if (!ytBgLowEnabled) return;
        bgLowTouched = true;
        bgLowLogs = 0;
        handler.removeCallbacks(bgLowQualityRunnable);
        handler.postDelayed(bgLowQualityRunnable, 1500);
    }

    /** Quay lại app (hoặc tắt công tắc): trả chất lượng hình về mức bạn đã chọn, Tự động thì để YouTube tự chọn lại. */
    private void restoreFromBgLow() {
        handler.removeCallbacks(bgLowQualityRunnable);
        // Dù video đã đổi sang trang mới trong lúc nghe nền, YouTube có thể nhớ mức thấp: luôn trả về mức đã chọn
        if (!bgLowApplied && !bgLowTouched) return;
        bgLowApplied = false;
        bgLowTouched = false;
        if (usingYtWeb && ytWebPlayer != null) {
            applyYtQuality(ytSelectedQuality);
            diag("Quay lại app: trả chất lượng hình về " + ("auto".equals(ytSelectedQuality) ? "Tự động" : ytQualityLabel(ytSelectedQuality)));
        }
    }

    private final Runnable bgKeepAliveRunnable = new Runnable() {
        @Override
        public void run() {
            if (!inBackgroundMode || !usingYtWeb || ytWebPlayer == null || !ytBgPlayEnabled || ytWebUserPaused) {
                return;
            }
            boolean justLeft = SystemClock.elapsedRealtime() - bgSince < bgGraceMs;
            String js = "(function(){"
                    + "var v=document.querySelector('video');"
                    + "if(!v)return '';"
                    + JS_PAUSE_HOOK
                    + "window.__mocBlock=" + (ytWebUserPaused ? 0 : 1) + ";"
                    + JS_CONFIRM_CONTINUE
                    + endGuardJs()
                    + "if(v.loop!==" + loopEnabled + ")v.loop=" + loopEnabled + ";"
                    + (justLeft ? "if(v.muted)v.muted=false;if(v.paused&&!v.ended){try{var pr=v.play();if(pr&&pr.then)pr.then(function(){window.__mocPE='';},"
                    + "function(e){window.__mocPE=(e&&e.name)||'?';});}catch(e){window.__mocPE='sync';}}" : "")
                    + "if(document.querySelector('.ad-showing'))return JSON.stringify({ad:1,adDur:(v.duration&&isFinite(v.duration))?Math.round(v.duration*1000):0,"
                    + "adCur:Math.round((v.currentTime||0)*1000),sk:0});"
                    + JS_PAGE_VIDEO_ID
                    // Chỉ để chẩn đoán: dữ liệu đệm còn phía trước, trạng thái trang thật (app đã giả lập hidden)
                    + "var _bf=-1;try{var _b=v.buffered,_t=v.currentTime||0;_bf=0;for(var _i=0;_i<_b.length;_i++){"
                    + "if(_t>=_b.start(_i)-0.1&&_t<=_b.end(_i)+0.1){_bf=Math.round((_b.end(_i)-_t)*1000);break;}}}catch(e){_bf=-1;}"
                    + "var _vs='';try{var _d=Object.getOwnPropertyDescriptor(Document.prototype,'visibilityState');"
                    + "_vs=String(_d&&_d.get?_d.get.call(document):document.visibilityState);}catch(e){}"
                    + "return JSON.stringify({id:id,cur:Math.round((v.currentTime||0)*1000),"
                    + "dur:(v.duration&&isFinite(v.duration))?Math.round(v.duration*1000):0,paused:v.paused,"
                    + "buf:!v.paused&&v.readyState<3,ready:v.readyState,wr:v.playbackRate||1,wm:v.muted?1:0,"
                    + "hid:document.hidden?1:0,up:Math.round(performance.now()),err:v.error?v.error.code:0,"
                    + "ns:v.networkState,bf:_bf,vo:Math.round((v.volume==null?1:v.volume)*100),vs:_vs,pe:window.__mocPE||'',"
                    + "bk:window.__mocBK||0,pa:window.__mocPAt?Math.max(0,Date.now()-window.__mocPAt):-1});"
                    + "})();";
            ytWebPlayer.evaluateJavascript(js, new ValueCallback<String>() {
                @Override
                public void onReceiveValue(String value) {
                    if (!inBackgroundMode || !usingYtWeb || value == null || value.equals("null") || value.length() < 6) return;
                    try {
                        String raw = new JSONArray("[" + value + "]").getString(0);
                        if (raw.isEmpty()) return;
                        JSONObject o = new JSONObject(raw);
                        feedWatch(o, true);
                        if (o.optInt("ad", 0) == 1) {
                            if (!adProbed) {
                                adProbed = true;
                                adEpisode = true;
                                logBlockedAdRequests("Yêu cầu quảng cáo bị chặn tới lúc quảng cáo xuất hiện (chạy nền)");
                                probeAdData("lúc quảng cáo xuất hiện (chạy nền)", false);
                            }
                            return; // quảng cáo đang chạy: như trước, chưa có gì để cập nhật
                        }
                        if (isOtherYtVideo(o.optString("id", ""))) return;
                        adProbed = false;
                        reportAdEpisodeEnd();
                        int d = o.optInt("dur", 0);
                        int bgCur = o.optInt("cur", ytWebPosMs);
                        if (!EmptyVideoGap.isEmpty(bgCur, d, o.optInt("ready", -1), ytWebPosMs, ytWebDurMs)) {
                            ytWebPosMs = bgCur; // video chính đang trống (giữa quảng cáo) hay vừa bị trang đặt lại thì giữ vị trí đã biết
                        }
                        if (d > 0 && Updater.isDemoBuild(MainActivity.this)) anomLog(cueTracker.observe(ytWebPosMs));
                        if (d > 0) {
                            if (ytWebDurMs <= 0) lastCardAt = -1; // vừa biết thời lượng: làm mới thẻ ngay
                            ytWebDurMs = d;
                        }
                        if (!ready && d > 0) markYtReadyInBackground(); // vừa chuyển bài lúc chạy nền
                        if (o.optBoolean("paused", false) && d > 0 && ytWebPosMs >= d - 1500 && onVideoEnded()) {
                            return; // hết video: đã dừng theo hẹn giờ hoặc đã chuyển sang video tiếp theo
                        }
                        boolean playing = !o.optBoolean("paused", false);
                        if (Updater.isDemoBuild(MainActivity.this)) bgStopWatch(o, playing, d);
                        if (playing != ytWebPlaying) {
                            ytWebPlaying = playing;
                            syncPlayState(playing, false);
                            bgNotify(playing);
                        }
                        if (MediaCardInfo.refreshDue(SystemClock.elapsedRealtime(), lastCardAt, MediaCardInfo.REFRESH_MS)) {
                            refreshMediaSession(ytWebPlaying);
                        }
                        if (System.currentTimeMillis() - lastSave > 4000) savePosition();
                    } catch (Exception ignored) {
                    }
                }
            });
            handler.postDelayed(this, justLeft ? 600 : 2000);
        }
    };

    private void bgStopReset() {
        bgStopAt = 0;
        bgLastObj = null;
        bgBlockCounts.reset();
        streamTrend.reset();
        bgStopCountBefore = -1;
        handler.removeCallbacks(bgStopFollowUp);
    }

    /** Chỉ bản thử: số luồng âm thanh đang phát trên máy (kể cả app khác), -1 nếu không đọc được. */
    private int streamCount() {
        try {
            if (audioManager == null) return -1;
            List<AudioPlaybackConfiguration> cfg = audioManager.getActivePlaybackConfigurations();
            return cfg == null ? -1 : cfg.size();
        } catch (Exception e) {
            return -1;
        }
    }

    /** Chỉ bản thử: ảnh chụp tình trạng máy (màn hình, tiết kiệm pin, âm thanh). Mỗi nhóm đọc riêng, lỗi nhóm nào bỏ nhóm đó. */
    private BgStopDiag.Snapshot systemSnapshot() {
        BgStopDiag.Snapshot s = new BgStopDiag.Snapshot();
        if (inBackgroundMode && bgEnterAt > 0) s.sinceBgMs = SystemClock.elapsedRealtime() - bgEnterAt;
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                s.screenOn = pm.isInteractive() ? 1 : 0;
                s.powerSave = pm.isPowerSaveMode() ? 1 : 0;
                s.doze = pm.isDeviceIdleMode() ? 1 : 0;
            }
        } catch (Exception ignored) {
        }
        try {
            if (audioManager != null) {
                s.musicActive = audioManager.isMusicActive() ? 1 : 0;
                s.audioMode = audioManager.getMode();
                s.musicVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
                s.musicVolumeMax = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                List<AudioPlaybackConfiguration> cfg = audioManager.getActivePlaybackConfigurations();
                s.playbackCount = cfg == null ? -1 : cfg.size();
                if (cfg != null) {
                    // Chỉ loại âm thanh (nhạc/video, thông báo, đàm thoại…), không biết và không ghi tên app nào
                    try {
                        int[] kinds = new int[cfg.size()];
                        for (int i = 0; i < kinds.length; i++) {
                            android.media.AudioAttributes attrs = cfg.get(i).getAudioAttributes();
                            kinds[i] = attrs == null ? 0 : attrs.getUsage();
                        }
                        s.usages = BgStopDiag.usageSummary(kinds);
                    } catch (Exception ignored) {
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return s;
    }

    private void fillVideoFields(BgStopDiag.Snapshot s, JSONObject o) {
        s.readyState = o.optInt("ready", -1);
        s.networkState = o.optInt("ns", -1);
        s.bufferedAheadMs = o.optLong("bf", -1);
        s.videoError = o.optInt("err", 0);
        s.muted = o.has("wm") ? o.optInt("wm", -1) : -1;
        s.volumePct = o.optInt("vo", -1);
        s.visibility = o.optString("vs", "");
        s.playError = o.optString("pe", "");
        s.lastJsPauseAgoMs = o.has("pa") ? o.optLong("pa", -2) : -2;
        s.blockedRecent = bgBlockCounts.increase(SystemClock.elapsedRealtime(), 10_000);
    }

    /**
     * Chỉ bản thử, chỉ ghi nhật ký: video đang phát mà lúc chạy nền tự dừng (không phải bạn bấm) thì ghi một dòng nói rõ máy và video
     * lúc đó ra sao; 10 s sau nếu còn dừng thì ghi thêm một dòng; chạy lại thì ghi sau bao lâu. Không đổi gì về cách phát.
     */
    private void bgStopWatch(JSONObject o, boolean playing, int dur) {
        long now = SystemClock.elapsedRealtime();
        bgBlockCounts.add(now, o.optInt("bk", 0));
        bgLastObj = o;
        int countBefore = streamTrend.last();       // số luồng ở lần thăm dò trước (lúc video còn chạy)
        streamTrend.add(now, streamCount());
        if (playing) {
            if (bgStopAt != 0) {
                anomLog("Video chạy lại sau " + OpenTimer.seconds(now - bgStopAt) + " dừng (vẫn ở chạy nền)");
                bgStopAt = 0;
                handler.removeCallbacks(bgStopFollowUp);
            }
            return;
        }
        if (!ytWebPlaying || ytWebUserPaused || bgStopAt != 0) return;
        if (dur > 0 && ytWebPosMs >= dur - 1500) return; // hết video
        if (bgStopLoggedAt != 0 && now - bgStopLoggedAt < 3000) return;
        BgStopDiag.Snapshot s = systemSnapshot();
        fillVideoFields(s, o);
        s.countBefore = countBefore;
        s.trend = streamTrend.describe(now);
        bgStopCountBefore = countBefore;
        anomLog(PlaybackWatch.MARK + BgStopDiag.stopLine(s));
        bgStopAt = now;
        bgStopLoggedAt = now;
        handler.removeCallbacks(bgStopFollowUp);
        handler.postDelayed(bgStopFollowUp, 10_000);
    }

    private final Runnable bgStopFollowUp = new Runnable() {
        @Override
        public void run() {
            if (bgStopAt == 0 || !inBackgroundMode || ytWebPlaying || ytWebUserPaused) return;
            long now = SystemClock.elapsedRealtime();
            BgStopDiag.Snapshot s = systemSnapshot();
            if (bgLastObj != null) fillVideoFields(s, bgLastObj);
            streamTrend.add(now, s.playbackCount);
            s.countBefore = bgStopCountBefore;
            s.trend = streamTrend.describe(now);
            anomLog(BgStopDiag.followUpLine(s, now - bgStopAt));
        }
    };

    private final Runnable bgIdleRunnable = new Runnable() {
        @Override
        public void run() {
            if (!inBackgroundMode || isPlayingNow()) return;
            savePosition();
            inBackgroundMode = false;
            handler.removeCallbacks(bgKeepAliveRunnable);
            PlaybackService.stop(MainActivity.this);
            if (usingYtWeb && ytWebPlayer != null) ytWebPlayer.onPause();
        }
    };

    private void scheduleBgIdle() {
        handler.removeCallbacks(bgIdleRunnable);
        if (inBackgroundMode) handler.postDelayed(bgIdleRunnable, BG_IDLE_MS);
    }

    @Override
    protected void onDestroy() {
        if (Updater.isDemoBuild(this)) {
            boolean playingNow = usingYtWeb ? ytWebPlaying : (exoPlayer != null && exoPlayer.isPlaying());
            anomLog(ProcessDiag.destroyLine(isFinishing(), isChangingConfigurations(), inBackgroundMode, playingNow));
        }
        handler.removeCallbacks(hideControlsRunnable);
        handler.removeCallbacks(singleTapRunnable);
        handler.removeCallbacks(seekChainEnd);
        handler.removeCallbacks(showSpinnerRunnable);
        handler.removeCallbacks(bufferInfoTick);
        handler.removeCallbacks(bgIdleRunnable);
        handler.removeCallbacks(bgKeepAliveRunnable);
        handler.removeCallbacks(sleepTick);
        handler.removeCallbacks(idleTick);
        handler.removeCallbacks(bgTipRunnable);
        handler.removeCallbacks(suggestRunnable);
        if (Updater.isDemoBuild(this)) {
            handler.removeCallbacks(usageTick);
            if (isChangingConfigurations()) usageListen(false);
            else stopUsageMeter("app đóng");
        }
        if (thumbs != null) thumbs.shutdown();
        try {
            unregisterReceiver(noisyReceiver);
        } catch (RuntimeException ignored) {
        }
        try {
            unregisterReceiver(idleReceiver);
        } catch (RuntimeException ignored) {
        }
        if (idleNotified) clearIdleNotification(); // lời nhắc hết nghĩa; thông báo "Đã dừng video" thì để lại cho người dùng thấy
        PlaybackService.setListener(null);
        PlaybackService.setMediaSession(null);
        PlaybackService.setArtwork(null);
        PlaybackService.stop(this);
        if (webTab != null) {
            webTab.destroy();
            webTab = null;
        }
        if (mediaSession != null) {
            mediaSession.setActive(false);
            mediaSession.release();
            mediaSession = null;
        }
        if (ytWebPlayer != null) {
            ytWebPlayer.stopLoading();
            ytWebPlayer.loadUrl("about:blank");
            ytWebPlayer.destroy();
            ytWebPlayer = null;
        }
        if (exoPlayer != null) {
            exoPlayer.release();
            exoPlayer = null;
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (settingsOpen()) hideSettings();
        else if (browserOpen()) {
            if (!webTab.handleBack()) closeBrowser(); // lùi một trang/đóng tab; hết đường lùi thì về Mốc Video
        } else if (episodesOpen) closeEpisodes(true); // Back đóng bảng danh sách tập trước, bấm tiếp mới thoát toàn màn hình
        else if (fullscreen) setFullscreen(false);
        else if (currentId != null) showHome();
        else super.onBackPressed();
    }

    /** Rời app là khóa trình duyệt ngay (nếu đã bật khóa). Dùng onStop để hộp thoại sinh trắc không gây khóa nhầm. */
    @Override
    protected void onStop() {
        if (webTab != null) webTab.lockNow();
        super.onStop();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && fullscreen) applySystemBars();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (currentId != null) {
            applySystemBars();
            sizeStage();
        }
        if (miniMode) { // khung nhỏ phải nằm gọn trong màn hình mới: đợi bố cục xong rồi đặt lại
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    placeMini();
                }
            }, 150);
        }
    }

    private void setupBackgroundServiceListener() {
        PlaybackService.setListener(new PlaybackService.ControlListener() {
            @Override
            public void onToggleFromNotification() {
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        idleTouch();
                        if (!ready) return;
                        boolean nowPlaying;
                        if (usingYtWeb) {
                            watchUser(ytWebPlaying ? "dừng từ thông báo" : "phát từ thông báo");
                            if (ytWebPlaying) {
                                ytWebUserPaused = true;
                                evalYtJs("var v=document.querySelector('video');if(v)v.pause();");
                                ytWebPlaying = false;
                                savePosition();
                                nowPlaying = false;
                                scheduleBgIdle();
                            } else {
                                lastPlayRequestAt = SystemClock.elapsedRealtime();
                                ytWebUserPaused = false;
                                evalYtJs("var v=document.querySelector('video');if(v){v.muted=false;v.play();}");
                                ytWebPlaying = true;
                                applyPlaybackSpeed();
                                nowPlaying = true;
                                handler.removeCallbacks(bgIdleRunnable);
                                if (inBackgroundMode) {
                                    handler.removeCallbacks(bgKeepAliveRunnable);
                                    handler.post(bgKeepAliveRunnable);
                                }
                            }
                        } else {
                            if (exoPlayer == null) return;
                            if (exoPlayer.isPlaying()) {
                                exoPlayer.pause();
                                savePosition();
                                nowPlaying = false;
                            } else {
                                exoPlayer.play();
                                applyPlaybackSpeed();
                                nowPlaying = true;
                            }
                        }
                        syncPlayState(nowPlaying, false);
                        bgNotify(nowPlaying);
                    }
                });
            }

            @Override
            public void onNextFromNotification() {
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        skipNext();
                    }
                });
            }

            @Override
            public void onPreviousFromNotification() {
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        skipPrevious();
                    }
                });
            }

            @Override
            public void onStopFromNotification() {
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (usingYtWeb) {
                            watchUser("tắt từ thông báo");
                            ytWebUserPaused = true;
                            evalYtJs("var v=document.querySelector('video');if(v)v.pause();");
                            ytWebPlaying = false;
                            savePosition();
                            syncPlayState(false, false);
                        } else if (exoPlayer != null && exoPlayer.isPlaying()) {
                            exoPlayer.pause();
                            savePosition();
                            syncPlayState(false, false);
                        }
                    }
                });
            }
        });
    }

    private void toggleYtBackgroundPlay() {
        ytBgPlayEnabled = !ytBgPlayEnabled;
        prefs.edit().putBoolean(KEY_YT_BG_PLAY, ytBgPlayEnabled).apply();
        updateBgPlayVisuals();
        if (ytBgPlayEnabled) {
            requestNotificationPermissionIfNeeded();
            toast("Đã BẬT chạy nền YouTube");
        } else {
            PlaybackService.stop(this);
            toast("Đã TẮT chạy nền YouTube");
        }
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
        }
    }

    /** Nút "Nền" không còn ngoài màn hình: bật/tắt chạy nền YouTube nằm trong Cài đặt. Hàm này chỉ còn lo nút tải. */
    private void updateBgPlayVisuals() {
        if (downloadButton != null) {
            downloadButton.setVisibility(currentIsYoutube ? View.GONE : View.VISIBLE);
        }
    }

    /** Trạng thái đăng nhập YouTube hiện ở dòng "Tài khoản YouTube" trong Cài đặt. */
    private void updateLoginVisuals() {
        boolean now = YtExtractor.isLoggedIn();
        if (now != historyLoginSeen) { // đăng nhập hoặc đăng xuất: bỏ lịch sử của tài khoản cũ
            historyLoginSeen = now;
            resetHistory();
        }
        refreshSettings();
    }

    private void resetHistory() {
        historySeq++;
        ytHistoryMode = false;
        historyLoading = false;
        historyLoaded = false;
        historyToken = null;
        historyError = null;
        historyItems = new ArrayList<YtExtractor.SearchItem>();
    }

    private void openYtLoginDialog() {
        CookieManager.getInstance().setAcceptCookie(true);
        final WebView loginWeb = new WebView(this);
        CookieManager.getInstance().setAcceptThirdPartyCookies(loginWeb, true);
        WebSettings ws = loginWeb.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setSupportZoom(true);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Đăng nhập tài khoản YouTube")
                .setView(loginWeb)
                .setPositiveButton("Xong", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        CookieManager.getInstance().flush();
                        updateLoginVisuals();
                        toast(YtExtractor.isLoggedIn() ? "Đã lưu phiên đăng nhập YouTube!" : "Đã đóng cửa sổ đăng nhập");
                    }
                })
                .setNeutralButton("Đăng xuất", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        CookieManager.getInstance().removeAllCookies(null);
                        CookieManager.getInstance().flush();
                        updateLoginVisuals();
                        toast("Đã xóa tài khoản YouTube");
                    }
                })
                .create();

        loginWeb.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                CookieManager.getInstance().flush();
                if (url != null && url.contains("m.youtube.com") && YtExtractor.isLoggedIn()) {
                    updateLoginVisuals();
                    toast("Đăng nhập YouTube thành công! Bấm Xong để quay lại.");
                }
            }
        });

        loginWeb.loadUrl("https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fm.youtube.com%2F");
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }

    // ---------------------------------------------------------------- tai nghe Bluetooth (MediaSession)

    private void setupMediaSession() {
        mediaSession = new MediaSession(this, "MocVideoSession");
        PlaybackService.setMediaSession(mediaSession);
        mediaSession.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        mediaSession.setCallback(new MediaSession.Callback() {
            @Override
            public boolean onMediaButtonEvent(Intent mediaButtonIntent) {
                KeyEvent ke = mediaButtonIntent.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
                if (ke != null && ke.getAction() == KeyEvent.ACTION_DOWN) {
                    int code = ke.getKeyCode();
                    if (code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || code == KeyEvent.KEYCODE_HEADSETHOOK) {
                        togglePlay();
                        return true;
                    } else if (code == KeyEvent.KEYCODE_MEDIA_PLAY) {
                        if (ready && !isPlayingNow()) togglePlay();
                        return true;
                    } else if (code == KeyEvent.KEYCODE_MEDIA_PAUSE) {
                        if (ready && isPlayingNow()) togglePlay();
                        return true;
                    } else if (code == KeyEvent.KEYCODE_MEDIA_NEXT) {
                        skipNext();
                        return true;
                    } else if (code == KeyEvent.KEYCODE_MEDIA_PREVIOUS) {
                        skipPrevious();
                        return true;
                    }
                }
                return super.onMediaButtonEvent(mediaButtonIntent);
            }

            @Override
            public void onPlay() {
                if (ready && !isPlayingNow()) togglePlay();
            }

            @Override
            public void onPause() {
                if (ready && isPlayingNow()) togglePlay();
            }

            @Override
            public void onSeekTo(long pos) {
                if (!ready) return;
                seek((int) MediaCardInfo.clamp(pos, cardDurationMs()));
                refreshMediaSession(isPlayingNow());
            }

            @Override
            public void onSkipToNext() {
                skipNext();
            }

            @Override
            public void onSkipToPrevious() {
                skipPrevious();
            }
        });
    }

    private void updateMediaSessionState(boolean isPlaying) {
        refreshMediaSession(isPlaying);
    }

    /** Thời lượng video hiện tại (ms); -1 nếu chưa biết. */
    private long cardDurationMs() {
        long live = usingYtWeb ? ytWebDurMs : (exoPlayer != null ? exoPlayer.getDuration() : -1);
        Store.Item it = currentId != null ? store.item(currentId) : null;
        return MediaCardInfo.duration(live, it != null ? it.duration : 0);
    }

    /**
     * Một nơi duy nhất cập nhật thẻ điều khiển của hệ thống: tên, nguồn, thời lượng, ảnh bìa (khi đổi),
     * rồi trạng thái đang phát hay dừng, vị trí và tốc độ (mỗi lần). Được gọi lại định kỳ lúc đang phát
     * nên thẻ lệch sẽ tự sửa.
     */
    private void refreshMediaSession(boolean isPlaying) {
        if (mediaSession == null) return;
        lastCardAt = SystemClock.elapsedRealtime();
        Store.Item it = currentId != null ? store.item(currentId) : null;
        long live = usingYtWeb ? ytWebDurMs : (exoPlayer != null ? exoPlayer.getDuration() : -1);
        MediaCardInfo card = MediaCardInfo.of(isPlaying, ready ? position() : resumeAt, live,
                it != null ? it.duration : 0, effectiveSpeed(), currentIsYoutube);
        if (currentId != null) {
            try {
                String title = titleLabel != null ? titleLabel.getText().toString() : "";
                if (title.isEmpty()) title = "Mốc Video";
                Bitmap art = cardArtFor(currentId);
                String key = currentId + "|" + title + "|" + card.durationMs + "|" + (art != null);
                if (!key.equals(cardMetaKey)) {
                    cardMetaKey = key;
                    MediaMetadata.Builder mb = new MediaMetadata.Builder()
                            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                            .putString(MediaMetadata.METADATA_KEY_ARTIST, card.source);
                    if (card.durationMs > 0) mb.putLong(MediaMetadata.METADATA_KEY_DURATION, card.durationMs);
                    if (art != null) {
                        mb.putBitmap(MediaMetadata.METADATA_KEY_ART, art);
                        mb.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art);
                        mb.putBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON, art);
                    }
                    mediaSession.setMetadata(mb.build());
                }
                PlaybackService.setArtwork(art);
            } catch (Exception ignored) {
            }
        }
        long actions = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS;
        if (card.durationMs > 0) actions |= PlaybackState.ACTION_SEEK_TO;
        PlaybackState pb = new PlaybackState.Builder()
                .setActions(actions)
                .setState(card.playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                        card.positionMs, card.speed)
                .build();
        mediaSession.setPlaybackState(pb);
    }

    /** Ảnh bìa của video đang phát để đưa lên thẻ; chưa có file ảnh thì null (và YouTube sẽ tự tải về). */
    private Bitmap cardArtFor(String id) {
        if (id.equals(cardArtId)) return cardArt;
        File file = thumbFile(id);
        if (!file.isFile()) {
            cardArt = null;
            cardArtId = null;
            askCardArt(id);
            return null;
        }
        cardArt = decodeCardArt(file);
        cardArtId = id;
        return cardArt;
    }

    private Bitmap decodeCardArt(File file) {
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), options);
            options.inSampleSize = MediaCardInfo.sampleSize(options.outWidth, options.outHeight, 512);
            options.inJustDecodeBounds = false;
            return BitmapFactory.decodeFile(file.getPath(), options);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Video YouTube mở từ danh sách có thể chưa có file ảnh: tải một lần, xong thì cập nhật thẻ. */
    private void askCardArt(String id) {
        if (!currentIsYoutube || !cardArtAsked.add(id)) return;
        fetchThumbnail(id, "https://i.ytimg.com/vi/" + id + "/hqdefault.jpg");
    }

    private void onCardArtReady(String id) {
        if (!id.equals(currentId)) return;
        cardArtId = null; // đọc lại file ảnh mới tải
        if (inBackgroundMode) bgNotify(isPlayingNow());
        else refreshMediaSession(isPlayingNow());
    }

    /** Cập nhật thẻ rồi thông báo chạy nền (có ảnh bìa); dùng thay cho gọi thẳng PlaybackService.update. */
    private void bgNotify(boolean playing) {
        refreshMediaSession(playing);
        String title = titleLabel != null ? titleLabel.getText().toString() : "";
        PlaybackService.update(this, title, playing);
    }

    // ---------------------------------------------------------------- dựng giao diện

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackground(new GlassBackground());
        root.setFocusableInTouchMode(true);
        homeScreen = buildHome();
        playerScreen = buildPlayer();
        playerScreen.setVisibility(View.GONE);
        root.addView(homeScreen, new FrameLayout.LayoutParams(-1, -1));
        root.addView(playerScreen, new FrameLayout.LayoutParams(-1, -1));
        browserScreen = new FrameLayout(this);
        browserScreen.setBackground(new GlassBackground());
        browserScreen.setClickable(true); // nuốt chạm, không cho lọt xuống trang chủ phía sau
        browserScreen.setVisibility(View.GONE);
        root.addView(browserScreen, new FrameLayout.LayoutParams(-1, -1));
        settingsScreen = buildSettings();
        settingsScreen.setVisibility(View.GONE);
        root.addView(settingsScreen, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        // Lớp phủ lọc ánh sáng xanh: nằm trên mọi màn hình, không nhận chạm nên thao tác bên dưới vẫn như cũ
        blueLightOverlay = new View(this);
        blueLightOverlay.setClickable(false);
        blueLightOverlay.setFocusable(false);
        blueLightOverlay.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        ((ViewGroup) getWindow().getDecorView()).addView(blueLightOverlay,
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        applyBlueLight();
    }

    private LinearLayout buildHome() {
        LinearLayout screen = column(this);
        screen.setPadding(dp(14), dp(14), dp(14), 0);

        // Hàng 1: Tiêu đề Mốc Video + nút bánh răng (Cài đặt, trong đó có Sao lưu và Cập nhật)
        LinearLayout titleRow = row(this);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = label(this, "Mốc Video", 22, TEXT);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        titleRow.addView(name, new LinearLayout.LayoutParams(0, -2, 1));

        FrameLayout gearBox = new FrameLayout(this);
        gearBox.addView(icon(this, R.drawable.ic_settings, PANEL, "Cài đặt", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSettings();
            }
        }), new FrameLayout.LayoutParams(dp(40), dp(40)));
        settingsGearDot = new View(this);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(ACCENT);
        dot.setStroke(dp(2), BG);
        settingsGearDot.setBackground(dot);
        settingsGearDot.setVisibility(View.GONE); // chấm tím: có bản mới
        gearBox.addView(settingsGearDot, new FrameLayout.LayoutParams(dp(13), dp(13), Gravity.TOP | Gravity.END));
        titleRow.addView(gearBox, new LinearLayout.LayoutParams(dp(40), dp(40)));
        screen.addView(titleRow);
        homeTitleRow = titleRow;

        // Thẻ nhắc bản mới: hiện khi tìm thấy bản cập nhật và ở lại cho tới khi cập nhật xong
        updateBanner = label(this, "", 14, Color.WHITE);
        updateBanner.setTypeface(Typeface.DEFAULT_BOLD);
        updateBanner.setGravity(Gravity.CENTER_VERTICAL);
        updateBanner.setPadding(dp(14), dp(10), dp(14), dp(10));
        updateBanner.setBackground(pressable(this, ACCENT, 14));
        updateBanner.setVisibility(View.GONE);
        updateBanner.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Updater.check(MainActivity.this, true, true, updateListener);
            }
        });
        LinearLayout.LayoutParams bannerParams = new LinearLayout.LayoutParams(-1, -2);
        bannerParams.topMargin = dp(10);
        screen.addView(updateBanner, bannerParams);

        // Thẻ báo tập mới của phim đang xem dở (hiện khi có)
        newEpBox = column(this);
        newEpBox.setVisibility(View.GONE);
        screen.addView(newEpBox, new LinearLayout.LayoutParams(-1, -2));

        // Hàng 2: 3 Tab chuyển đổi Facebook / YouTube / Web
        LinearLayout tabRow = row(this);
        tabRow.setGravity(Gravity.CENTER_VERTICAL);
        tabFbButton = pill(this, "Facebook", ACCENT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchTab("fb");
            }
        });
        tabFbButton.setPadding(dp(16), 0, dp(16), 0);
        tabRow.addView(tabFbButton, new LinearLayout.LayoutParams(0, dp(36), 1));

        tabYtButton = pill(this, "YouTube", PANEL, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchTab("yt");
            }
        });
        tabYtButton.setPadding(dp(16), 0, dp(16), 0);
        LinearLayout.LayoutParams ytParams = new LinearLayout.LayoutParams(0, dp(36), 1);
        ytParams.leftMargin = dp(8);
        tabRow.addView(tabYtButton, ytParams);

        tabWebButton = pill(this, "Trình duyệt", PANEL, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openBrowser();
            }
        });
        tabWebButton.setTextColor(DIM);
        tabWebButton.setPadding(dp(6), 0, dp(6), 0);
        LinearLayout.LayoutParams webParams = new LinearLayout.LayoutParams(0, dp(36), 1);
        webParams.leftMargin = dp(8);
        tabRow.addView(tabWebButton, webParams);

        LinearLayout.LayoutParams tabRowParams = new LinearLayout.LayoutParams(-1, -2);
        tabRowParams.topMargin = dp(10);
        screen.addView(tabRow, tabRowParams);

        // Hàng 3: Ô dán link theo từng tab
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
                submitInput(linkInput.getText().toString());
                return true;
            }
        });
        linkInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable e) {
                onInputChanged(e.toString());
            }
        });
        linkInput.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (!hasFocus) hideSuggestions();
                else showHistoryWhenEmpty();
            }
        });
        // Ô đã được chọn sẵn mà bấm lại (hộp đã đóng) thì hiện lại lịch sử
        linkInput.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showHistoryWhenEmpty();
            }
        });
        inputRow.addView(withClearButton(this, linkInput, false), new LinearLayout.LayoutParams(0, dp(40), 1));
        // Một nút kính lúp: ô trống thì dán link đã sao chép rồi mở, có chữ thì mở hoặc tìm
        openButton = pill(this, "", ACCENT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String typed = linkInput.getText().toString();
                if (typed.trim().isEmpty()) pasteAndOpen();
                else submitInput(typed);
            }
        });
        openButton.setMinWidth(0); // pill mặc định rộng tối thiểu 46dp, ở đây cần tròn 40dp
        openButton.setPadding(dp(9), 0, dp(9), 0);
        openButton.setContentDescription("Mở hoặc tìm");
        setOpenBusy(false);
        inputRow.addView(openButton, size(this, 40, 40, 8));
        LinearLayout.LayoutParams below = new LinearLayout.LayoutParams(-1, -2);
        below.topMargin = dp(10);
        screen.addView(inputRow, below);
        homeInputRow = inputRow;

        suggestBox = column(this);
        suggestBox.setBackground(round(this, PANEL, 14));
        suggestBox.setVisibility(View.GONE);
        LinearLayout.LayoutParams suggestParams = new LinearLayout.LayoutParams(-1, -2);
        suggestParams.topMargin = dp(6);
        screen.addView(suggestBox, suggestParams);

        libraryHeader = label(this, "Video Facebook đã xem", 13, DIM);
        libraryHeader.setPadding(dp(2), dp(16), 0, 0);
        screen.addView(libraryHeader);

        // Danh sách thư viện: vuốt ngang để đổi qua lại giữa tab Facebook và YouTube (cuộn dọc vẫn như thường)
        final GestureDetector tabSwipeDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent down, MotionEvent up, float vx, float vy) {
                if (down == null || up == null) return false;
                int dir = TabSwipe.direction(up.getX() - down.getX(), up.getY() - down.getY(), vx,
                        getResources().getDisplayMetrics().density);
                if (dir == 0) return false;
                swipeToTab(dir);
                return true;
            }
        });
        ScrollView scroll = new ScrollView(this) {
            private float downX, downY;

            @Override
            public boolean dispatchTouchEvent(MotionEvent ev) {
                tabSwipeDetector.onTouchEvent(ev);
                return super.dispatchTouchEvent(ev);
            }

            /** Ngón đã đi ngang rõ rệt thì giành cử chỉ khỏi thẻ video, để thả tay không bị tính là bấm vào thẻ. */
            @Override
            public boolean onInterceptTouchEvent(MotionEvent ev) {
                if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    downX = ev.getX();
                    downY = ev.getY();
                } else if (ev.getActionMasked() == MotionEvent.ACTION_MOVE) {
                    float dx = Math.abs(ev.getX() - downX);
                    float dy = Math.abs(ev.getY() - downY);
                    if (dx > MainActivity.this.touchSlop && dx > dy * 1.5f) return true;
                }
                return super.onInterceptTouchEvent(ev);
            }
        };
        libraryBox = column(this);
        libraryBox.setPadding(0, 0, 0, dp(16));
        scroll.addView(libraryBox);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        libraryScroll = scroll;
        updateTabVisuals();
        updateBgPlayVisuals();
        updateLoginVisuals();
        return screen;
    }

    private boolean tabSwiping;

    /** Vuốt ngang trên danh sách: dir +1 sang tab bên phải, -1 sang tab bên trái; danh sách trượt ra rồi tab mới trượt vào. */
    private void swipeToTab(final int dir) {
        final String target = TabSwipe.target(activeTab, dir);
        if (target == null || tabSwiping || libraryScroll == null || browserOpen()) return;
        tabSwiping = true;
        handler.postDelayed(new Runnable() { // phòng hiệu ứng bị hủy giữa chừng (app tạm dừng) làm kẹt cờ
            @Override
            public void run() {
                tabSwiping = false;
            }
        }, 500);
        hideKeyboard();
        final View list = libraryScroll;
        final float shift = dp(48);
        list.animate().translationX(-dir * shift).alpha(0f).setDuration(90).withEndAction(new Runnable() {
            @Override
            public void run() {
                switchTab(target);
                list.setTranslationX(dir * shift);
                list.animate().translationX(0f).alpha(1f).setDuration(110).withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        tabSwiping = false;
                    }
                }).start();
            }
        }).start();
    }

    private void switchTab(String platform) {
        if (activeTab.equals(platform)) return;
        activeTab = platform;
        updateTabVisuals();
        refreshLibrary();
    }

    // ---------------------------------------------------------------- trình duyệt (toàn màn hình, phủ lên trang chủ)

    private boolean browserOpen() {
        return browserScreen != null && browserScreen.getVisibility() == View.VISIBLE;
    }

    /** Mở trình duyệt toàn màn hình. Trang chủ Mốc Video (Facebook, YouTube, thư viện) vẫn nguyên phía dưới. */
    private void openBrowser() {
        if (browserOpen()) return;
        hideKeyboard();
        hideSuggestions();
        if (webTab == null) {
            webTab = new WebTab(this, new WebTab.Host() {
                @Override
                public void exitBrowser() {
                    closeBrowser();
                }
            });
            browserScreen.addView(webTab, new FrameLayout.LayoutParams(-1, -1));
        }
        browserScreen.setVisibility(View.VISIBLE);
        webTab.onTabVisible(true);
    }

    /** Về trang chủ Mốc Video như cũ. Tab trình duyệt vẫn giữ trong bộ nhớ; video đang phát được dừng, tab có khóa thì khóa lại. */
    private void closeBrowser() {
        if (!browserOpen()) return;
        if (webTab != null) webTab.onTabVisible(false);
        browserScreen.setVisibility(View.GONE);
        hideSettings();
        hideKeyboard();
    }

    private void updateTabVisuals() {
        boolean isYt = "yt".equals(activeTab);
        boolean isFb = !isYt;
        if (tabFbButton != null && tabYtButton != null) {
            tabFbButton.setBackground(pressable(this, isFb ? ACCENT : PANEL, 18));
            tabFbButton.setTextColor(isFb ? Color.WHITE : DIM);
            tabYtButton.setBackground(pressable(this, isYt ? 0xFFD93025 : PANEL, 18));
            tabYtButton.setTextColor(isYt ? Color.WHITE : DIM);
        }
        updateUpdateUi(true);
        if (linkInput != null) {
            linkInput.setHint(isYt ? "Dán link YouTube hoặc gõ từ khóa để tìm" : "Dán link Facebook (watch, reel, video)");
        }
        if (!isYt) hideSuggestions();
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
        sleepButton = pill(this, "Hẹn giờ", PANEL, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askSleep();
            }
        });
        sleepButton.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_moon, 0, 0, 0);
        sleepButton.setPadding(dp(10), 0, dp(12), 0);
        topBar.addView(sleepButton, size(this, -2, 36, 8));
        // Đã có "tự dừng khi ngủ quên" nên ẩn nút hẹn giờ thủ công. Phần code hẹn giờ vẫn giữ nguyên bên dưới.
        sleepButton.setVisibility(View.GONE);
        screen.addView(topBar);

        stage = new FrameLayout(this);
        stage.setBackgroundColor(Color.BLACK);

        videoSurface = new SurfaceView(this);
        stage.addView(videoSurface, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        if (exoPlayer != null) {
            exoPlayer.setVideoSurfaceView(videoSurface);
        }

        // Trình phát YouTube nhân Chromium sạch gọn
        ytWebPlayer = createYtWebPlayer();
        ytWebPlayer.setVisibility(View.GONE);
        stage.addView(ytWebPlayer, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));

        // Lớp phủ bắt cử chỉ chạm/vuốt trên khung video
        touchShield = new View(this);
        touchShield.setBackgroundColor(Color.TRANSPARENT);
        stage.addView(touchShield, new FrameLayout.LayoutParams(-1, -1));

        // Chữ và nút phủ trên video gom vào một lớp, để ẩn một lần khi thu nhỏ thành khung nổi
        overlayLayer = new FrameLayout(this);
        stage.addView(overlayLayer, new FrameLayout.LayoutParams(-1, -1));

        // Tên phim ở góc trên khi xem toàn màn hình, nền mờ dần như YouTube; hiện và ẩn cùng hàng điều khiển
        stageTopBar = row(this);
        stageTopBar.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xB3000000, 0x00000000}));
        stageTopBar.setPadding(dp(16), dp(10), dp(72), dp(26));
        stageTopBar.setVisibility(View.GONE);
        stageTitle = label(this, "", 16, Color.WHITE);
        stageTitle.setTypeface(Typeface.DEFAULT_BOLD);
        stageTitle.setSingleLine(true);
        stageTitle.setEllipsize(TextUtils.TruncateAt.END);
        stageTitle.setShadowLayer(dp(3), 0, 1, 0xCC000000);
        stageTopBar.addView(stageTitle, new LinearLayout.LayoutParams(0, -2, 1));
        // Nút ? mở lại hướng dẫn cử chỉ; chỉ có khi xem toàn màn hình (xoay ngang), cạnh công tắc tự phát tiếp
        TextView stageGuide = pill(this, "?", 0x44000000, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showGestureGuide();
            }
        });
        stageGuide.setContentDescription("Hướng dẫn cử chỉ");
        stageGuide.setTextColor(Color.WHITE);
        stageGuide.setTypeface(Typeface.DEFAULT_BOLD);
        stageGuide.setMinWidth(dp(36));
        stageGuide.setPadding(0, 0, 0, 0);
        stageTopBar.addView(stageGuide, size(this, 36, 36, 8));
        overlayLayer.addView(stageTopBar, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        hudLabel = label(this, "", 14, Color.WHITE);
        hudLabel.setTypeface(Typeface.DEFAULT_BOLD);
        hudLabel.setBackground(round(this, 0xaa000000, 16));
        hudLabel.setPadding(dp(14), dp(8), dp(14), dp(8));
        hudLabel.setVisibility(View.GONE);
        FrameLayout.LayoutParams hudParams = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        hudParams.topMargin = dp(16);
        overlayLayer.addView(hudLabel, hudParams);

        centerOverlay = row(this);
        centerOverlay.setGravity(Gravity.CENTER);
        centerOverlay.setVisibility(View.GONE);

        centerPlayButton = icon(this, R.drawable.ic_play, 0x88000000, "Phát hoặc tạm dừng", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePlay();
            }
        });
        centerPlayButton.setBackground(pressable(this, 0x88000000, 32));
        centerOverlay.addView(centerPlayButton, new LinearLayout.LayoutParams(dp(64), dp(64)));

        overlayLayer.addView(centerOverlay, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));

        // Số giây vừa tua khi bấm đúp, hiện ở bên vừa bấm
        seekHint = label(this, "", 15, Color.WHITE);
        seekHint.setTypeface(Typeface.DEFAULT_BOLD);
        seekHint.setBackground(round(this, 0x99000000, 22));
        seekHint.setPadding(dp(16), dp(9), dp(16), dp(9));
        seekHint.setVisibility(View.GONE);
        overlayLayer.addView(seekHint, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_VERTICAL | Gravity.LEFT));

        // Vòng quay đệm: cùng cỡ và cùng chỗ với nút ▶/⏸ giữa (nút đó tạm ẩn khi vòng hiện)
        bufferSpinner = new FrameLayout(this);
        bufferSpinner.setBackground(round(this, 0x88000000, 32));
        bufferSpinner.setVisibility(View.GONE);
        ProgressBar wheel = new ProgressBar(this);
        wheel.setIndeterminate(true);
        wheel.setIndeterminateTintList(ColorStateList.valueOf(Color.WHITE));
        bufferSpinner.addView(wheel, new FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER));
        stage.addView(bufferSpinner, new FrameLayout.LayoutParams(dp(64), dp(64), Gravity.CENTER));
        bufferInfo = label(this, "", 12, Color.WHITE);
        bufferInfo.setBackground(round(this, 0x88000000, 10));
        bufferInfo.setPadding(dp(10), dp(4), dp(10), dp(4));
        bufferInfo.setVisibility(View.GONE);
        overlayLayer.addView(bufferInfo, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL));

        // Công tắc tự phát video tiếp theo, ở góc trên bên phải như YouTube; hiện cùng các nút điều khiển
        autoNextSwitch = new AutoNextSwitch(this);
        autoNextSwitch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleAutoNext();
            }
        });
        autoNextSwitch.setVisibility(View.GONE);
        FrameLayout.LayoutParams autoNextParams = new FrameLayout.LayoutParams(dp(58), dp(40), Gravity.TOP | Gravity.RIGHT);
        autoNextParams.topMargin = dp(2);
        autoNextParams.rightMargin = dp(5);
        overlayLayer.addView(autoNextSwitch, autoNextParams);
        updateAutoNextButton();

        // Nút "Danh sách tập" ở góc dưới bên phải, chỉ hiện khi xem toàn màn hình, cùng nhịp với các nút điều khiển
        episodesButton = pill(this, "Danh sách tập", 0x88000000, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openEpisodes();
            }
        });
        episodesButton.setTextSize(13);
        episodesButton.setTextColor(Color.WHITE);
        episodesButton.setPadding(dp(14), 0, dp(14), 0);
        episodesButton.setVisibility(View.GONE);
        FrameLayout.LayoutParams episodesButtonParams = new FrameLayout.LayoutParams(-2, dp(34), Gravity.BOTTOM | Gravity.RIGHT);
        episodesButtonParams.bottomMargin = dp(8);
        episodesButtonParams.rightMargin = dp(8);
        overlayLayer.addView(episodesButton, episodesButtonParams);

        // Nút ˅ ở góc trên trái (như YouTube): bấm để thu nhỏ video thành khung nổi
        miniChevron = icon(this, R.drawable.ic_minimize, 0x66000000, "Thu nhỏ video", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                enterMini();
            }
        });
        miniChevron.setVisibility(View.GONE);
        FrameLayout.LayoutParams chevronParams = new FrameLayout.LayoutParams(dp(36), dp(36), Gravity.TOP | Gravity.LEFT);
        chevronParams.topMargin = dp(6);
        chevronParams.leftMargin = dp(6);
        overlayLayer.addView(miniChevron, chevronParams);

        // Lớp nút của khung nhỏ: tạm dừng/phát ở góc dưới trái, đóng ở góc trên phải; chạm chỗ khác thì phóng to
        miniLayer = new FrameLayout(this);
        miniLayer.setVisibility(View.GONE);
        miniPlayButton = icon(this, R.drawable.ic_play, 0x99000000, "Phát hoặc tạm dừng", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePlay();
            }
        });
        FrameLayout.LayoutParams miniPlayParams = new FrameLayout.LayoutParams(dp(32), dp(32), Gravity.BOTTOM | Gravity.LEFT);
        miniPlayParams.leftMargin = dp(6);
        miniPlayParams.bottomMargin = dp(6);
        miniLayer.addView(miniPlayButton, miniPlayParams);
        ImageView miniClose = icon(this, R.drawable.ic_mini_close, 0x99000000, "Đóng video", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showHome();
            }
        });
        FrameLayout.LayoutParams miniCloseParams = new FrameLayout.LayoutParams(dp(28), dp(28), Gravity.TOP | Gravity.RIGHT);
        miniCloseParams.topMargin = dp(6);
        miniCloseParams.rightMargin = dp(6);
        miniLayer.addView(miniClose, miniCloseParams);
        stage.addView(miniLayer, new FrameLayout.LayoutParams(-1, -1));
        buildIdleBanner();

        buildEpisodesPanel();

        setupStageTouch();
        stage.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                if (fullscreen) applyControlsInsets(); // xoay màn hình: tai thỏ đổi bên
            }
        });
        screen.addView(stage, new LinearLayout.LayoutParams(-1, dp(220)));

        controls = buildControls();
        screen.addView(controls);

        detailScroll = new ScrollView(this);
        LinearLayout details = column(this);
        details.setPadding(dp(12), dp(6), dp(12), dp(16));

        LinearLayout actionRow = row(this);
        actionRow.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable gap = new GradientDrawable(); // khoảng cách 8dp giữa các nút đang hiện
        gap.setSize(dp(8), 1);
        actionRow.setDividerDrawable(gap);
        actionRow.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
        downloadButton = pill(this, "Tải về chất lượng cao", PANEL, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                download();
            }
        });
        downloadButton.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_download, 0, 0, 0);
        actionRow.addView(downloadButton, size(this, -2, 38, 0));

        details.addView(actionRow);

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

        // Tiêu đề danh sách phần tiếp theo, nút "Quét lại" nằm ngay cạnh
        LinearLayout relatedRow = row(this);
        relatedRow.setPadding(0, dp(18), 0, dp(4));
        relatedHeader = label(this, "", 13, DIM);
        relatedHeader.setPadding(dp(2), 0, dp(8), 0);
        relatedRow.addView(relatedHeader, new LinearLayout.LayoutParams(0, -2, 1));
        rescanButton = pill(this, "⟳ Quét lại", PANEL, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                rescanRelated();
            }
        });
        rescanButton.setTextSize(12);
        rescanButton.setPadding(dp(12), 0, dp(12), 0);
        rescanButton.setContentDescription("Quét lại các phần tiếp theo, tìm kỹ hơn");
        relatedRow.addView(rescanButton, size(this, -2, 32, 0));
        details.addView(relatedRow);
        relatedHint = label(this, "", 12, MARK);
        relatedHint.setPadding(dp(2), 0, 0, dp(4));
        relatedHint.setVisibility(View.GONE);
        details.addView(relatedHint);
        relatedTools = column(this);
        relatedTools.setVisibility(View.GONE);
        details.addView(relatedTools);
        relatedBox = column(this);
        details.addView(relatedBox);

        detailScroll.addView(details);
        screen.addView(detailScroll, new LinearLayout.LayoutParams(-1, 0, 1));
        return screen;
    }

    // ---------------------------------------------------------------- trình phát YouTube WebView sạch gọn

    private WebView createYtWebPlayer() {
        // Khi chạy nền vẫn báo là đang hiển thị, để Chromium không tự dừng video rồi phải bấm phát lại.
        WebView wv = new WebView(this) {
            @Override
            protected void onWindowVisibilityChanged(int visibility) {
                super.onWindowVisibilityChanged(inBackgroundMode ? View.VISIBLE : visibility);
            }
        };
        wv.setBackgroundColor(Color.BLACK);
        wv.setVerticalScrollBarEnabled(false);
        wv.setHorizontalScrollBarEnabled(false);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true);
        WebSettings ws = wv.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setUseWideViewPort(true);
        ws.setLoadWithOverviewMode(true);

        wv.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage cm) {
                return true;
            }
        });

        wv.setWebViewClient(new WebViewClient() {
            /** Chỉ ghi nhật ký (lưu file ngay) rồi giữ nguyên cách cũ: không xử lý nên hệ thống tắt app theo. */
            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                try {
                    anomLog(ProcessDiag.renderGoneLine(detail.didCrash(), detail.rendererPriorityAtExit(), inBackgroundMode));
                } catch (RuntimeException ignored) {
                }
                return false;
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                try {
                    String u = request.getUrl().toString();
                    if (YtExtractor.isAdRequest(u)) {
                        adCount.add(u); // chỉ đếm theo loại, không lưu đường dẫn
                        return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
                    }
                } catch (Exception ignored) {
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                if (usingYtWeb) {
                    if (url != null && url.contains("/watch")) {
                        openTimer.mark(OpenTimer.PAGE_START, SystemClock.elapsedRealtime());
                        Uri pageUri = Uri.parse(url);
                        String startAt = pageUri.getQueryParameter("t");
                        adCount.reset();
                        adEpisode = false;
                        pauseBlockLog.reset();
                        cueTracker.reset();
                        returnResume.reset();
                        bgStopReset();
                        anomLog("Trang YouTube bắt đầu tải: video " + pageUri.getQueryParameter("v")
                                + (startAt == null ? "" : ", link có mốc bắt đầu t=" + startAt) + " | app đang nhớ vị trí "
                                + PlaybackWatch.clock(Math.max(0, ytWebPosMs)));
                    }
                    if (ytCutActive() && ytCutHandler == null && url != null && url.contains("youtube.com")) {
                        view.evaluateJavascript(YtAdCut.JS, null); // WebView cũ: nạp muộn, chạy lại nhiều lần vẫn chỉ cài một lần
                    }
                    injectYtBgSpoofJs();
                    injectYtCleanPlayerJs();
                }
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                if (usingYtWeb && url != null && url.contains("/watch")) {
                    openTimer.mark(OpenTimer.PAGE_DONE, SystemClock.elapsedRealtime());
                    if (Updater.isDemoBuild(MainActivity.this)) {
                        // chờ trình phát của trang khởi tạo xong rồi mới đọc dữ liệu quảng cáo
                        handler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                probeAdData("2,5 s sau khi trang tải xong", true);
                            }
                        }, 2500);
                    }
                }
                if (usingYtWeb && url != null && url.contains("youtube.com")) {
                    injectYtBgSpoofJs();
                    injectYtCleanPlayerJs();
                }
            }
        });
        installYtCut(wv);
        return wv;
    }

    /**
     * Phần đuôi của dòng nhật ký chẩn đoán: trạng thái trang YouTube (do JS báo) cộng trạng thái phía app,
     * để biết lúc bị dừng thì app ở trước hay nền, khung YouTube hiện hay ẩn, và chốt cuối video đang bật hay tắt.
     */
    private String diagState(String pageState) {
        StringBuilder sb = new StringBuilder();
        if (!pageState.isEmpty()) sb.append(" | trang: ").append(pageState);
        sb.append(" | app: ").append(resumed ? "ở trước" : "ở nền");
        if (ytWebPlayer != null) {
            sb.append(", khung YT ").append(ytWebPlayer.getVisibility() == View.VISIBLE ? "hiện " : "ẩn ")
                    .append(ytWebPlayer.getWidth()).append("x").append(ytWebPlayer.getHeight());
        }
        sb.append(", chốt cuối video ").append(wantEndGuard() ? "bật" : "tắt");
        sb.append(", người dùng dừng ").append(ytWebUserPaused ? "có" : "không");
        return sb.toString();
    }

    /**
     * Cờ chặn lệnh dừng của trang YouTube (xem {@link #JS_PAUSE_HOOK}): người dùng đang dừng thì 0, đang phát thì 1.
     * Mọi lệnh app gửi vào trang đều mang cờ này đi cùng để cờ đổi cùng lúc với lệnh phát hoặc dừng. Nếu chờ
     * vòng thăm dò (0,5 giây) mới cập nhật, lần bấm phát đầu sẽ bị lệnh dừng kế tiếp của YouTube lọt qua.
     * Khi đang phát còn xóa hạn "app vừa ra lệnh dừng" (window.__mocAP, 2,5 giây) của lần bấm dừng liền trước,
     * kẻo bấm dừng rồi phát nhanh thì lệnh dừng của YouTube vẫn lọt qua trong khoảng hạn đó. Lệnh dừng của app
     * (đặt lại hạn ngay sau cờ này) vẫn đi qua bình thường.
     */
    static String blockFlagJs(boolean userPaused) {
        return userPaused ? "window.__mocBlock=0;" : "window.__mocBlock=1;window.__mocAP=0;";
    }

    private void evalYtJs(String js) {
        if (js.contains("pause()")) {
            lastAppPauseAt = SystemClock.elapsedRealtime(); // để bản thử biết lệnh dừng này do app gửi
            js = "window.__mocAP=Date.now()+2500;" + js; // cho phép lệnh dừng này đi qua móc chặn pause của trang
        }
        js = blockFlagJs(ytWebUserPaused) + js;
        if (ytWebPlayer != null) {
            ytWebPlayer.evaluateJavascript(js, null);
        }
    }

    /** Vô hiệu hóa visibilitychange để trang m.youtube.com không tự dừng khi thoát màn hình chính. */
    private void injectYtBgSpoofJs() {
        String js = "(function(){"
                + "if (window.__mvBgHooked) return; window.__mvBgHooked = true;"
                + "try {"
                + "  Object.defineProperty(document, 'hidden', { get: function(){ return false; }, configurable: true });"
                + "  Object.defineProperty(document, 'visibilityState', { get: function(){ return 'visible'; }, configurable: true });"
                + "  Object.defineProperty(document, 'webkitHidden', { get: function(){ return false; }, configurable: true });"
                + "  Object.defineProperty(document, 'webkitVisibilityState', { get: function(){ return 'visible'; }, configurable: true });"
                + "} catch(e) {}"
                + "var stopEv = function(e){ e.stopImmediatePropagation(); };"
                + "document.addEventListener('visibilitychange', stopEv, true);"
                + "document.addEventListener('webkitvisibilitychange', stopEv, true);"
                + "window.addEventListener('pagehide', stopEv, true);"
                + "window.addEventListener('blur', stopEv, true);"
                + "})();";
        evalYtJs(js);
    }

    /** Xóa sạch logo YouTube, nút Mở ứng dụng, nút loa trắng, tiêu đề web; chỉ giữ khung video đen gọn gàng. */
    private void injectYtCleanPlayerJs() {
        String fitMode = (fullscreen && cropToFill) ? "cover" : "contain";
        String js = "(function(){"
                + "var css = 'html,body{background:#000!important;overflow:hidden!important;margin:0!important;padding:0!important;width:100vw!important;height:100vh!important;} "
                + "ytm-mobile-topbar-renderer,header,.mobile-topbar-header,#header-bar,ytm-pivot-bar-renderer,"
                + "ytm-watch-metadata,ytm-slim-video-metadata-section-renderer,ytm-item-section-renderer,"
                + "ytm-single-column-watch-next-results-renderer,.related-chips-slot-wrapper,.watch-below-the-player,"
                + ".ytp-chrome-top,.ytp-chrome-bottom,.ytp-gradient-top,.ytp-gradient-bottom,.ytp-pause-overlay,"
                + ".player-controls-content,.player-controls-top,.player-controls-bottom,.player-controls-middle,"
                + ".ytp-unmute,.ytp-unmute-inner,.ytp-unmute-icon,.ytp-unmute-text,.ytp-bezel,.ytp-bezel-text-wrapper,"
                + ".ytp-watermark,.ytp-title,.ytp-title-channel,.ytp-large-play-button,.ytp-cued-thumbnail-overlay,"
                + ".ytm-bottom-sheet-renderer,.ytp-ad-overlay-container,.ytp-spinner{display:none!important;opacity:0!important;visibility:hidden!important;pointer-events:none!important;} "
                + "#player-container-id,#player,.html5-video-player,.html5-video-container{"
                + "position:fixed!important;inset:0!important;top:0!important;left:0!important;right:0!important;bottom:0!important;"
                + "width:100vw!important;height:100vh!important;max-width:100vw!important;max-height:100vh!important;"
                + "margin:0!important;padding:0!important;z-index:99999!important;background:#000!important;} "
                + "video{position:fixed!important;inset:0!important;top:0!important;left:0!important;"
                + "width:100vw!important;height:100vh!important;max-width:100vw!important;max-height:100vh!important;"
                + "object-fit:" + fitMode + "!important;background:#000!important;}';"
                + "var st = document.getElementById('mocvideo-yt-style');"
                + "if (!st) {"
                + "  st = document.createElement('style');"
                + "  st.id = 'mocvideo-yt-style';"
                + "  (document.head || document.documentElement).appendChild(st);"
                + "}"
                + "if (st.textContent !== css) st.textContent = css;"
                + "var unmute = document.querySelector('.ytp-unmute,button[aria-label*=\"Bật tiếng\"],button[aria-label*=\"Unmute\"]');"
                + "if (unmute) { try { unmute.click(); } catch(e){} }"
                + "var v = document.querySelector('video');"
                + "if (v) { v.muted = false; v.volume = 1.0; }"
                + "window.scrollTo(0,0);"
                + "})();";
        evalYtJs(js);
    }

    /**
     * Gài một lần trong trang YouTube: móc vào pause() của video.
     * - Đếm số lần video bị dừng và nhớ sáu dòng đầu của dấu vết gọi (cho thông báo chẩn đoán của bản thử).
     * - Khi app đặt window.__mocBlock = 1 (người dùng không chủ động dừng) thì BỎ QUA lệnh pause do chính trang gọi
     *   (YouTube hay tự dừng), trừ khi: app vừa ra lệnh dừng (window.__mocAP còn hạn), chính chốt dừng cuối video
     *   vừa ra lệnh (window.__mocGP còn hạn; chỉ cờ __mocSleepEnd bật thì KHÔNG đủ), đang quảng cáo, hoặc video
     *   đã hết hay còn dưới 1,5 giây.
     * Số lệnh bị chặn nằm ở window.__mocBK, dấu vết (6 dòng, đã rút gọn đường dẫn) ở __mocBJ, nội dung hộp thoại
     * đang hiện ở __mocBD, trạng thái trang lúc đó ở __mocBS. Lệnh dừng được cho qua ghi "lý do: dấu vết" ở __mocPS.
     */
    static final String JS_PAUSE_HOOK =
            "if(!window.__mocPH){window.__mocPH=1;window.__mocPC=0;window.__mocBK=0;var op=HTMLMediaElement.prototype.pause;"
            + "var dlg=function(){try{var d=document.querySelector('yt-confirm-dialog-renderer,ytm-confirm-dialog-renderer,"
            + "tp-yt-paper-dialog,[role=\"dialog\"],[aria-modal=\"true\"]');"
            + "return d?String(d.innerText||d.textContent||'').replace(/\\s+/g,' ').trim().slice(0,100):'';}catch(e){return '';}};"
            // Rút một dòng dấu vết: bỏ chữ "at" và đường dẫn dài, chỉ giữ tên hàm và tên tệp:dòng:cột
            + "var sf=function(l){return String(l).replace(/^\\s*at\\s+/,'')"
            + ".replace(/https?:\\/\\/[^\\/\\s)]+[^\\s)]*\\/([^\\/\\s)]*)/g,'$1').slice(0,80);};"
            // Trạng thái trang lúc bị dừng: giá trị gốc của hidden/visibilityState (app đã giả lập nên phải lấy từ nguyên mẫu)
            + "var ns=function(){try{var g=function(k){var d=Object.getOwnPropertyDescriptor(Document.prototype,k);"
            + "return d&&d.get?d.get.call(document):'?';};"
            + "var p=document.getElementById('movie_player');var v=document.querySelector('video');"
            + "var r=v?v.getBoundingClientRect():{width:0,height:0};"
            + "return 'vs='+g('visibilityState')+' focus='+(document.hasFocus()?1:0)+' win='+innerWidth+'x'+innerHeight"
            + "+' vid='+Math.round(r.width)+'x'+Math.round(r.height)+' yt='+((p&&p.getPlayerState)?p.getPlayerState():'?');"
            + "}catch(e){return '';}};"
            + "HTMLMediaElement.prototype.pause=function(){try{var now=Date.now();"
            + "var st=String((new Error()).stack||'').split('\\n').slice(2,8).map(sf).join(' < ').slice(0,500);"
            + "var m=this;var why=!window.__mocBlock?'cờ chặn tắt':now<(window.__mocAP||0)?'app ra lệnh'"
            + ":now<(window.__mocGP||0)?'chốt cuối video'"
            + ":(m.ended||(m.duration&&isFinite(m.duration)&&m.currentTime>=m.duration-1.5))?'hết video'"
            + ":document.querySelector('.ad-showing')?'quảng cáo':'';"
            + "if(!why){window.__mocBK++;window.__mocBJ=st;window.__mocBD=dlg();window.__mocBS=ns();return;}"
            + "window.__mocPAt=now;window.__mocPS=why+': '+st;window.__mocBS=ns();}catch(e){}"
            + "return op.apply(this,arguments);};"
            + "document.addEventListener('pause',function(){window.__mocPC++;"
            + "window.__mocPJ=(Date.now()-(window.__mocPAt||0)<1500)?(window.__mocPS||'js'):'';},true);}";

    /**
     * Hộp thoại "Video đã tạm dừng. Tiếp tục xem?" của YouTube: nếu thấy thì tự bấm nút đồng ý (tìm theo chữ trong
     * hộp thoại, vì cấu trúc trang YouTube di động thay đổi). Tối đa một lần mỗi 3 giây; số lần ở window.__mocCF.
     */
    static final String JS_CONFIRM_CONTINUE =
            "try{var __re=/(tiếp tục xem|continue watching|still watching|vẫn đang xem|còn đang xem)/i;"
            + "if(!window.__mocCF)window.__mocCF=0;"
            + "if(Date.now()-(window.__mocCFAt||0)>3000){"
            + "var __ds=document.querySelectorAll('yt-confirm-dialog-renderer,ytm-confirm-dialog-renderer,tp-yt-paper-dialog,"
            + "[role=\"dialog\"],[aria-modal=\"true\"]');"
            + "for(var __i=0;__i<__ds.length;__i++){var __d=__ds[__i];var __t=String(__d.innerText||__d.textContent||'');"
            + "if(!__re.test(__t))continue;"
            + "var __p=__d.querySelector('#confirm-button button')||__d.querySelector('#confirm-button');var __done=0;"
            + "var __bs=__p?[__p]:__d.querySelectorAll('button,[role=\"button\"]');"
            + "for(var __j=0;__j<__bs.length&&!__done;__j++){var __b=__bs[__j];"
            + "var __x=String(__b.innerText||__b.textContent||__b.getAttribute('aria-label')||'').replace(/\\s+/g,' ').trim();"
            + "if(__b===__p||/^(có|yes|tiếp tục|continue|ok|đồng ý)$/i.test(__x)){"
            + "__b.click();window.__mocCF++;window.__mocCFAt=Date.now();window.__mocCT=__t.replace(/\\s+/g,' ').trim().slice(0,80);"
            + "var __v=document.querySelector('video');if(__v&&__v.paused&&!document.querySelector('.ad-showing')){try{__v.play();}catch(e){}}"
            + "__done=1;}}"
            + "if(__done)break;}}}catch(e){}";

    /** Đoạn JS đặt biến id = mã video mà trang đang mở. */
    private static final String JS_PAGE_VIDEO_ID =
            "var m=location.href.match(/(?:[?&]v=|\\/shorts\\/|\\/live\\/)([A-Za-z0-9_-]{11})/);var id=m?m[1]:'';";

    /**
     * Gài sẵn trong trang YouTube: gần hết video thì dừng, để YouTube không kịp tự phát video kế tiếp
     * (Shorts lặp vòng cũng dừng được). Bỏ qua khi đang chiếu quảng cáo.
     */
    private static final String JS_SLEEP_GUARD =
            "window.__mocSleepEnd=1;if(!window.__mocSleepHook){window.__mocSleepHook=1;"
            + "document.addEventListener('timeupdate',function(e){var t=e.target;"
            + "if(window.__mocSleepEnd&&t&&!t.paused&&t.duration&&isFinite(t.duration)&&t.duration-t.currentTime<0.4+0.5*(t.playbackRate||1)"
            + "&&!document.querySelector('.ad-showing')){window.__mocGP=Date.now()+300;t.pause();}},true);"
            + "document.addEventListener('ended',function(e){"
            + "if(window.__mocSleepEnd&&e.target.pause&&!document.querySelector('.ad-showing'))"
            + "{window.__mocGP=Date.now()+300;e.target.pause();}},true);}";

    private void startYtWebPlayback(String videoId) {
        long openNow = SystemClock.elapsedRealtime();
        abandonOpenTimer(); // lần mở trước chưa kịp phát thì ghi là bỏ dở
        openTimer.begin(openNow, !ytOpenedSinceLaunch, warmNote(openNow));
        ytOpenedSinceLaunch = true;
        usingYtWeb = true;
        // Lần trước đã xem gần hết thì xem lại từ đầu
        Store.Item saved = store.item(currentId);
        if (saved != null && saved.duration > 0 && resumeAt > saved.duration - 5000) resumeAt = 0;
        ytWebPosMs = resumeAt;
        ytWebDurMs = 0;
        ytWebPlaying = false;
        ytWebUserPaused = false;
        openLog(adTimeline.abandon(SystemClock.elapsedRealtime(), java.util.TimeZone.getDefault())); // video trước còn dở quảng cáo
        posGuard.reset();
        watch.reset();
        adResume.reset();
        adLabelShown = false;
        ytWebSeekApplied = false;
        ytPauseSeen = 0;
        pauseBlockLog.reset();
        cueTracker.reset();
        returnResume.reset();
        bgStopReset();
        ytConfirmSeen = 0;
        ytSelectedQuality = "auto";
        bgLowApplied = false; // trang mới tải lại, chất lượng về mặc định

        if (exoPlayer != null) {
            exoPlayer.stop();
            exoPlayer.clearMediaItems();
        }
        videoSurface.setVisibility(View.GONE);
        ytWebPlayer.setVisibility(View.VISIBLE);
        ytWebPlayer.onResume();
        ytWebPlayer.resumeTimers();

        updateQualityBadge("Tự động");
        updateBgPlayVisuals();
        sourceLabel.setTextColor(DIM);
        sourceLabel.setText("Đang mở video YouTube…");

        // t= cho YouTube tải thẳng đoạn đang xem dở, không phải tải từ đầu rồi mới tua
        ytWebPlayer.loadUrl("https://m.youtube.com/watch?v=" + videoId + "&hl=vi"
                + (resumeAt > 1500 ? "&t=" + (resumeAt / 1000) + "s" : ""));
        showLoading(true);
    }

    private String ytPlayingLabel() {
        return "Đang phát YouTube (" + (YtExtractor.isLoggedIn() ? "đã đăng nhập" : "chế độ chuẩn") + ")";
    }

    private void pollYtWebState() {
        if (!usingYtWeb || ytWebPlayer == null) return;
        openLog(openTimer.timeoutReport(SystemClock.elapsedRealtime(), 20000));
        injectYtBgSpoofJs();
        injectYtCleanPlayerJs();

        String js = "(function(){"
                + "try {"
                + "  var skip = document.querySelector('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-skip-ad-button');"
                + "  var hadSkip = skip ? 1 : 0;"
                + "  if (skip) skip.click();"
                + "  var ad = document.querySelector('.ad-showing');"
                + "  var v = document.querySelector('video');"
                + "  if (!v) return '';"
                + "  " + JS_PAUSE_HOOK
                + "  window.__mocBlock = " + (ytWebUserPaused ? 0 : 1) + ";"
                + "  " + JS_CONFIRM_CONTINUE
                + "  " + endGuardJs()
                // Đang là video quảng cáo thì chỉ báo (và đã bấm nút Bỏ qua nếu có), KHÔNG tua video quảng cáo: tua nó tới
                // cuối làm trang kéo video chính về vị trí sai. Cờ quảng cáo còn sót mà video đã là video chính
                // (thời lượng khớp với thời lượng đã biết) thì coi là video chính.
                + "  var mainDur = " + Math.max(0, ytWebDurMs) + ";"
                + "  var isMain = mainDur > 0 && v.duration && isFinite(v.duration) && Math.abs(v.duration * 1000 - mainDur) < 1500;"
                + "  if (ad && !isMain && v.duration && isFinite(v.duration)) { return JSON.stringify({ad:1, adDur:Math.round(v.duration * 1000), adCur:Math.round((v.currentTime || 0) * 1000), sk:hadSkip}); }"
                + "  var playBtn = document.querySelector('.ytp-large-play-button,button[aria-label*=\"Phát\"],button[aria-label*=\"Play\"]');"
                + "  if (v.paused && playBtn && v.currentTime === 0) { try { playBtn.click(); } catch(e){} }"
                + "  var wasMuted = v.muted ? 1 : 0, wasRate = v.playbackRate || 1;"
                + "  if (v.muted) v.muted = false;"
                + "  if (v.loop !== " + loopEnabled + ") v.loop = " + loopEnabled + ";"
                + "  if (v.readyState > 0 && Math.abs(v.playbackRate - " + effectiveSpeed() + ") > 0.01) v.playbackRate = " + effectiveSpeed() + ";"
                + JS_PAGE_VIDEO_ID
                + "  var dur = (v.duration && isFinite(v.duration)) ? Math.round(v.duration * 1000) : 0;"
                + "  var cur = (v.currentTime && isFinite(v.currentTime)) ? Math.round(v.currentTime * 1000) : 0;"
                + "  " + BufferedBar.JS_BUFFERED_END
                + "  var title = '';"
                + "  var d = window.ytInitialPlayerResponse && window.ytInitialPlayerResponse.videoDetails;"
                + "  if (d && d.title && d.videoId === id) {"
                + "    title = d.title;"
                + "  }"
                + "  var p = document.getElementById('movie_player') || document.querySelector('.html5-video-player');"
                + "  var qCur = (p && p.getPlaybackQuality) ? p.getPlaybackQuality() : '';"
                + "  return JSON.stringify({id:id, buf:!v.paused && v.readyState < 3, cur:cur, dur:dur, paused:v.paused, ready:v.readyState, vw:v.videoWidth||0, vh:v.videoHeight||0, title:title, qCur:qCur, be:be, pc:window.__mocPC||0, pj:window.__mocPJ||'', bk:window.__mocBK||0, bj:window.__mocBJ||'', bd:window.__mocBD||'', cf:window.__mocCF||0, ct:window.__mocCT||'', bs:window.__mocBS||'', hid:document.hidden?1:0, err:v.error?v.error.code:0, wm:wasMuted, wr:wasRate, up:Math.round(performance.now()), lag:(ad && isMain) ? 1 : 0});"
                + "} catch(e) { return ''; }"
                + "})();";

        ytWebPlayer.evaluateJavascript(js, new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                if (!usingYtWeb || value == null || value.equals("null") || value.length() < 6) return;
                try {
                    String raw = new JSONArray("[" + value + "]").getString(0);
                    if (raw.isEmpty()) return;
                    JSONObject obj = new JSONObject(raw);
                    feedWatch(obj, false);
                    if (obj.optInt("ad", 0) == 1) {
                        if (!adProbed) {
                            adProbed = true;
                            adEpisode = true;
                            logBlockedAdRequests("Yêu cầu quảng cáo bị chặn tới lúc quảng cáo xuất hiện");
                            probeAdData("lúc quảng cáo xuất hiện", false);
                        }
                        openTimer.mark(OpenTimer.VIDEO_TAG, SystemClock.elapsedRealtime());
                        openTimer.adSeen(SystemClock.elapsedRealtime());
                        adResume.adSeen(SystemClock.elapsedRealtime());
                        adTimeline.adSeen(SystemClock.elapsedRealtime(), System.currentTimeMillis(), openTimer.active(),
                                obj.optLong("adDur", 0));
                        posGuard.adSeen(Math.max(0, ytWebDurMs));
                        adLabelShown = true;
                        sourceLabel.setText("Quảng cáo đang chạy…");
                        return;
                    }
                    if (isOtherYtVideo(obj.optString("id", ""))) return;
                    adTimeline.adGone(SystemClock.elapsedRealtime());
                    adProbed = false;
                    reportAdEpisodeEnd();
                    openTimer.mark(OpenTimer.VIDEO_TAG, SystemClock.elapsedRealtime());
                    int cur = obj.optInt("cur", 0);
                    int dur = obj.optInt("dur", 0);
                    boolean paused = obj.optBoolean("paused", true);
                    int readyState = obj.optInt("ready", 0);
                    int vw = obj.optInt("vw", 0);
                    int vh = obj.optInt("vh", 0);
                    String t = obj.optString("title", "");
                    String qCur = obj.optString("qCur", "");
                    long bufferedEnd = obj.optLong("be", -1);

                    if (vw > 0 && vh > 0 && (vw != videoWidth || vh != videoHeight)) {
                        videoWidth = vw;
                        videoHeight = vh;
                        if (fullscreen) applyFullscreenOrientation(); // video khác chiều thì xoay theo
                        sizeStage();
                    }

                    if (!t.isEmpty() && currentId != null) {
                        String clean = FbExtractor.cleanTitle(t);
                        if (!clean.equals(titleLabel.getText().toString())) {
                            titleLabel.setText(clean);
                            lastCardAt = -1; // tên mới: làm mới thẻ ngay
                            Store.Item it = store.item(currentId);
                            if (it != null) store.setInfo(currentId, t, dur);
                        }
                    }

                    if (dur > 0) {
                        if (ytWebDurMs <= 0) lastCardAt = -1; // vừa biết thời lượng: làm mới thẻ ngay
                        ytWebDurMs = dur;
                        seekBar.setMax(dur);
                        timeTotal.setText(time(dur));
                    }

                    if (!"auto".equals(ytSelectedQuality)) {
                        updateQualityBadge(ytQualityLabel(ytSelectedQuality));
                    } else if (!qCur.isEmpty() && !"unknown".equals(qCur)) {
                        updateQualityBadge("Tự động (" + ytQualityLabel(qCur) + ")");
                    }

                    if (readyState >= 2 || dur > 0) {
                        if (!ready) {
                            ready = true;
                            openTimer.mark(OpenTimer.READY, SystemClock.elapsedRealtime());
                            onVideoReadyForRelated();
                            applyPlaybackSpeed();
                            if (!"auto".equals(ytSelectedQuality)) {
                                applyYtQuality(ytSelectedQuality);
                            }
                            sourceLabel.setText(ytPlayingLabel());
                            adLabelShown = false;
                            if (autoPlay && !ytWebUserPaused) {
                                evalYtJs("var v=document.querySelector('video');if(v){v.muted=false;v.play();}");
                                autoPlay = false;
                            }
                        }
                        if (!ytWebSeekApplied && dur > resumeAt) {
                            ytWebSeekApplied = true;
                            // Phòng khi YouTube bỏ qua t=
                            if (resumeAt > 1500 && Math.abs(cur - resumeAt) > 3000) {
                                evalYtJs("var v=document.querySelector('video');if(v)v.currentTime=" + (resumeAt / 1000f) + ";");
                                cur = resumeAt; // đừng lưu đè vị trí cũ bằng số 0 lúc chưa tua xong
                            }
                        }
                    }
                    showLoading(!ready || obj.optBoolean("buf", false));

                    final int polledCur = cur;
                    int guard = posGuard.observe(SystemClock.elapsedRealtime(), cur, dur, loopEnabled);
                    if (guard == PositionGuard.SEEK) {
                        // Sau quảng cáo trang tua video về mốc bắt đầu của link: đưa về chỗ đang xem
                        int back = (int) posGuard.target();
                        String guardLine = "Vị trí sau quảng cáo bị lùi: trước " + time(back) + ", sau " + time(cur) + ", app tua lại về "
                                + time(back) + " (lần " + posGuard.tries() + ")";
                        openLog(guardLine);
                        anomLog(PlaybackWatch.MARK + "App tua lại: " + guardLine);
                        watch.appSeek(SystemClock.elapsedRealtime(), back, "tua lại về " + time(back));
                        evalYtJs("var v=document.querySelector('video');if(v)v.currentTime=" + (back / 1000f) + ";");
                        cur = back;
                    } else if (guard == PositionGuard.GAVE_UP) {
                        String giveUp = "Vị trí sau quảng cáo vẫn lùi dù đã tua lại " + PositionGuard.MAX_TRIES + " lần: trước "
                                + time((int) Math.max(0, posGuard.beforeAd())) + ", đang ở " + time(cur);
                        openLog(giveUp);
                        anomLog(PlaybackWatch.MARK + "App bỏ cuộc: " + giveUp);
                    }
                    if (EmptyVideoGap.isEmpty(cur, dur, readyState, ytWebPosMs, ytWebDurMs)) {
                        cur = ytWebPosMs; // video chính đang trống (giữa quảng cáo) hay vừa bị trang đặt lại: giữ vị trí đã biết, không ghi đè bằng 0:00
                    } else {
                        ytWebPosMs = cur;
                    }
                    if (dur > 0 && Updater.isDemoBuild(MainActivity.this)) anomLog(cueTracker.observe(cur));
                    if (ready && adLabelShown) {
                        adLabelShown = false; // quảng cáo đã qua: bỏ dòng chữ "đang bỏ qua"
                        sourceLabel.setText(ytPlayingLabel());
                    }
                    if (ready && adResume.shouldResume(SystemClock.elapsedRealtime(), paused, ytWebUserPaused)) {
                        // Trang để video chính dừng sau quảng cáo: bấm phát lại giúp người dùng
                        lastPlayRequestAt = SystemClock.elapsedRealtime();
                        adTimeline.resumeTried(lastPlayRequestAt);
                        watch.appAction(lastPlayRequestAt, "bấm phát lại");
                        anomLog(PlaybackWatch.MARK + "App bấm phát lại sau quảng cáo: video đang dừng ở " + PlaybackWatch.clock(cur) + "/" + PlaybackWatch.clock(dur)
                                + ", readyState " + readyState
                                + (watch.adTransition() ? " (video chính còn trống, đang chờ giữa các quảng cáo)" : ""));
                        evalYtJs("var v=document.querySelector('video');if(v){v.muted=false;v.play();}");
                        diag("Vừa bỏ qua quảng cáo, video đang dừng nên tự phát lại");
                    }
                    if (ready && Updater.isDemoBuild(MainActivity.this)) {
                        long rrNow = SystemClock.elapsedRealtime();
                        boolean atEnd = dur > 0 && cur >= dur - 1500;
                        if (returnResume.shouldResume(rrNow, paused, ytWebUserPaused, atEnd)) {
                            // Video dừng ngay sau khi quay lại app mà không phải bạn bấm: bấm phát lại giúp (tối đa 2 lần)
                            lastPlayRequestAt = rrNow;
                            watch.appAction(rrNow, "bấm phát lại sau khi quay lại");
                            anomLog(PlaybackWatch.MARK + "App bấm phát lại sau khi quay lại: video dừng " + OpenTimer.seconds(returnResume.sinceArmedMs(rrNow))
                                    + " sau khi quay lại (không phải bạn bấm), vị trí " + PlaybackWatch.clock(cur) + "/" + PlaybackWatch.clock(dur)
                                    + ", readyState " + readyState + " (lần " + returnResume.tries() + ")");
                            evalYtJs("var v=document.querySelector('video');if(v){v.muted=false;v.play();}");
                        }
                    }
                    String blockLine = pauseBlockLog.next(SystemClock.elapsedRealtime(), obj.optInt("bk", 0), obj.optString("bj", ""),
                            obj.optString("bd", ""), diagState(obj.optString("bs", "")));
                    if (blockLine != null) diag(blockLine); // gộp: lần đầu đầy đủ, sau đó một dòng mỗi vài giây
                    int confirmCount = obj.optInt("cf", 0);
                    if (confirmCount < ytConfirmSeen) ytConfirmSeen = 0;
                    if (confirmCount > ytConfirmSeen) {
                        ytConfirmSeen = confirmCount;
                        diag("Đã tự bấm đồng ý hộp thoại YouTube: " + obj.optString("ct", ""));
                    }
                    int pauseCount = obj.optInt("pc", 0);
                    if (pauseCount < ytPauseSeen) ytPauseSeen = 0; // trang vừa tải lại
                    if (pauseCount > ytPauseSeen) {
                        ytPauseSeen = pauseCount;
                        if (SystemClock.elapsedRealtime() - lastAppPauseAt > 2500) {
                            String by = obj.optString("pj", "");
                            diag("YouTube bị dừng, " + (by.isEmpty()
                                    ? "không có lệnh pause nào từ JS: hệ thống hoặc trình phát tự dừng (mất âm thanh?)"
                                    : "lệnh pause từ trang, được cho qua vì " + by)
                                    + (obj.optInt("err", 0) != 0 ? ", lỗi video " + obj.optInt("err", 0) : "")
                                    + diagState(obj.optString("bs", "")));
                        }
                    }
                    ytWebPlaying = !paused;
                    if (ready && !paused && readyState >= 3) openLog(openTimer.finish(SystemClock.elapsedRealtime()));
                    if (ready && !paused && readyState >= 3) {
                        String adLine = adTimeline.playing(SystemClock.elapsedRealtime(), java.util.TimeZone.getDefault());
                        if (adLine != null) {
                            adLine += " | vị trí: trước quảng cáo " + (posGuard.beforeAd() >= 0 ? time((int) posGuard.beforeAd()) : "không rõ")
                                    + ", lúc chạy lại " + time(polledCur);
                        }
                        openLog(adLine);
                    } else {
                        openLog(adTimeline.stalled(SystemClock.elapsedRealtime(), (paused ? "dừng" : "đang tải")
                                + ", readyState " + readyState + (ytWebUserPaused ? ", bạn tự dừng" : ""),
                                java.util.TimeZone.getDefault()));
                    }
                    if (!dragging) {
                        seekBar.setProgress(cur);
                        timeNow.setText(time(cur));
                        if (ytWebPlaying && System.currentTimeMillis() - lastSave > 3000) savePosition();
                    }
                    showBuffered(bufferedEnd, cur, dur > 0);
                    if (ytWebPlaying != showingPause) {
                        syncPlayState(ytWebPlaying, false);
                    }
                    if (ready && paused && dur > 0 && cur >= dur - 1500) {
                        onVideoEnded();
                    }
                } catch (Exception ignored) {
                }
            }
        });
    }

    /**
     * Trang đang mở video khác với video app đang ghi nhớ? Nếu đang xem mà YouTube tự phát tiếp thì chuyển
     * theo; nếu chưa sẵn sàng (trang cũ chưa kịp thay) thì bỏ qua. Cả hai trường hợp đều không dùng số liệu.
     */
    private boolean isOtherYtVideo(String pageId) {
        if (pageId.isEmpty() || currentId == null || pageId.equals(currentId)) return false;
        if (ready) adoptYtVideo(pageId);
        return true;
    }

    private void adoptYtVideo(String videoId) {
        savePosition(); // vị trí cuối của video trước
        pushHistory(currentId);
        String url = "https://www.youtube.com/watch?v=" + videoId;
        pendingYtInfo.add(videoId);
        store.upsert(videoId, url, ytPlaceholderTitle(videoId), 0);
        currentId = videoId;
        sourceSequence++;
        pauseBlockLog.reset();
        cueTracker.reset();
        returnResume.reset();
        bgStopReset();
        if (Updater.isDemoBuild(this)) {
            handler.postDelayed(new Runnable() { // video kế do trang tự chuyển: đọc lại mốc đã cắt của video mới
                @Override
                public void run() {
                    probeAdData("2,5 s sau khi trang chuyển sang video kế", false);
                }
            }, 2500);
        }
        resumeAt = 0;
        ytWebPosMs = 0;
        ytWebDurMs = 0;
        adResume.reset();
        posGuard.reset();
        watch.reset();
        adLabelShown = false;
        ytWebSeekApplied = true;
        Store.Item item = store.item(videoId);
        titleLabel.setText(FbExtractor.cleanTitle(item.title));
        refreshMediaSession(false);
        seekBar.setProgress(0);
        seekBar.setSecondaryProgress(0);
        timeNow.setText(time(0));
        refreshMarks();
        clearRelated();
        fetchYtInfo(url, videoId);
        if (sleepMode == SLEEP_END) fireSleep(true); // lọt chốt cuối video: dừng ngay video mới
    }

    private static String ytPlaceholderTitle(String videoId) {
        return "YouTube " + videoId;
    }

    private void clearRelated() {
        cancelRelatedWait();
        closeEpisodes(false);
        expandedTitles.clear();
        relatedLoading = false;
        relatedSource = null;
        relatedTitle = null;
        relatedHintText = null;
        findingEpisode = 0;
        relatedItems = new ArrayList<FbExtractor.RelatedItem>();
        if (relatedBox != null) relatedBox.removeAllViews();
        if (relatedHeader != null) relatedHeader.setText("");
        updateRelatedHint();
        updateRescanButtons();
        refreshRelatedTools();
    }

    /** Mở trình phát ngay; tiêu đề và thời lượng lấy sau ở luồng nền. */
    private void openYouTubeNow(String link) {
        openYouTubeNow(link, null);
    }

    private void openYouTubeNow(String link, String titleHint) {
        String videoId = YtExtractor.videoIdFromUrl(link);
        openSequence++;
        resetOpenButton();
        savePosition();
        pendingYtInfo.add(videoId);
        store.upsert(videoId, link,
                titleHint != null && !titleHint.trim().isEmpty() ? titleHint.trim() : ytPlaceholderTitle(videoId), 0);
        applyLinkStartTime(videoId, link);
        linkInput.setText("");
        openVideo(videoId);
        fetchYtInfo(link, videoId);
    }

    private void fetchYtInfo(final String link, final String videoId) {
        fetchThumbnail(videoId, "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg");
        new Thread() {
            @Override
            public void run() {
                FbExtractor.Video result = null;
                try {
                    result = YtExtractor.extract(link);
                } catch (Throwable ignored) {
                }
                final FbExtractor.Video found = result;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        pendingYtInfo.remove(videoId);
                        if (isFinishing() || found == null) return;
                        boolean named = !ytPlaceholderTitle(videoId).equals(found.title);
                        store.setInfo(videoId, named ? found.title : null, found.durationMs);
                        Store.Item stored = store.item(videoId);
                        if (!named && stored != null) found.title = stored.title; // giữ tiêu đề đã biết khi lỗi mạng
                        resolved.put(videoId, found);
                        if (!videoId.equals(currentId)) {
                            if (currentId == null) refreshLibrary();
                            return;
                        }
                        refreshKind(); // có danh mục và kênh thật thì đoán lại nhạc hay phim
                        if (named) titleLabel.setText(FbExtractor.cleanTitle(found.title));
                        if (inBackgroundMode) {
                            bgNotify(ytWebPlaying);
                        }
                        loadRelatedAfterPlay(found);
                    }
                });
            }
        }.start();
    }

    /** Báo đang đợi tải video (YouTube mở trang, hay đang đệm): hiện vòng quay giữa khung video. */
    private void showLoading(boolean loading) {
        setBuffering(loading);
    }

    private final Runnable showSpinnerRunnable = new Runnable() {
        @Override
        public void run() {
            if (bufferingWanted) applySpinner(true);
        }
    };

    /** Vòng quay chỉ hiện khi đã đợi hơn nửa giây, để lúc đệm thoáng qua không bị nháy. */
    private void setBuffering(boolean on) {
        if (on == bufferingWanted) return;
        bufferingWanted = on;
        handler.removeCallbacks(showSpinnerRunnable);
        handler.removeCallbacks(bufferInfoTick);
        if (on) {
            bufferSince = SystemClock.elapsedRealtime();
            bufferBytesAtStart = netBytes.get();
            handler.postDelayed(showSpinnerRunnable, 500);
            handler.postDelayed(bufferInfoTick, BufferInfo.SHOW_AFTER_MS);
        } else {
            applySpinner(false);
            if (bufferInfo != null) bufferInfo.setVisibility(View.GONE);
        }
    }

    /**
     * Đệm quá 2 giây thì hiện dưới vòng quay: mức đang phát, tốc độ ExoPlayer thật sự tải được trong lúc đợi và số
     * giây đã đợi. Không áp cho YouTube (WebView) và file đã tải (không đi qua mạng).
     */
    private final Runnable bufferInfoTick = new Runnable() {
        @Override
        public void run() {
            handler.removeCallbacks(this);
            if (bufferInfo == null || !bufferingWanted || usingYtWeb || playingLocal) {
                if (bufferInfo != null) bufferInfo.setVisibility(View.GONE);
                return;
            }
            long waited = SystemClock.elapsedRealtime() - bufferSince;
            bufferInfo.setText(BufferInfo.format(selectedQuality, netBytes.get() - bufferBytesAtStart, waited));
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) bufferInfo.getLayoutParams();
            lp.topMargin = stage.getHeight() / 2 + dp(38); // ngay dưới vòng quay (vòng cao 64dp, nằm giữa khung)
            bufferInfo.setLayoutParams(lp);
            bufferInfo.setVisibility(View.VISIBLE);
            handler.postDelayed(this, 1000);
        }
    };

    private void applySpinner(boolean show) {
        if (bufferSpinner == null) return;
        bufferSpinner.setVisibility(show ? View.VISIBLE : View.GONE);
        if (centerPlayButton != null) centerPlayButton.setVisibility(show ? View.INVISIBLE : View.VISIBLE);
    }

    private static String ytQualityLabel(String level) {
        if (level == null || level.isEmpty() || "auto".equals(level)) return "Tự động";
        if ("highres".equals(level)) return "4K/8K";
        if ("hd2160".equals(level)) return "2160p";
        if ("hd1440".equals(level)) return "1440p";
        if ("hd1080".equals(level)) return "1080p";
        if ("hd720".equals(level)) return "720p";
        if ("large".equals(level)) return "480p";
        if ("medium".equals(level)) return "360p";
        if ("small".equals(level)) return "240p";
        if ("tiny".equals(level)) return "144p";
        return level;
    }

    private void applyYtQuality(String level) {
        if (!usingYtWeb || ytWebPlayer == null) return;
        ytSelectedQuality = level;
        updateQualityBadge("auto".equals(level) ? "Tự động" : ytQualityLabel(level));
        String js;
        if ("auto".equals(level)) {
            js = "(function(){"
                    + "var p=document.getElementById('movie_player')||document.querySelector('.html5-video-player');"
                    + "if(p&&p.setPlaybackQualityRange){p.setPlaybackQualityRange('tiny','highres');}"
                    + "if(p&&p.setPlaybackQuality){p.setPlaybackQuality('default');}"
                    + "})();";
        } else {
            js = "(function(){"
                    + "var p=document.getElementById('movie_player')||document.querySelector('.html5-video-player');"
                    + "if(p&&p.setPlaybackQualityRange){p.setPlaybackQualityRange('" + level + "','" + level + "');}"
                    + "if(p&&p.setPlaybackQuality){p.setPlaybackQuality('" + level + "');}"
                    + "})();";
        }
        evalYtJs(js);
    }

    private void askYtWebQuality() {
        if (!usingYtWeb || ytWebPlayer == null) return;
        String js = "(function(){"
                + "var p=document.getElementById('movie_player')||document.querySelector('.html5-video-player');"
                + "var levels=(p&&p.getAvailableQualityLevels)?p.getAvailableQualityLevels():[];"
                + "var cur=(p&&p.getPlaybackQuality)?p.getPlaybackQuality():'';"
                + "return JSON.stringify({levels:levels,cur:cur});"
                + "})();";
        ytWebPlayer.evaluateJavascript(js, new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                if (isFinishing() || !usingYtWeb) return;
                List<String> keys = new ArrayList<String>();
                List<String> labels = new ArrayList<String>();
                keys.add("auto");
                String curDetected = "";
                try {
                    if (value != null && !value.equals("null") && value.length() >= 4) {
                        String raw = new JSONArray("[" + value + "]").getString(0);
                        JSONObject obj = new JSONObject(raw);
                        curDetected = obj.optString("cur", "");
                        JSONArray arr = obj.optJSONArray("levels");
                        if (arr != null) {
                            for (int i = 0; i < arr.length(); i++) {
                                String lv = arr.optString(i, "");
                                if (!lv.isEmpty() && !"auto".equals(lv) && !"unknown".equals(lv) && !keys.contains(lv)) {
                                    keys.add(lv);
                                }
                            }
                        }
                    }
                } catch (Exception ignored) {
                }

                if (keys.size() == 1) {
                    // Fallback các mức chuẩn của YouTube nếu player chưa trả về mảng
                    String[] defaults = {"hd1080", "hd720", "large", "medium", "small"};
                    for (String d : defaults) keys.add(d);
                }

                int checked = 0;
                for (int i = 0; i < keys.size(); i++) {
                    String k = keys.get(i);
                    if ("auto".equals(k)) {
                        String hint = (!curDetected.isEmpty() && !"unknown".equals(curDetected))
                                ? " (" + ytQualityLabel(curDetected) + ")" : "";
                        labels.add("Tự động" + hint);
                    } else {
                        labels.add(ytQualityLabel(k) + (i == 1 ? " (Nét nhất)" : ""));
                    }
                    if (k.equals(ytSelectedQuality)) checked = i;
                }

                final String[] itemKeys = keys.toArray(new String[0]);
                final String[] itemLabels = labels.toArray(new String[0]);
                showControlsTemporarily(isPlayingNow());
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Chất lượng video YouTube")
                        .setSingleChoiceItems(itemLabels, checked, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                dialog.dismiss();
                                String chosen = itemKeys[which];
                                applyYtQuality(chosen);
                                toast("Đã chọn chất lượng: " + ytQualityLabel(chosen));
                            }
                        })
                        .setNegativeButton("Đóng", null)
                        .show();
            }
        });
    }

    // ---------------------------------------------------------------- cử chỉ chạm

    private void setupStageTouch() {
        scaleDetector = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScaleBegin(ScaleGestureDetector detector) {
                pinchZoom.begin();
                return true;
            }

            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                applyPinch(pinchZoom.onScale(detector.getScaleFactor()));
                return true;
            }
        });
        scaleDetector.setQuickScaleEnabled(false); // bấm đúp rồi kéo là tua, không phải thu phóng
        touchShield.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                int width = v.getWidth();
                int height = v.getHeight();
                if (width <= 0 || height <= 0) return false;
                if (miniMode) return miniTouch(event);
                if (miniDragging && miniAnim != null && miniAnim.isRunning()) return true; // đang trượt vào khung nhỏ

                int actionType = event.getActionMasked();
                if (actionType == MotionEvent.ACTION_DOWN) pinching = false;
                scaleDetector.onTouchEvent(event);
                if (actionType == MotionEvent.ACTION_POINTER_DOWN) {
                    startPinch();
                    return true;
                }
                if (pinching) {
                    // Cả lúc một ngón còn lại di chuyển hay nhấc ra cũng không tính là vuốt hay chạm
                    if (actionType == MotionEvent.ACTION_UP || actionType == MotionEvent.ACTION_CANCEL) pinching = false;
                    return true;
                }

                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        touchStartX = event.getX();
                        touchStartY = event.getY();
                        touchStartRawY = event.getRawY();
                        miniLastY = touchStartRawY;
                        miniLastT = event.getEventTime();
                        miniVel = 0f;
                        isSwiping = false;
                        isSeekSwiping = false;
                        longPressActive = false;
                        handler.removeCallbacks(longPressRunnable);
                        // 20% phía trên (ít nhất 48dp) là vùng chết: kéo thanh thông báo ở đó không chỉnh sáng/âm lượng
                        touchInDeadZone = touchStartY < Math.max(height * 0.20f, dp(48));
                        if (!touchInDeadZone && ready) {
                            handler.postDelayed(longPressRunnable, ViewConfiguration.getLongPressTimeout());
                        }
                        startVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
                        WindowManager.LayoutParams lp = getWindow().getAttributes();
                        touchStartBrightnessRaw = lp.screenBrightness;
                        brightnessLeftAuto = false;
                        // Đang Tự động (âm) thì lấy mức sáng hiện tại của máy làm điểm xuất phát, không nhảy về 50%
                        startBrightness = lp.screenBrightness < 0 ? systemBrightnessLevel() : lp.screenBrightness;
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        if (touchInDeadZone) return true; // vùng chết: bỏ qua vuốt, chạm nhẹ vẫn bật/tắt nút điều khiển
                        if (longPressActive) return true; // đang giữ để tua nhanh: ngón di chuyển cũng không làm gì
                        float dx = event.getX() - touchStartX;
                        float dy = touchStartRawY - event.getRawY(); // tọa độ màn hình: khung video dời theo tay cũng không làm lệch
                        if (!isSwiping && !isSeekSwiping) {
                            if (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop) {
                                handler.removeCallbacks(longPressRunnable); // đã di chuyển nên không phải giữ yên
                            }
                            if (Math.abs(dy) > touchSlop && Math.abs(dy) > Math.abs(dx)) {
                                isSwiping = true;
                            } else if (ready && SwipeSeek.isHorizontalStart(dx, dy, touchSlop)) {
                                startSeekSwipe();
                            }
                        }
                        if (isSeekSwiping) {
                            updateSeekSwipe(dx, width);
                            return true;
                        }
                        if (isSwiping && !miniDragging && dy < 0 && !fullscreen && currentId != null && ready) { // xem dọc: vuốt xuống ở đâu cũng thu nhỏ
                            beginMiniDrag();
                        }
                        if (isSwiping && miniDragging) {
                            updateMiniDrag(event);
                            return true;
                        }
                        if (isSwiping) {
                            float leftZone = width * 0.3f;
                            float rightZone = width * 0.7f;
                            // Xem dọc: không có vuốt chỉnh sáng hay âm lượng, vuốt ở đâu cũng như vùng giữa. Chỉ toàn màn hình mới chia ba vùng
                            if (!fullscreen || (touchStartX >= leftZone && touchStartX <= rightZone)) {
                                if (dy > dp(30) && !fullscreen) {
                                    hudLabel.setText("Phóng to toàn màn hình");
                                    hudLabel.setVisibility(View.VISIBLE);
                                } else if (dy < -dp(30) && fullscreen) {
                                    hudLabel.setText("Thu nhỏ màn hình");
                                    hudLabel.setVisibility(View.VISIBLE);
                                } else if (dy < -dp(30) && currentId != null) {
                                    hudLabel.setText("Thu nhỏ thành khung nhỏ");
                                    hudLabel.setVisibility(View.VISIBLE);
                                } else {
                                    hudLabel.setVisibility(View.GONE);
                                }
                            } else if (touchStartX < leftZone) {
                                float percent = dy / (height * 0.75f);
                                // Vuốt xuống hết cỡ thì về Tự động (theo độ sáng hệ thống), xem BrightnessGesture
                                float newBright = BrightnessGesture.resolve(touchStartBrightnessRaw, startBrightness, percent, brightnessLeftAuto);
                                if (!BrightnessGesture.isAuto(newBright)) brightnessLeftAuto = true;
                                WindowManager.LayoutParams params = getWindow().getAttributes();
                                params.screenBrightness = newBright;
                                getWindow().setAttributes(params);
                                hudLabel.setText(BrightnessGesture.hudText(newBright));
                                hudLabel.setVisibility(View.VISIBLE);
                            } else {
                                float percent = dy / (height * 0.75f);
                                int maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                                int deltaVol = Math.round(percent * maxVol);
                                int newVol = Math.max(0, Math.min(maxVol, startVolume + deltaVol));
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newVol, 0);
                                int volPct = maxVol > 0 ? Math.round(newVol * 100f / maxVol) : 0;
                                hudLabel.setText("Âm lượng: " + volPct + "%");
                                hudLabel.setVisibility(View.VISIBLE);
                            }
                        }
                        return true;

                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        handler.removeCallbacks(longPressRunnable);
                        if (longPressActive) { // nhả tay: về tốc độ cũ, không tính là một cú chạm
                            longPressActive = false;
                            endHoldBoost();
                            isSwiping = false;
                            touchInDeadZone = false;
                            return true;
                        }
                        if (isSeekSwiping) {
                            finishSeekSwipe(event.getActionMasked() == MotionEvent.ACTION_UP);
                            isSwiping = false;
                            touchInDeadZone = false;
                            return true;
                        }
                        if (miniDragging) {
                            boolean up = event.getActionMasked() == MotionEvent.ACTION_UP;
                            float downPx = event.getRawY() - touchStartRawY;
                            float vel = event.getEventTime() - miniLastT > 120 ? 0f : miniVel; // ngón đã dừng thì không tính là hất
                            float density = getResources().getDisplayMetrics().density;
                            boolean commit = up && MiniPlayerGeometry.shouldCommit(downPx, miniDragRange, vel, density);
                            hudLabel.setVisibility(View.GONE);
                            isSwiping = false;
                            touchInDeadZone = false;
                            if (commit) finishMiniDragToMini();
                            else animateMini(miniProgress, 0f, new Runnable() {
                                @Override
                                public void run() {
                                    endMiniDrag(false);
                                }
                            });
                            return true;
                        }
                        if (touchInDeadZone) {
                            // Chỉ tính là chạm khi ngón gần như đứng yên; kéo xuống từ mép trên thì không làm gì
                            boolean still = Math.abs(event.getX() - touchStartX) <= touchSlop
                                    && Math.abs(event.getY() - touchStartY) <= touchSlop;
                            if (event.getActionMasked() == MotionEvent.ACTION_UP && still) onStageTap(event.getX(), width);
                            touchInDeadZone = false;
                            isSwiping = false;
                            return true;
                        }
                        if (isSwiping && event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                            // Hệ thống giành cử chỉ (ví dụ kéo thanh thông báo): trả sáng/âm lượng về như lúc chạm xuống
                            float zoneLeft = width * 0.3f;
                            float zoneRight = width * 0.7f;
                            if (!fullscreen) {
                                // xem dọc không chỉnh sáng hay âm lượng nên không có gì để trả lại
                            } else if (touchStartX < zoneLeft) {
                                WindowManager.LayoutParams back = getWindow().getAttributes();
                                back.screenBrightness = touchStartBrightnessRaw;
                                getWindow().setAttributes(back);
                            } else if (touchStartX > zoneRight) {
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, startVolume, 0);
                            }
                        }
                        if (isSwiping) {
                            hudLabel.setVisibility(View.GONE);
                            float upDy = touchStartY - event.getY();
                            float leftZone = width * 0.3f;
                            float rightZone = width * 0.7f;
                            if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                                int action = MiniPlayerGeometry.swipeAction(fullscreen, miniMode, touchStartX, width, upDy,
                                        getResources().getDisplayMetrics().density);
                                if (action == MiniPlayerGeometry.FULLSCREEN) setFullscreen(true);
                                else if (action == MiniPlayerGeometry.EXIT_FULLSCREEN) setFullscreen(false);
                                else if (action == MiniPlayerGeometry.MINIMIZE && currentId != null) enterMini();
                            }
                        } else if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                            boolean still = Math.abs(event.getX() - touchStartX) <= touchSlop * 2
                                    && Math.abs(event.getY() - touchStartY) <= touchSlop * 2;
                            if (still) onStageTap(event.getX(), width);
                            else handleStageTap();
                        }
                        isSwiping = false;
                        return true;
                }
                return false;
            }
        });
    }

    /** Ngón thứ hai chạm xuống: hủy mọi cử chỉ một ngón đang dở (vuốt, tua, giữ 2x, bấm đúp) để không kích nhầm. */
    private void startPinch() {
        if (pinching) return;
        pinching = true;
        handler.removeCallbacks(longPressRunnable);
        handler.removeCallbacks(singleTapRunnable);
        tapGesture.reset();
        if (longPressActive) {
            longPressActive = false;
            endHoldBoost();
        }
        if (isSeekSwiping) finishSeekSwipe(false);
        if (miniDragging && (miniAnim == null || !miniAnim.isRunning())) {
            animateMini(miniProgress, 0f, new Runnable() {
                @Override
                public void run() {
                    endMiniDrag(false);
                }
            });
        }
        isSwiping = false;
        touchInDeadZone = false;
        if (!HOLD_HUD.contentEquals(hudLabel.getText())) hudLabel.setVisibility(View.GONE);
    }

    /** Banh hai ngón ra thì hình phóng to lấp đầy màn hình, chụm lại thì về vừa khung gốc (như YouTube); chỉ khi toàn màn hình. */
    private void applyPinch(int result) {
        if (result == PinchZoom.NONE || !fullscreen) return;
        boolean fill = result == PinchZoom.ZOOM_IN;
        if (fill == cropToFill) return;
        cropToFill = fill;
        sizeStage();
        if (usingYtWeb) injectYtCleanPlayerJs();
        showHint(fill ? "Phóng to để lấp đầy màn hình" : "Thu nhỏ để vừa màn hình");
    }

    private final Runnable hideHintRunnable = new Runnable() {
        @Override
        public void run() {
            if (hudLabel != null && hintShowing) hudLabel.setVisibility(View.GONE);
            hintShowing = false;
        }
    };

    /** Chữ báo ngắn ở giữa phía trên khung video, tự ẩn sau khoảng một giây. */
    private void showHint(String text) {
        hudLabel.setText(text);
        hudLabel.setVisibility(View.VISIBLE);
        hintShowing = true;
        handler.removeCallbacks(hideHintRunnable);
        handler.postDelayed(hideHintRunnable, 1200);
    }

    private final Runnable singleTapRunnable = new Runnable() {
        @Override
        public void run() {
            handleStageTap();
        }
    };

    /** Giữ ngón yên khoảng nửa giây trên khung đang phát: phát 2x cho tới khi nhả tay. */
    private final Runnable longPressRunnable = new Runnable() {
        @Override
        public void run() {
            if (!ready || !isPlayingNow() || isSwiping || isSeekSwiping) return;
            longPressActive = true;
            handler.removeCallbacks(singleTapRunnable);
            tapGesture.reset();
            holdBoost = true;
            applyPlaybackSpeed();
            hudLabel.setText(HOLD_HUD);
            hudLabel.setVisibility(View.VISIBLE);
            touchShield.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        }
    };

    private void endHoldBoost() {
        if (!holdBoost) return;
        holdBoost = false;
        if (HOLD_HUD.contentEquals(hudLabel.getText())) hudLabel.setVisibility(View.GONE);
        applyPlaybackSpeed();
    }

    private int mediaDurationMs() {
        if (usingYtWeb) return Math.max(0, ytWebDurMs);
        if (exoPlayer == null) return 0;
        long d = exoPlayer.getDuration();
        return d > 0 ? (int) Math.min(d, Integer.MAX_VALUE) : 0;
    }

    private void startSeekSwipe() {
        isSeekSwiping = true;
        handler.removeCallbacks(singleTapRunnable);
        handler.removeCallbacks(seekChainEnd);
        tapGesture.reset();
        hudLabel.setVisibility(View.GONE);
        seekSwipeStartMs = position();
        seekSwipeTargetMs = seekSwipeStartMs;
    }

    private void updateSeekSwipe(float dx, int width) {
        seekSwipeTargetMs = (int) SwipeSeek.targetMs(seekSwipeStartMs, dx, width, mediaDurationMs());
        seekHint.setText(SwipeSeek.hint(seekSwipeStartMs, seekSwipeTargetMs));
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) seekHint.getLayoutParams();
        lp.gravity = Gravity.CENTER;
        lp.leftMargin = 0;
        lp.rightMargin = 0;
        seekHint.setLayoutParams(lp);
        seekHint.setVisibility(View.VISIBLE);
    }

    /** Thả tay: tua tới chỗ đã chọn (apply = false khi hệ thống giành mất cử chỉ thì bỏ, không tua). */
    private void finishSeekSwipe(boolean apply) {
        isSeekSwiping = false;
        seekHint.setVisibility(View.GONE);
        if (apply && seekSwipeTargetMs != seekSwipeStartMs) {
            boolean keepPlaying = isPlayingNow();
            seek(seekSwipeTargetMs);
            if (centerOverlay.getVisibility() == View.VISIBLE) showControlsTemporarily(keepPlaying);
        }
    }

    private final Runnable seekChainEnd = new Runnable() {
        @Override
        public void run() {
            tapGesture.endChain();
            if (seekHint != null) seekHint.setVisibility(View.GONE);
        }
    };

    /**
     * Chạm nhẹ lên khung video. Ở giữa thì bật/tắt nút điều khiển ngay. Ở hai bên (40% trái, 40% phải) thì chờ
     * một chút: chạm thêm lần nữa là bấm đúp, tua lùi/tới 10 giây; chạm tiếp liền sau đó thì tua thêm 10 giây mỗi lần.
     */
    private void onStageTap(float x, int width) {
        handler.removeCallbacks(singleTapRunnable);
        if (!ready) {
            tapGesture.reset();
            handleStageTap();
            return;
        }
        switch (tapGesture.tap(x, width, SystemClock.uptimeMillis())) {
            case TapGesture.CENTER:
                handleStageTap();
                break;
            case TapGesture.SEEK_BACK:
                stageSeekTap(-1);
                break;
            case TapGesture.SEEK_FORWARD:
                stageSeekTap(1);
                break;
            default:
                handler.postDelayed(singleTapRunnable, ViewConfiguration.getDoubleTapTimeout());
                break;
        }
    }

    private void stageSeekTap(int side) {
        boolean keepPlaying = isPlayingNow();
        seek(position() + side * SEEK_STEP_MS);
        int seconds = tapGesture.chainCount() * SEEK_STEP_MS / 1000;
        seekHint.setText(side < 0 ? "« " + seconds + " giây" : seconds + " giây »");
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) seekHint.getLayoutParams();
        lp.gravity = Gravity.CENTER_VERTICAL | (side < 0 ? Gravity.LEFT : Gravity.RIGHT);
        lp.leftMargin = dp(28);
        lp.rightMargin = dp(28);
        seekHint.setLayoutParams(lp);
        seekHint.setVisibility(View.VISIBLE);
        handler.removeCallbacks(seekChainEnd);
        handler.postDelayed(seekChainEnd, 750);
        if (centerOverlay.getVisibility() == View.VISIBLE) showControlsTemporarily(keepPlaying);
    }

    private void handleStageTap() {
        if (!ready) {
            if (usingYtWeb) {
                ytWebUserPaused = false;
                evalYtJs("var v=document.querySelector('video');if(v){v.muted=false;v.play();}");
                toast("Đang kích hoạt phát video…");
            }
            return;
        }
        boolean playing = isPlayingNow();
        boolean isOverlayShowing = centerOverlay.getVisibility() == View.VISIBLE
                && (!fullscreen || controls.getVisibility() == View.VISIBLE);
        if (isOverlayShowing) {
            handler.removeCallbacks(hideControlsRunnable);
            setStageOverlayVisible(false);
            if (fullscreen) {
                setControlsVisible(false);
            }
        } else {
            showControlsTemporarily(playing);
        }
    }

    private final Runnable hideControlsRunnable = new Runnable() {
        @Override
        public void run() {
            if (ControlsHide.shouldHide(ready, isPlayingNow(), showingPause, dragging, episodesOpen)) {
                setStageOverlayVisible(false);
                if (fullscreen) {
                    setControlsVisible(false);
                }
            }
        }
    };

    private void showControlsTemporarily(boolean isPlaying) {
        centerPlayButton.setImageResource(isPlaying ? R.drawable.ic_pause : R.drawable.ic_play);
        setStageOverlayVisible(true);
        setControlsVisible(!episodesOpen); // bảng danh sách tập đang mở thì hàng điều khiển nổi cũng ẩn
        handler.removeCallbacks(hideControlsRunnable);
        if (isPlaying) {
            handler.postDelayed(hideControlsRunnable, 2000);
        }
    }

    private void setStageOverlayVisible(boolean show) {
        boolean visible = show && !episodesOpen; // bảng danh sách tập đang mở thì các nút trên khung video ẩn đi
        centerOverlay.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (autoNextSwitch != null) autoNextSwitch.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (episodesButton != null) episodesButton.setVisibility(visible && fullscreen ? View.VISIBLE : View.GONE);
    }

    private void syncPlayState(boolean isPlaying, boolean showOverlay) {
        boolean wasPlaying = showingPause;
        showingPause = isPlaying;
        playButton.setImageResource(isPlaying ? R.drawable.ic_pause : R.drawable.ic_play);
        centerPlayButton.setImageResource(isPlaying ? R.drawable.ic_pause : R.drawable.ic_play);
        if (miniPlayButton != null) miniPlayButton.setImageResource(isPlaying ? R.drawable.ic_pause : R.drawable.ic_play);
        if (showOverlay) {
            showControlsTemporarily(isPlaying);
        } else if (ControlsHide.scheduleOnStateChange(wasPlaying, isPlaying, centerOverlay != null && centerOverlay.getVisibility() == View.VISIBLE)) {
            // Nút nổi hiện ra lúc video chưa phát (mới mở, đang đệm) rồi mới bắt đầu phát: hẹn giờ ẩn, kẻo nằm đó mãi
            handler.removeCallbacks(hideControlsRunnable);
            handler.postDelayed(hideControlsRunnable, ControlsHide.DELAY_MS);
        }
        updateMediaSessionState(isPlaying);
    }

    private LinearLayout buildControls() {
        LinearLayout box = column(this);
        box.setPadding(dp(10), dp(4), dp(10), dp(6));

        LinearLayout seekRow = row(this);
        timeNow = label(this, "0:00", 12, TEXT);
        seekBar = new SeekBar(this);
        tintBuffered(false);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (fromUser) timeNow.setText(time(value));
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
                dragging = true;
                handler.removeCallbacks(hideControlsRunnable);
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                dragging = false;
                seek(bar.getProgress());
                if (ready && isPlayingNow()) {
                    handler.postDelayed(hideControlsRunnable, 2000);
                }
            }
        });
        timeTotal = label(this, "0:00", 12, DIM);
        seekRow.addView(timeNow);
        seekRow.addView(seekBar, new LinearLayout.LayoutParams(0, -2, 1));
        seekRow.addView(timeTotal);
        box.addView(seekRow, new LinearLayout.LayoutParams(-1, dp(32)));

        LinearLayout buttons = row(this);
        playButton = icon(this, R.drawable.ic_play, ACCENT, "Phát hoặc tạm dừng", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePlay();
            }
        });
        buttons.addView(playButton, size(this, 46, 38, 0));

        loopButton = icon(this, R.drawable.ic_repeat, PANEL, "Lặp video", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleLoop();
            }
        });
        loopButton.setColorFilter(DIM);
        buttons.addView(loopButton, size(this, 38, 38, 4));

        buttons.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));

        copyButton = icon(this, R.drawable.ic_copy, PANEL, "Sao chép liên kết video", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                copyCurrentLink();
            }
        });
        copyButton.setVisibility(View.GONE); // chỉ hiện khi video đang xem có liên kết
        buttons.addView(copyButton, size(this, 38, 38, 4));

        speedButton = pill(this, speedButtonText(), PANEL, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askSpeed();
            }
        });
        speedButton.setPadding(dp(8), 0, dp(8), 0);
        buttons.addView(speedButton, size(this, -2, 38, 4));

        qualityButton = pill(this, "HD", PANEL, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askQuality();
            }
        });
        qualityButton.setPadding(dp(8), 0, dp(8), 0);
        buttons.addView(qualityButton, size(this, -2, 38, 4));

        fullscreenButton = icon(this, R.drawable.ic_expand, PANEL, "Toàn màn hình", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setFullscreen(!fullscreen);
            }
        });
        buttons.addView(fullscreenButton, size(this, 38, 38, 4));
        box.addView(buttons);
        return box;
    }

    // ---------------------------------------------------------------- sao lưu & khôi phục

    // ---------------------------------------------------------------- báo bản cập nhật mới

    /** Kiểm tra bản mới ngay. Lúc mở app có hộp thoại; lúc quay lại app chỉ báo bằng thẻ nhắc và thông báo. */
    private void checkUpdateNow(boolean showDialog) {
        prefs.edit().putLong(KEY_UPDATE_LAST_CHECK, System.currentTimeMillis()).apply();
        Updater.check(this, false, showDialog, updateListener);
    }

    /** Nạp bản mới đã biết từ lần trước, để thẻ nhắc hiện ngay cả khi chưa có mạng. */
    private void restoreUpdateState() {
        String saved = prefs.getString(KEY_UPDATE_TAG, null);
        if (saved != null && UpdatePolicy.isNewerVersion(saved, Updater.currentVersionName(this))) {
            applyUpdateState(saved, false);
        } else {
            applyUpdateState(null, false);
        }
    }

    private void applyUpdateState(String newerTag, boolean mayNotify) {
        updateAvailableTag = newerTag;
        if (newerTag == null) prefs.edit().remove(KEY_UPDATE_TAG).apply();
        else prefs.edit().putString(KEY_UPDATE_TAG, newerTag).apply();
        updateUpdateUi(true);
        if (newerTag == null) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(UPDATE_NOTIFICATION_ID);
        } else if (mayNotify) {
            maybeNotifyUpdate(newerTag);
        }
    }

    private void updateUpdateUi(boolean homeVisible) {
        boolean has = updateAvailableTag != null;
        if (updateBanner != null) {
            updateBanner.setText("⬆  Có bản mới " + (has ? updateAvailableTag : "") + " — chạm để cập nhật");
            updateBanner.setBackground(pressable(this, ACCENT, 14));
            updateBanner.setVisibility(has && homeVisible ? View.VISIBLE : View.GONE);
        }
        if (settingsGearDot != null) settingsGearDot.setVisibility(has ? View.VISIBLE : View.GONE);
        if (settingsOpen()) refreshSettings();
    }

    /** Báo bản mới lên thanh trạng thái, mỗi phiên bản một lần. Android 13 trở lên hỏi quyền thông báo đúng một lần. */
    private void maybeNotifyUpdate(String tag) {
        if (!UpdatePolicy.shouldNotify(tag, prefs.getString(KEY_UPDATE_NOTIFIED, null))) return;
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            if (!prefs.getBoolean(KEY_UPDATE_NOTIF_ASKED, false)) {
                prefs.edit().putBoolean(KEY_UPDATE_NOTIF_ASKED, true).apply();
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
            }
            return;
        }
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        try {
            NotificationChannel channel = new NotificationChannel(UPDATE_CHANNEL_ID, "Bản cập nhật Mốc Video",
                    NotificationManager.IMPORTANCE_DEFAULT);
            nm.createNotificationChannel(channel);
            Intent open = new Intent(this, MainActivity.class);
            open.setAction(ACTION_SHOW_UPDATE);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent pending = PendingIntent.getActivity(this, UPDATE_NOTIFICATION_ID, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification notification = new Notification.Builder(this, UPDATE_CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_play)
                    .setContentTitle("Mốc Video có bản mới " + tag)
                    .setContentText("Chạm để xem nội dung mới và cập nhật")
                    .setContentIntent(pending)
                    .setAutoCancel(true)
                    .build();
            nm.notify(UPDATE_NOTIFICATION_ID, notification);
            prefs.edit().putString(KEY_UPDATE_NOTIFIED, tag).apply();
        } catch (RuntimeException ignored) {
            // thông báo chỉ là phần thêm: lỗi hệ thống thì vẫn còn thẻ nhắc trong app
        }
    }

    private void askBackup() {
        new AlertDialog.Builder(this)
                .setTitle("Sao lưu video và mốc")
                .setItems(new String[]{"Xuất ra file sao lưu", "Nhập từ file sao lưu"}, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        try {
                            if (which == 0) {
                                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                                i.addCategory(Intent.CATEGORY_OPENABLE);
                                i.setType("application/json");
                                i.putExtra(Intent.EXTRA_TITLE, "mocvideo-saoluu-"
                                        + new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date()) + ".json");
                                startActivityForResult(i, REQ_BACKUP_EXPORT);
                            } else {
                                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                                i.addCategory(Intent.CATEGORY_OPENABLE);
                                i.setType("*/*");
                                startActivityForResult(i, REQ_BACKUP_IMPORT);
                            }
                        } catch (Exception e) {
                            toast("Không mở được trình chọn file: " + message(e));
                        }
                    }
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == WebTab.REQ_VOICE) {
            if (resultCode == RESULT_OK && webTab != null) webTab.onVoiceResult(data);
            return;
        }
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        if (requestCode == REQ_BACKUP_EXPORT) exportBackup(data.getData());
        else if (requestCode == REQ_BACKUP_IMPORT) importBackup(data.getData());
    }

    private void exportBackup(final Uri uri) {
        new Thread() {
            @Override
            public void run() {
                String error = null;
                int count = 0;
                try {
                    count = store.list().size();
                    byte[] bytes = store.exportJson().getBytes("UTF-8");
                    OutputStream out = getContentResolver().openOutputStream(uri, "wt");
                    try {
                        out.write(bytes);
                    } finally {
                        out.close();
                    }
                } catch (Throwable e) {
                    error = message(e);
                }
                final String problem = error;
                final int n = count;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) return;
                        toast(problem != null ? "Không lưu được: " + problem : "Đã sao lưu " + n + " video và các mốc");
                    }
                });
            }
        }.start();
    }

    private void importBackup(final Uri uri) {
        new Thread() {
            @Override
            public void run() {
                String error = null;
                Store.ImportResult result = null;
                try {
                    InputStream in = getContentResolver().openInputStream(uri);
                    ByteArrayOutputStream buf = new ByteArrayOutputStream();
                    try {
                        byte[] chunk = new byte[16384];
                        int n;
                        while ((n = in.read(chunk)) > 0) {
                            buf.write(chunk, 0, n);
                            if (buf.size() > 32 * 1024 * 1024) throw new IOException("File quá lớn, không phải file sao lưu");
                        }
                    } finally {
                        in.close();
                    }
                    result = store.importJson(new String(buf.toByteArray(), "UTF-8"));
                } catch (Throwable e) {
                    error = message(e);
                }
                final String problem = error;
                final Store.ImportResult done = result;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) return;
                        if (problem != null || done == null) {
                            toast("Không nhập được: " + problem);
                            return;
                        }
                        toast("Đã nhập " + done.videos + " video, " + done.marks + " mốc mới");
                        if (currentId == null) refreshLibrary();
                    }
                });
            }
        }.start();
    }

    // ---------------------------------------------------------------- video tiếp theo / trước đó

    private void pushHistory(String id) {
        if (id == null || id.isEmpty()) return;
        if (!playHistory.isEmpty() && playHistory.get(playHistory.size() - 1).equals(id)) return;
        playHistory.add(id);
        if (playHistory.size() > 50) playHistory.remove(0);
    }

    /**
     * Video phát tiếp: đầu hàng đợi "Xem sau" nếu có; không thì phần tiếp theo gần nhất của chuỗi, không có nữa thì
     * video liên quan đầu tiên (không lấy tập trước).
     */
    private FbExtractor.RelatedItem nextRelated() {
        return nextPlan().item;
    }

    /**
     * Như {@link #nextRelated()} kèm thông tin: tập đang xem là tập cuối, hay danh sách bị thiếu tập (sẽ nhảy qua tập
     * nào). Hàng đợi "Xem sau" luôn đi trước.
     */
    private SeriesMemory.NextPlan nextPlan() {
        WatchQueue.Entry queued = queue == null ? null : queue.first(currentId);
        if (queued != null) {
            return new SeriesMemory.NextPlan(new FbExtractor.RelatedItem(queued.id, queued.url, queued.title,
                    queued.thumbnail, queued.durationMs, true), false, 0, 0, 0);
        }
        return SeriesMemory.planNext(relatedItems, currentId, relatedTitle);
    }

    /** "Thiếu tập 6, đang phát tập 7" (hoặc "tập 6–8"). */
    private String gapMessage(SeriesMemory.NextPlan plan) {
        return "Thiếu " + plan.missingLabel() + ", đang phát tập " + plan.playingEpisode;
    }

    private void toggleAutoNext() {
        autoNext = !autoNext;
        prefs.edit().putBoolean(KEY_AUTO_NEXT, autoNext).apply();
        updateAutoNextButton();
        if (currentId != null) showControlsTemporarily(isPlayingNow());
        toast(autoNext ? "Tự phát video tiếp theo: BẬT (ưu tiên phần tiếp của phim)"
                : "Tự phát video tiếp theo: TẮT (hết video thì dừng)");
    }

    private void updateAutoNextButton() {
        if (autoNextSwitch == null) return;
        autoNextSwitch.setChecked(autoNext);
        autoNextSwitch.setContentDescription(autoNext ? "Tự phát video tiếp theo đang bật, bấm để tắt"
                : "Tự phát video tiếp theo đang tắt, bấm để bật");
    }

    /**
     * Video đang xem vừa hết. Hẹn giờ "hết video" thì dừng; bật tự phát thì mở phần tiếp theo (không có thì video
     * liên quan đầu tiên). Trả về true nếu đã dừng hoặc đã chuyển video.
     */
    /** Video đang xem có được phát tiếp khi app ra nền không (chỉ YouTube khi bật chạy nền). */
    private boolean canKeepPlayingInBackground() {
        return BackgroundPolicy.canKeepPlaying(currentIsYoutube, ytBgPlayEnabled);
    }

    private boolean onVideoEnded() {
        if (currentId == null || loopEnabled) return false;
        if (sleepMode == SLEEP_END) {
            fireSleep(true);
            return true;
        }
        if (!autoNext || currentId.equals(autoNextDoneFor)) return false;
        if (!BackgroundPolicy.mayAutoNext(resumed, canKeepPlayingInBackground())) return false; // Facebook hết tập lúc ở nền
        autoNextDoneFor = currentId;
        SeriesMemory.NextPlan plan = nextPlan();
        FbExtractor.RelatedItem next = plan.item;
        if (next == null) {
            toast(plan.finalEpisode ? "Đây là tập cuối. Hết phim rồi"
                    : "Hết video. Chưa có video tiếp theo để tự phát");
            return false;
        }
        if (AutoNextCountdown.shouldCount(countdownOn, resumed, inBackgroundMode, miniMode)) {
            if (plan.hasGap()) toast(gapMessage(plan));
            startAutoNextCountdown(next);
            return true;
        }
        toast(plan.hasGap() ? gapMessage(plan) : "Tự phát tiếp: " + FbExtractor.cleanTitle(next.title));
        autoNextOpening = fullscreen;
        skipNext(true);
        return true;
    }

    /** Hiện thanh "Tự phát tập N sau 5s" kèm Hủy và Phát ngay trên khung video. */
    private void startAutoNextCountdown(FbExtractor.RelatedItem next) {
        if (autoNextBar == null) buildAutoNextBar();
        handler.removeCallbacks(countdownTick);
        countdownItem = next;
        countdownLeft = AutoNextCountdown.SECONDS;
        autoNextBarText.setText(AutoNextCountdown.label(FbExtractor.cleanTitle(next.title), countdownLeft));
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) autoNextBar.getLayoutParams();
        // Xem dọc: sát đáy video. Toàn màn hình: trên giữa, để không đè hàng điều khiển nổi ở đáy
        params.gravity = (fullscreen ? Gravity.TOP : Gravity.BOTTOM) | Gravity.CENTER_HORIZONTAL;
        params.topMargin = fullscreen ? dp(56) : 0;
        params.bottomMargin = fullscreen ? 0 : dp(12);
        autoNextBar.setLayoutParams(params);
        autoNextBar.setVisibility(View.VISIBLE);
        handler.postDelayed(countdownTick, 1000);
    }

    private void buildAutoNextBar() {
        autoNextBar = row(this);
        autoNextBar.setBackground(round(this, 0xE60B0F20, 16));
        autoNextBar.setPadding(dp(16), dp(8), dp(8), dp(8));
        autoNextBar.setGravity(Gravity.CENTER_VERTICAL);
        autoNextBar.setClickable(true); // nuốt chạm, không để lọt xuống lớp cử chỉ của video
        autoNextBarText = label(this, "", 14, TEXT);
        autoNextBar.addView(autoNextBarText, new LinearLayout.LayoutParams(0, -2, 1));
        TextView cancel = pill(this, "Hủy", PANEL, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finishAutoNextCountdown(false);
            }
        });
        cancel.setPadding(dp(14), 0, dp(14), 0);
        LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(-2, dp(36));
        cancelParams.leftMargin = dp(10);
        autoNextBar.addView(cancel, cancelParams);
        TextView now = pill(this, "Phát ngay", ACCENT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finishAutoNextCountdown(true);
            }
        });
        now.setPadding(dp(14), 0, dp(14), 0);
        LinearLayout.LayoutParams nowParams = new LinearLayout.LayoutParams(-2, dp(36));
        nowParams.leftMargin = dp(6);
        autoNextBar.addView(now, nowParams);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        params.bottomMargin = dp(12);
        autoNextBar.setVisibility(View.GONE);
        stage.addView(autoNextBar, params);
    }

    /** Dừng đếm ngược; play thì sang tập tiếp luôn, không thì ở lại cuối tập này. */
    private void finishAutoNextCountdown(boolean play) {
        boolean wasCounting = countdownItem != null;
        cancelAutoNextCountdown();
        if (play && wasCounting && currentId != null) {
            autoNextOpening = fullscreen;
            skipNext(true);
        }
    }

    private void cancelAutoNextCountdown() {
        handler.removeCallbacks(countdownTick);
        countdownItem = null;
        if (autoNextBar != null) autoNextBar.setVisibility(View.GONE);
    }

    /**
     * Có giữ video YouTube lại ở cuối (không để trang tự phát video khác) không: có khi hẹn giờ "hết video", khi tắt
     * tự phát, hoặc khi app đã có video tiếp theo để phát. Bật tự phát mà app chưa có gì thì để YouTube tự chọn.
     */
    private boolean wantEndGuard() {
        if (loopEnabled) return false;
        if (sleepMode == SLEEP_END || !autoNext) return true;
        SeriesMemory.NextPlan plan = nextPlan();
        return plan.item != null || plan.finalEpisode; // tập cuối: giữ ở cuối, đừng để YouTube tự phát video khác
    }

    private String endGuardJs() {
        return wantEndGuard() ? JS_SLEEP_GUARD : "window.__mocSleepEnd=0;";
    }

    private void skipNext() {
        skipNext(false);
    }

    /** {@code auto}: do tự phát khi hết video (thông báo đã được báo rồi, không báo lại). */
    private void skipNext(boolean auto) {
        if (!auto) idleTouch(); // tự chuyển tập không tính là chạm
        if (currentId == null) return;
        SeriesMemory.NextPlan plan = nextPlan();
        FbExtractor.RelatedItem next = plan.item;
        if (next == null) {
            toast(plan.finalEpisode ? "Đây là tập cuối" : "Chưa có video tiếp theo (đang tìm hoặc không có)");
            return;
        }
        if (!auto && plan.hasGap()) toast(gapMessage(plan));
        String yt = YtExtractor.findLink(next.url);
        if (yt == null) {
            openLink(next.url); // Facebook: lấy link xong mới mở, và không chạy nền
            return;
        }
        boolean bg = inBackgroundMode;
        activeTab = "yt";
        updateTabVisuals();
        openYouTubeNow(yt, next.title);
        if (bg) keepBackgroundAfterSkip();
    }

    /** Như nút Trước của YouTube: đã xem quá 3 giây thì phát lại từ đầu, không thì về video trước đó. */
    private void skipPrevious() {
        idleTouch();
        if (currentId == null) return;
        if (playHistory.isEmpty() || (ready && position() > 3000)) {
            if (ready) seek(0);
            return;
        }
        String prev = playHistory.remove(playHistory.size() - 1);
        if (store.item(prev) == null) {
            skipPrevious();
            return;
        }
        boolean bg = inBackgroundMode;
        skippingBack = true;
        try {
            openVideo(prev);
        } finally {
            skippingBack = false;
        }
        if (bg) keepBackgroundAfterSkip();
    }

    /** Chuyển bài khi đang chạy nền: cập nhật thông báo và cho vòng chạy nền nhắc trang mới phát. */
    private void keepBackgroundAfterSkip() {
        if (!inBackgroundMode || !usingYtWeb) return;
        bgSince = SystemClock.elapsedRealtime();
        bgGraceMs = 15000; // trang mới tải lâu hơn lúc vừa rời app
        bgNotify(true);
        handler.removeCallbacks(bgKeepAliveRunnable);
        handler.post(bgKeepAliveRunnable);
    }

    /** Lúc chạy nền không có vòng cập nhật của màn hình, nên video mới tự được đánh dấu sẵn sàng khi đã có thời lượng. */
    private void markYtReadyInBackground() {
        openTimer.cancel(); // chạy nền không còn thăm dò theo vòng như lúc đang xem, nên thôi đo
        adTimeline.reset();
        posGuard.reset();
        watch.reset();
        ready = true;
        onVideoReadyForRelated();
        autoPlay = false;
        showLoading(false);
        applyPlaybackSpeed();
        sourceLabel.setText("Đang phát YouTube (chạy nền)");
        if (!ytWebSeekApplied) {
            ytWebSeekApplied = true;
            if (resumeAt > 1500 && Math.abs(ytWebPosMs - resumeAt) > 3000) {
                evalYtJs("var v=document.querySelector('video');if(v)v.currentTime=" + (resumeAt / 1000f) + ";");
                ytWebPosMs = resumeAt;
            }
        }
    }

    // ---------------------------------------------------------------- tự dừng khi ngủ quên

    /** Bấm "Tiếp tục xem" trên thông báo hệ thống (app không nằm trước mặt). */
    private final BroadcastReceiver idleReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent != null && ACTION_IDLE_CONTINUE.equals(intent.getAction())) idleTouch();
        }
    };

    /** Vòng kiểm tra: cộng giờ video đang phát, tới hạn thì báo rồi dừng (xem IdleStop). */
    private final Runnable idleTick = new Runnable() {
        @Override
        public void run() {
            boolean playing = currentId != null && isPlayingNow();
            int event = idleStop.tick(SystemClock.elapsedRealtime(), playing);
            if (event == IdleStop.STOP) stopForIdle();
            else if (event == IdleStop.CANCEL) hideIdleWarning(true);
            else if (idleStop.warning()) syncIdleWarning();
            handler.postDelayed(this, idleStop.delayMs());
        }
    };

    /** Mọi lần chạm màn hình hoặc bấm phím trong app đều tính là còn người xem. */
    @Override
    public void onUserInteraction() {
        super.onUserInteraction();
        idleTouch();
    }

    /** Có người dùng tương tác: đếm lại từ 0, và bỏ lời nhắc nếu đang nhắc. */
    private void idleTouch() {
        if (idleStop != null && idleStop.touch()) hideIdleWarning(true);
    }

    /** Đang nhắc: trong app thì hiện thẻ trên video, ở app khác hoặc tắt màn hình thì hiện thông báo hệ thống. */
    private void syncIdleWarning() {
        if (!idleStop.warning()) return;
        boolean inApp = resumed && currentId != null && playerScreen.getVisibility() == View.VISIBLE;
        if (inApp) {
            if (idleNotified) clearIdleNotification();
            showIdleBanner();
        } else {
            hideIdleBanner();
            if (!idleNotified) postIdleNotification(false);
        }
        float factor = idleStop.volumeFactor();
        if (factor < 1f) applySleepFade(factor);
    }

    /** Thôi nhắc (có người chạm, hoặc video đã dừng): tắt thẻ, thông báo, trả âm lượng. */
    private void hideIdleWarning(boolean restoreVolume) {
        hideIdleBanner();
        clearIdleNotification();
        // Hẹn giờ ngủ thủ công cũng đang nhỏ dần thì để nó tự trả
        if (restoreVolume && !(sleepMode == SLEEP_MINUTES && sleepLeftMs() <= SLEEP_FADE_MS)) restoreSleepVolume();
    }

    private void stopForIdle() {
        hideIdleBanner();
        stopPlaybackForSleep(false, "Đã dừng video vì phát " + sleepMinutesLabel(idleStopMinutes)
                + " liên tục không chạm màn hình");
        postIdleNotification(true);
    }

    private void buildIdleBanner() {
        idleBanner = row(this);
        idleBanner.setBackground(round(this, 0xE60B0F20, 16));
        idleBanner.setPadding(dp(16), dp(10), dp(10), dp(10));
        idleBanner.setMinimumWidth(dp(300));
        idleBanner.setClickable(true); // nuốt chạm, không để lọt xuống lớp cử chỉ của video
        LinearLayout texts = column(this);
        TextView title = label(this, "Bạn còn xem không?", 16, TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        idleBannerText = label(this, "", 13, DIM);
        texts.addView(title);
        texts.addView(idleBannerText);
        idleBanner.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        TextView keep = pill(this, "Tiếp tục xem", ACCENT, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                idleTouch();
            }
        });
        keep.setPadding(dp(16), 0, dp(16), 0);
        LinearLayout.LayoutParams keepParams = new LinearLayout.LayoutParams(-2, dp(40));
        keepParams.leftMargin = dp(12);
        idleBanner.addView(keep, keepParams);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        params.bottomMargin = dp(12);
        idleBanner.setVisibility(View.GONE);
        stage.addView(idleBanner, params);
    }

    private void showIdleBanner() {
        if (idleBanner == null) return;
        idleBannerText.setText("Video sẽ dừng sau " + time(idleStop.secondsLeft() * 1000));
        // Xem dọc: sát đáy video. Toàn màn hình: trên giữa, để không đè hàng điều khiển nổi ở đáy
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) idleBanner.getLayoutParams();
        int gravity = (fullscreen ? Gravity.TOP : Gravity.BOTTOM) | Gravity.CENTER_HORIZONTAL;
        if (params.gravity != gravity) {
            params.gravity = gravity;
            params.topMargin = fullscreen ? dp(56) : 0;
            params.bottomMargin = fullscreen ? 0 : dp(12);
            idleBanner.setLayoutParams(params);
        }
        idleBanner.setVisibility(View.VISIBLE);
    }

    private void hideIdleBanner() {
        if (idleBanner != null) idleBanner.setVisibility(View.GONE);
    }

    private void clearIdleNotification() {
        idleNotified = false;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(IDLE_NOTIFICATION_ID);
    }

    /** Thông báo hệ thống: {@code stopped} false là lời nhắc có nút Tiếp tục xem, true là "Đã dừng video". */
    private void postIdleNotification(boolean stopped) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return; // chưa cho phép thông báo: video vẫn dừng đúng giờ
        }
        try {
            nm.createNotificationChannel(new NotificationChannel(IDLE_CHANNEL_ID, "Nhắc dừng video khi ngủ quên",
                    NotificationManager.IMPORTANCE_DEFAULT));
            Intent open = new Intent(this, MainActivity.class);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent openPending = PendingIntent.getActivity(this, IDLE_NOTIFICATION_ID, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            String played = sleepMinutesLabel(idleStopMinutes);
            Notification.Builder builder = new Notification.Builder(this, IDLE_CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_play)
                    .setContentIntent(openPending)
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(true);
            if (stopped) {
                builder.setContentTitle("Đã dừng video")
                        .setContentText("Phát " + played + " liên tục không chạm màn hình. Đã lưu vị trí xem.");
            } else {
                Intent keepIntent = new Intent(ACTION_IDLE_CONTINUE).setPackage(getPackageName());
                PendingIntent keepPending = PendingIntent.getBroadcast(this, IDLE_NOTIFICATION_ID, keepIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                builder.setContentTitle("Bạn còn xem không?")
                        .setContentText("Đã phát " + played + " liên tục mà không chạm màn hình. Video sẽ dừng sau 1 phút.")
                        .addAction(new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_play),
                                "Tiếp tục xem", keepPending).build());
            }
            nm.notify(IDLE_NOTIFICATION_ID, builder.build());
            idleNotified = !stopped;
        } catch (RuntimeException ignored) {
            // thông báo chỉ là phần thêm: lỗi hệ thống thì video vẫn dừng đúng giờ
        }
    }

    /** Áp lại cài đặt tự dừng (đổi số phút, bật tắt): đếm lại từ đầu. */
    private void applyIdleSettings() {
        idleStop.setMinutes(idleStopOn ? idleStopMinutes : 0);
        hideIdleWarning(true);
    }

    private void setIdleOn(boolean on) {
        idleStopOn = on;
        prefs.edit().putBoolean(KEY_IDLE_STOP_ON, on).apply();
        applyIdleSettings();
        refreshSettings();
        toast(on ? "Tự dừng khi ngủ quên: BẬT (" + sleepMinutesLabel(idleStopMinutes) + ")"
                : "Tự dừng khi ngủ quên: TẮT");
    }

    private void setIdleMinutes(int minutes) {
        idleStopMinutes = IdleStop.clampMinutes(minutes);
        idleStopOn = true;
        prefs.edit().putBoolean(KEY_IDLE_STOP_ON, true).putInt(KEY_IDLE_STOP_MINUTES, idleStopMinutes).apply();
        applyIdleSettings();
        refreshSettings();
        toast("Sẽ tự dừng khi phát " + sleepMinutesLabel(idleStopMinutes) + " liên tục mà không chạm màn hình");
    }

    private void askIdleMinutes() {
        final List<String> labels = new ArrayList<String>();
        final List<Integer> values = new ArrayList<Integer>(); // 0 là tắt, -2 là tự nhập, còn lại là số phút
        labels.add("Tắt");
        values.add(0);
        int checked = idleStopOn ? -1 : 0;
        for (int m : IdleStop.CHOICES) {
            labels.add(sleepMinutesLabel(m) + (m == IdleStop.DEFAULT_MINUTES ? " (mặc định)" : ""));
            values.add(m);
            if (idleStopOn && m == idleStopMinutes) checked = values.size() - 1;
        }
        labels.add("Nhập số phút…");
        values.add(-2);
        new AlertDialog.Builder(this)
                .setTitle("Tự dừng sau bao lâu?")
                .setSingleChoiceItems(labels.toArray(new String[0]), checked, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        dialog.dismiss();
                        int v = values.get(which);
                        if (v == 0) setIdleOn(false);
                        else if (v == -2) askIdleCustom();
                        else setIdleMinutes(v);
                    }
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void askIdleCustom() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint("Số phút (" + IdleStop.MIN_MINUTES + " đến " + IdleStop.MAX_MINUTES + ")");
        input.setSingleLine(true);
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(dp(20), dp(8), dp(20), 0);
        wrap.addView(input);
        new AlertDialog.Builder(this)
                .setTitle("Tự dừng sau bao nhiêu phút?")
                .setView(wrap)
                .setPositiveButton("Đặt", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        int minutes = IdleStop.parseMinutes(input.getText().toString());
                        if (minutes < 0) {
                            toast("Hãy nhập số phút từ " + IdleStop.MIN_MINUTES + " đến " + IdleStop.MAX_MINUTES);
                            return;
                        }
                        setIdleMinutes(minutes);
                    }
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    // ---------------------------------------------------------------- màn hình Cài đặt (nút bánh răng)

    private boolean settingsOpen() {
        return settingsScreen != null && settingsScreen.getVisibility() == View.VISIBLE;
    }

    private void showSettings() {
        refreshSettings();
        settingsScroll.scrollTo(0, 0);
        settingsScreen.setVisibility(View.VISIBLE);
    }

    private void hideSettings() {
        if (settingsScreen != null) settingsScreen.setVisibility(View.GONE);
    }

    private LinearLayout buildSettings() {
        LinearLayout screen = column(this);
        screen.setBackground(new GlassBackground());
        screen.setClickable(true); // nuốt chạm, không cho lọt xuống trang chủ phía sau

        LinearLayout top = row(this);
        top.setPadding(dp(14), dp(14), dp(14), dp(6));
        top.addView(icon(this, R.drawable.ic_back, PANEL, "Quay lại", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hideSettings();
            }
        }), size(this, 40, 40, 0));
        TextView title = label(this, "Cài đặt", 22, TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(title, size(this, -2, -2, 12));
        screen.addView(top);

        settingsScroll = new ScrollView(this);
        settingsScroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = column(this);
        content.setPadding(dp(14), dp(6), dp(14), dp(24));
        settingsScroll.addView(content, new FrameLayout.LayoutParams(-1, -2));
        screen.addView(settingsScroll, new LinearLayout.LayoutParams(-1, 0, 1));

        content.addView(settingsSection("NGỦ QUÊN"));
        LinearLayout sleepCard = settingsCard();
        setIdleSwitch = new ToggleSwitch(this);
        setIdleRow = settingsRow("Tự dừng khi ngủ quên",
                "Video phát liên tục mà không chạm màn hình thì báo rồi dừng. Chỉ đếm giờ video đang phát.",
                setIdleSwitch, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setIdleOn(!idleStopOn);
                    }
                });
        sleepCard.addView(setIdleRow);
        sleepCard.addView(settingsDivider());
        setIdleValue = label(this, "", 15, DIM);
        setMinutesRow = settingsRow("Dừng sau", null, setIdleValue, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askIdleMinutes();
            }
        });
        sleepCard.addView(setMinutesRow);
        content.addView(sleepCard, settingsCardParams());

        content.addView(settingsSection("PHÁT VIDEO"));
        LinearLayout playCard = settingsCard();
        setAutoNextSwitch = new ToggleSwitch(this);
        setAutoNextRow = settingsRow("Tự phát video tiếp theo", null, setAutoNextSwitch, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleAutoNext();
                refreshSettings();
            }
        });
        playCard.addView(setAutoNextRow);
        playCard.addView(settingsDivider());
        setCountdownSwitch = new ToggleSwitch(this);
        setCountdownRow = settingsRow("Đếm ngược trước khi sang tập", "Hết tập thì đếm 5 giây, có nút Hủy, rồi mới tự phát tập sau. Chạy nền hoặc tắt màn hình thì chuyển luôn.", setCountdownSwitch, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                countdownOn = !countdownOn;
                prefs.edit().putBoolean(KEY_COUNTDOWN, countdownOn).apply();
                if (!countdownOn) cancelAutoNextCountdown();
                refreshSettings();
            }
        });
        playCard.addView(setCountdownRow);
        playCard.addView(settingsDivider());
        setBgSwitch = new ToggleSwitch(this);
        setBgRow = settingsRow("Chạy nền YouTube", null, setBgSwitch, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleYtBackgroundPlay();
                refreshSettings();
            }
        });
        playCard.addView(setBgRow);
        content.addView(playCard, settingsCardParams());

        content.addView(settingsSection("THƯ VIỆN"));
        LinearLayout libraryCard = settingsCard();
        setGroupSwitch = new ToggleSwitch(this);
        setGroupRow = settingsRow("Gộp các tập cùng bộ phim", null, setGroupSwitch, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleLibraryGroup();
                refreshSettings();
            }
        });
        libraryCard.addView(setGroupRow);
        libraryCard.addView(settingsDivider());
        setNewEpSwitch = new ToggleSwitch(this);
        setNewEpRow = settingsRow("Báo tập mới của phim đang xem dở", "Mở app thì tự tìm tập mới của vài bộ bạn xem gần đây (tối đa mỗi 6 giờ một lần, có dùng mạng).", setNewEpSwitch, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                newEpOn = !newEpOn;
                prefs.edit().putBoolean(KEY_NEW_EP, newEpOn).apply();
                renderNewEpisodes();
                if (newEpOn) maybeCheckNewEpisodes(false);
                refreshSettings();
            }
        });
        libraryCard.addView(setNewEpRow);
        libraryCard.addView(settingsDivider());
        libraryCard.addView(settingsRow("Kiểm tra tập mới ngay", null, label(this, "›", 15, DIM), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                maybeCheckNewEpisodes(true);
            }
        }));
        content.addView(libraryCard, settingsCardParams());

        content.addView(settingsSection("ỨNG DỤNG"));
        LinearLayout appCard = settingsCard();
        setYtAccountValue = label(this, "", 15, DIM);
        appCard.addView(settingsRow("Tài khoản YouTube", null, setYtAccountValue, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openYtLoginDialog();
            }
        }));
        appCard.addView(settingsDivider());
        appCard.addView(settingsRow("Sao lưu", null, label(this, "›", 22, DIM), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askBackup();
            }
        }));
        appCard.addView(settingsDivider());
        setUpdateValue = label(this, "", 15, DIM);
        appCard.addView(settingsRow("Cập nhật", null, setUpdateValue, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Updater.check(MainActivity.this, true);
            }
        }));
        appCard.addView(settingsDivider());
        setCutSwitch = new ToggleSwitch(this);
        appCard.addView(settingsRow("Cắt mốc quảng cáo", "Bỏ mốc chèn quảng cáo của YouTube, áp dụng từ video kế tiếp", setCutSwitch, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleYtCut();
                refreshSettings();
            }
        }));
        appCard.addView(settingsDivider());
        appCard.addView(settingsRow("Nghe nền bị tắt giữa chừng?", "Cách giữ app chạy nền ổn định trên máy của bạn", label(this, "›", 22, DIM), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showBackgroundGuide(false);
            }
        }));
        appCard.addView(settingsDivider());
        setBgLowSwitch = new ToggleSwitch(this);
        appCard.addView(settingsRow("Giảm chất lượng khi nghe nền", "Nghe nền thì hạ hình xuống thấp nhất để đỡ tốn data, quay lại app thì trả về như cũ", setBgLowSwitch, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleBgLow();
                refreshSettings();
            }
        }));
        appCard.addView(settingsDivider());
        setBlueSwitch = new ToggleSwitch(this);
        appCard.addView(settingsRow("Lọc ánh sáng xanh", "Phủ màu ấm lên cả app cho đỡ chói mắt buổi tối. Chỉ có tác dụng trong Mốc Video, hình sẽ ngả vàng và hơi tối", setBlueSwitch, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleBlueLight();
                refreshSettings();
            }
        }));
        setBlueSliderRow = row(this);
        setBlueSliderRow.setGravity(Gravity.CENTER_VERTICAL);
        setBlueSliderRow.setPadding(dp(16), 0, dp(16), dp(12));
        setBlueSeek = new SeekBar(this);
        setBlueSeek.setMax(BlueLight.MAX_LEVEL);
        setBlueSeek.setProgress(blueLightLevel);
        android.content.res.ColorStateList blueTint = android.content.res.ColorStateList.valueOf(ACCENT);
        setBlueSeek.setProgressTintList(blueTint);
        setBlueSeek.setThumbTintList(blueTint);
        setBlueSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (!fromUser) return;
                setBlueLightLevel(value, false); // áp dụng ngay để xem thử khi đang kéo
                setBlueValue.setText(BlueLight.label(value));
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                setBlueLightLevel(bar.getProgress(), true);
            }
        });
        setBlueSliderRow.addView(setBlueSeek, new LinearLayout.LayoutParams(0, -2, 1));
        setBlueValue = label(this, BlueLight.label(blueLightLevel), 15, DIM);
        setBlueValue.setMinWidth(dp(48));
        setBlueValue.setGravity(Gravity.END);
        LinearLayout.LayoutParams blueValueParams = new LinearLayout.LayoutParams(-2, -2);
        blueValueParams.leftMargin = dp(12);
        setBlueSliderRow.addView(setBlueValue, blueValueParams);
        setBlueSliderRow.setVisibility(blueLightOn ? View.VISIBLE : View.GONE);
        appCard.addView(setBlueSliderRow);
        if (Updater.isDemoBuild(this)) {
            appCard.addView(settingsDivider());
            setWarmSwitch = new ToggleSwitch(this);
            appCard.addView(settingsRow("Khởi động sẵn YouTube", "Chỉ có ở bản thử, áp dụng từ lần mở app sau", setWarmSwitch, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    toggleYtWarm();
                    refreshSettings();
                }
            }));
            appCard.addView(settingsDivider());
            setUsageValue = label(this, "", 15, DIM);
            appCard.addView(settingsRow("Đo pin và data", "Chỉ có ở bản thử. Bấm để bắt đầu hoặc dừng đo", setUsageValue, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    toggleUsageMeter();
                }
            }));
            appCard.addView(settingsDivider());
            appCard.addView(settingsRow("Nhật ký chẩn đoán", "Chỉ có ở bản thử", label(this, "›", 22, DIM), new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showDiagLog();
                }
            }));
        }
        content.addView(appCard, settingsCardParams());

        TextView note = label(this, "Mặc định: tự dừng BẬT, " + IdleStop.DEFAULT_MINUTES + " phút.", 13, DIM);
        note.setPadding(dp(6), 0, 0, 0);
        content.addView(note);
        return screen;
    }

    // ---------------------------------------------------------------- hướng dẫn giữ app nghe nền

    /** Lần mở đầu tiên sau khi cài mới thì hiện hộp hướng dẫn một lần. Máy cập nhật từ bản cũ không hiện (đã có mục ở Cài đặt). */
    private void maybeShowBackgroundTip() {
        if (prefs.getBoolean(KEY_BG_TIP_SEEN, false)) return;
        prefs.edit().putBoolean(KEY_BG_TIP_SEEN, true).apply(); // chỉ xét một lần, hiện hay không cũng vậy
        boolean fresh;
        try {
            android.content.pm.PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            fresh = BackgroundTips.isFreshInstall(info.firstInstallTime, info.lastUpdateTime);
        } catch (Exception e) {
            fresh = false;
        }
        if (fresh) showBackgroundGuide(true);
    }

    /** firstRun: hộp ngắn (vài bước đầu) ở lần mở đầu; không thì là màn hướng dẫn đủ bước ở Cài đặt. */
    private void showBackgroundGuide(boolean firstRun) {
        BackgroundTips.Brand brand = BackgroundTips.detect(Build.MANUFACTURER, Build.BRAND);
        List<String> steps = firstRun ? BackgroundTips.dialogSteps(brand) : BackgroundTips.steps(brand);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20), dp(8), dp(20), dp(4));
        TextView intro = label(this, BackgroundTips.intro(brand), 14, TEXT);
        intro.setPadding(0, 0, 0, dp(12));
        body.addView(intro);
        for (int i = 0; i < steps.size(); i++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            TextView number = label(this, String.valueOf(i + 1), 13, 0xffffffff);
            number.setTypeface(Typeface.DEFAULT_BOLD);
            number.setGravity(Gravity.CENTER);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(ACCENT);
            number.setBackground(circle);
            row.addView(number, new LinearLayout.LayoutParams(dp(24), dp(24)));
            TextView text = label(this, steps.get(i), 14, TEXT);
            LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(0, -2, 1);
            textParams.leftMargin = dp(12);
            row.addView(text, textParams);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
            rowParams.bottomMargin = dp(10);
            body.addView(row, rowParams);
        }
        TextView foot = label(this, firstRun
                ? "Xem lại bất cứ lúc nào ở Cài đặt, mục \"Nghe nền bị tắt giữa chừng?\". Tên mục có thể khác chút tùy phiên bản hệ thống."
                : "Tên mục có thể khác chút tùy phiên bản hệ thống. Làm xong, thử nghe nền 10 phút khi tắt màn hình.", 12, DIM);
        foot.setPadding(0, dp(4), 0, 0);
        body.addView(foot);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body);
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(firstRun ? "Để nghe nền không bị tắt giữa chừng" : "Giữ app nghe nền ổn định")
                .setView(scroll)
                .setPositiveButton("Mở cài đặt của app", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        openAppDetailsSettings();
                    }
                })
                .setNegativeButton(firstRun ? "Đã hiểu" : "Đóng", null);
        if (!firstRun) {
            builder.setNeutralButton("Mở danh sách tối ưu pin", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    openBatteryOptimizationList();
                }
            });
        }
        builder.show();
    }

    /** Trang thông tin app của hệ thống (có Pin, Tự khởi động...). Chỉ dùng màn hình chuẩn của Android. */
    private void openAppDetailsSettings() {
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            toast("Không mở được cài đặt của app");
        }
    }

    /** Danh sách ứng dụng được bỏ tối ưu pin của hệ thống. */
    private void openBatteryOptimizationList() {
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        } catch (Exception e) {
            openAppDetailsSettings();
        }
    }

    // ---------------------------------------------------------------- đo pin, thời gian và data (bản thử)

    /** Vòng lấy mẫu định kỳ khi đang đo; còn lấy mẫu ngay lúc đổi hiện/nền, bật/tắt màn hình, đổi mạng. */
    private final Runnable usageTick = new Runnable() {
        @Override
        public void run() {
            if (!USAGE_METER.isRunning()) return;
            usageSample();
            handler.postDelayed(this, USAGE_TICK_MS);
        }
    };

    private final Runnable usageSampleRunnable = new Runnable() {
        @Override
        public void run() {
            usageSample();
        }
    };

    private final BroadcastReceiver usageScreenReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            usageSample();
        }
    };

    /** Bấm ở Cài đặt: chưa đo thì bắt đầu; đang đo thì dừng, ghi kết quả vào nhật ký và mở nhật ký luôn. */
    private void toggleUsageMeter() {
        if (USAGE_METER.isRunning()) {
            stopUsageMeter(null);
            refreshSettings();
            toast("Đã dừng đo, kết quả ở Nhật ký chẩn đoán");
            showDiagLog();
        } else {
            startUsageMeter();
            refreshSettings();
            toast("Bắt đầu đo. Cứ dùng như bình thường, quay lại đây để dừng");
        }
    }

    private void startUsageMeter() {
        if (!Updater.isDemoBuild(this) || USAGE_METER.isRunning()) return;
        USAGE_METER.start(System.currentTimeMillis(), usageReadSample());
        usageListen(true);
        handler.removeCallbacks(usageTick);
        handler.postDelayed(usageTick, USAGE_TICK_MS);
        USAGE_LOG.add(System.currentTimeMillis(), "Bắt đầu đo.");
    }

    private void stopUsageMeter(String note) {
        if (!USAGE_METER.isRunning()) return;
        USAGE_METER.sample(usageReadSample());
        String report = USAGE_METER.stop(java.util.TimeZone.getDefault(), note);
        USAGE_LOG.add(System.currentTimeMillis(), report);
        usageListen(false);
        handler.removeCallbacks(usageTick);
    }

    /** Màn hình bị dựng lại (xoay, đổi cỡ chữ...) giữa lúc đang đo: nghe lại và chạy tiếp, không mất số liệu. */
    private void resumeUsageMeterAfterRebuild() {
        if (!Updater.isDemoBuild(this) || !USAGE_METER.isRunning()) return;
        usageListen(true);
        handler.removeCallbacks(usageTick);
        handler.postDelayed(usageTick, USAGE_TICK_MS);
        usageSample();
    }

    private void usageSample() {
        if (!USAGE_METER.isRunning()) return;
        UsageMeter.Sample s = usageReadSample();
        USAGE_METER.sample(s);
        if (USAGE_METER.milestoneDue(s.atMs)) {
            USAGE_METER.milestoneDone(s.atMs);
            USAGE_LOG.add(System.currentTimeMillis(), USAGE_METER.compactLine());
        }
    }

    /** Nghe bật/tắt màn hình và đổi mạng để lấy mẫu đúng lúc trạng thái đổi. */
    private void usageListen(boolean on) {
        try {
            if (on && !usageScreenListening) {
                IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_ON);
                f.addAction(Intent.ACTION_SCREEN_OFF);
                if (Build.VERSION.SDK_INT >= 33) registerReceiver(usageScreenReceiver, f, RECEIVER_NOT_EXPORTED_FLAG);
                else registerReceiver(usageScreenReceiver, f);
                usageScreenListening = true;
            } else if (!on && usageScreenListening) {
                unregisterReceiver(usageScreenReceiver);
                usageScreenListening = false;
            }
        } catch (RuntimeException ignored) {
        }
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return;
            if (on && usageNetCallback == null) {
                usageNetCallback = new ConnectivityManager.NetworkCallback() {
                    @Override
                    public void onAvailable(Network network) {
                        handler.post(usageSampleRunnable);
                    }

                    @Override
                    public void onLost(Network network) {
                        handler.post(usageSampleRunnable);
                    }

                    @Override
                    public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                        handler.post(usageSampleRunnable);
                    }
                };
                cm.registerDefaultNetworkCallback(usageNetCallback);
            } else if (!on && usageNetCallback != null) {
                ConnectivityManager.NetworkCallback cb = usageNetCallback;
                usageNetCallback = null;
                cm.unregisterNetworkCallback(cb);
            }
        } catch (RuntimeException e) {
            usageNetCallback = null; // thiếu quyền hoặc hệ thống từ chối: vẫn đo được, chỉ không biết đổi mạng ngay lúc đó
        }
    }

    /** Đọc số liệu hiện tại của máy. Mỗi nhóm đọc riêng, nhóm nào lỗi thì để "không biết". */
    private UsageMeter.Sample usageReadSample() {
        UsageMeter.Sample s = new UsageMeter.Sample();
        s.atMs = SystemClock.elapsedRealtime();
        try {
            int uid = android.os.Process.myUid();
            long rx = TrafficStats.getUidRxBytes(uid);
            long tx = TrafficStats.getUidTxBytes(uid);
            s.rxBytes = rx == TrafficStats.UNSUPPORTED ? -1 : rx;
            s.txBytes = tx == TrafficStats.UNSUPPORTED ? -1 : tx;
        } catch (RuntimeException ignored) {
        }
        s.net = usageNetType();
        try {
            Intent b = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (b != null) {
                int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                if (level >= 0 && scale > 0) s.pct = Math.round(level * 100f / scale);
                s.charging = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
            }
        } catch (RuntimeException ignored) {
        }
        try {
            BatteryManager bm = (BatteryManager) getSystemService(Context.BATTERY_SERVICE);
            if (bm != null) {
                int counter = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
                if (counter > 0) s.chargeUah = counter;
            }
        } catch (RuntimeException ignored) {
        }
        boolean screenOn = true;
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm != null) screenOn = pm.isInteractive();
        } catch (RuntimeException ignored) {
        }
        s.state = UsageMeter.stateOf(resumed, screenOn);
        s.playing = currentId != null && isPlayingNow();
        return s;
    }

    private int usageNetType() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return UsageMeter.NET_NONE;
            Network n = cm.getActiveNetwork();
            if (n == null) return UsageMeter.NET_NONE;
            NetworkCapabilities c = cm.getNetworkCapabilities(n);
            if (c == null) return UsageMeter.NET_NONE;
            if (c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return UsageMeter.NET_WIFI;
            if (c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return UsageMeter.NET_MOBILE;
            return UsageMeter.NET_OTHER;
        } catch (RuntimeException e) {
            return UsageMeter.NET_NONE;
        }
    }

    /** Hộp thoại xem, sao chép và xóa nhật ký chẩn đoán (bản thử). */
    private void showDiagLog() {
        String text = DIAG_LOG.dump(java.util.TimeZone.getDefault());
        String open = OPEN_LOG.dump(java.util.TimeZone.getDefault());
        String anomalies = ANOM_LOG.dump(java.util.TimeZone.getDefault());
        if (!open.isEmpty()) text = "NHẬT KÝ YOUTUBE: MỞ VIDEO, QUẢNG CÁO, LỊCH SỬ (mới nhất ở trên)\n" + open + (text.isEmpty() ? "" : "\n\nNHẬT KÝ KHÁC\n" + text);
        if (!anomalies.isEmpty()) text = "SỰ KIỆN KHI XEM (mới nhất ở trên; dòng có [!] là bất thường)\n" + anomalies + (text.isEmpty() ? "" : "\n\n" + text);
        usageSample();
        String usageNow = USAGE_METER.isRunning() ? USAGE_METER.report(java.util.TimeZone.getDefault()) : "";
        String usageOld = USAGE_LOG.dump(java.util.TimeZone.getDefault());
        if (!usageNow.isEmpty() || !usageOld.isEmpty()) {
            text = "ĐO PIN VÀ DATA (kết quả mới nhất ở trên)\n" + (usageNow.isEmpty() ? "" : usageNow + "\n\n")
                    + usageOld + (text.isEmpty() ? "" : "\n\n" + text);
        }
        final String shown = text.isEmpty() ? "Chưa có dòng nào. Khi video bị dừng hoặc app tự xử lý, dòng chẩn đoán sẽ hiện ở đây." : text;
        TextView body = label(this, shown, 13, TEXT);
        body.setTextIsSelectable(true);
        body.setPadding(dp(18), dp(8), dp(18), dp(8));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body);
        new AlertDialog.Builder(this)
                .setTitle("Nhật ký chẩn đoán")
                .setView(scroll)
                .setPositiveButton("Sao chép", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        ClipboardManager clip = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                        if (clip != null) clip.setPrimaryClip(ClipData.newPlainText("Nhật ký chẩn đoán", shown));
                        toast("Đã sao chép nhật ký");
                    }
                })
                .setNeutralButton("Xóa", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        DIAG_LOG.clear();
                        OPEN_LOG.clear();
                        ANOM_LOG.clear();
                        USAGE_LOG.clear();
                    }
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private TextView settingsSection(String text) {
        TextView view = label(this, text, 12, DIM);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setLetterSpacing(0.08f);
        view.setPadding(dp(6), dp(12), 0, dp(6));
        return view;
    }

    private LinearLayout settingsCard() {
        LinearLayout card = column(this);
        card.setBackground(round(this, PANEL, 16));
        return card;
    }

    private LinearLayout.LayoutParams settingsCardParams() {
        return new LinearLayout.LayoutParams(-1, -2);
    }

    private View settingsDivider() {
        View line = new View(this);
        line.setBackgroundColor(0x30FFFFFF);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, 1);
        params.leftMargin = dp(16);
        params.rightMargin = dp(16);
        line.setLayoutParams(params);
        return line;
    }

    /** Một hàng cài đặt: tên (và dòng giải thích) bên trái, công tắc hoặc giá trị bên phải; cả hàng là vùng bấm. */
    private LinearLayout settingsRow(String title, String description, View right, View.OnClickListener click) {
        LinearLayout line = row(this);
        line.setPadding(dp(16), dp(12), dp(16), dp(12));
        line.setMinimumHeight(dp(56));
        line.setBackground(pressable(this, Color.TRANSPARENT, 16));
        LinearLayout texts = column(this);
        texts.addView(label(this, title, 17, TEXT));
        if (description != null) {
            TextView detail = label(this, description, 13, DIM);
            detail.setPadding(0, dp(3), 0, 0);
            texts.addView(detail);
        }
        line.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams rightParams = new LinearLayout.LayoutParams(-2, -2);
        rightParams.leftMargin = dp(12);
        line.addView(right, rightParams);
        line.setOnClickListener(click);
        return line;
    }

    /** Đọc lại trạng thái hiện tại vào màn hình Cài đặt (gọi lúc mở và sau mỗi lần đổi). */
    private void refreshSettings() {
        if (settingsScreen == null) return;
        setIdleSwitch.setChecked(idleStopOn);
        setIdleValue.setText(sleepMinutesLabel(idleStopMinutes) + "   ›");
        setMinutesRow.setAlpha(idleStopOn ? 1f : 0.5f);
        setAutoNextSwitch.setChecked(autoNext);
        setBgSwitch.setChecked(ytBgPlayEnabled);
        setGroupSwitch.setChecked(libraryGroupEnabled);
        if (setCountdownSwitch != null) setCountdownSwitch.setChecked(countdownOn);
        if (setNewEpSwitch != null) setNewEpSwitch.setChecked(newEpOn);
        if (setWarmSwitch != null) setWarmSwitch.setChecked(ytWarmEnabled);
        if (setBgLowSwitch != null) setBgLowSwitch.setChecked(ytBgLowEnabled);
        if (setBlueSwitch != null) setBlueSwitch.setChecked(blueLightOn);
        if (setBlueSliderRow != null) {
            setBlueSliderRow.setVisibility(blueLightOn ? View.VISIBLE : View.GONE);
            setBlueSeek.setProgress(blueLightLevel);
            setBlueValue.setText(BlueLight.label(blueLightLevel));
        }
        if (setCutSwitch != null) setCutSwitch.setChecked(ytCutEnabled);
        if (setUsageValue != null) {
            boolean measuring = USAGE_METER.isRunning();
            setUsageValue.setText((measuring ? "Đang đo" : "Bắt đầu") + "   ›");
            setUsageValue.setTextColor(measuring ? 0xFF5CD68A : DIM);
        }
        describeSwitchRow(setIdleRow, "Tự dừng khi ngủ quên", idleStopOn);
        describeSwitchRow(setAutoNextRow, "Tự phát video tiếp theo", autoNext);
        describeSwitchRow(setBgRow, "Chạy nền YouTube", ytBgPlayEnabled);
        describeSwitchRow(setGroupRow, "Gộp các tập cùng bộ phim", libraryGroupEnabled);
        if (setCountdownRow != null) describeSwitchRow(setCountdownRow, "Đếm ngược trước khi sang tập", countdownOn);
        if (setNewEpRow != null) describeSwitchRow(setNewEpRow, "Báo tập mới của phim đang xem dở", newEpOn);
        boolean ytLoggedIn = YtExtractor.isLoggedIn();
        setYtAccountValue.setText((ytLoggedIn ? "Đã đăng nhập" : "Chưa đăng nhập") + "   ›");
        setYtAccountValue.setTextColor(ytLoggedIn ? 0xFF5CD68A : DIM);
        String ver = Updater.currentVersionName(this);
        String verLabel = ver.startsWith("v") || ver.startsWith("V") ? ver : "v" + ver;
        boolean hasUpdate = updateAvailableTag != null;
        setUpdateValue.setText((hasUpdate ? "Có bản mới " + updateAvailableTag : verLabel) + "   ›");
        setUpdateValue.setTextColor(hasUpdate ? 0xFFB9A6FF : DIM);
    }

    private static void describeSwitchRow(View row, String title, boolean on) {
        row.setContentDescription(title + (on ? ", đang bật" : ", đang tắt"));
    }

    // ---------------------------------------------------------------- báo tập mới của phim đang xem dở

    /** Lịch sử xem trong thư viện, kèm nền tảng (YouTube hay Facebook) suy từ link. */
    private List<NewEpisodes.Watched> watchedHistory() {
        List<NewEpisodes.Watched> out = new ArrayList<NewEpisodes.Watched>();
        for (Store.Item it : store.list()) {
            if (it.title == null || it.url == null) continue;
            out.add(new NewEpisodes.Watched(YtExtractor.findLink(it.url) != null ? "yt" : "fb", it.id, it.url, it.title,
                    it.updated));
        }
        return out;
    }

    /**
     * Kiểm tra tập mới của vài bộ phim đang xem dở. Tự động thì tối đa mỗi 6 giờ một lần và chỉ khi bật trong Cài đặt;
     * force (nút "Kiểm tra tập mới ngay") thì chạy luôn và báo kết quả.
     */
    private void maybeCheckNewEpisodes(final boolean force) {
        if (newEpStore == null || store == null) return;
        if (!newEpOn && !force) return;
        if (newEpChecking) {
            if (force) toast("Đang kiểm tra, đợi một chút…");
            return;
        }
        final long now = System.currentTimeMillis();
        if (!force && !NewEpisodes.due(prefs.getLong(KEY_NEW_EP_LAST, 0), now)) {
            renderNewEpisodes();
            return;
        }
        final List<NewEpisodes.Followed> followed = NewEpisodes.followed(watchedHistory(), now, NewEpisodes.MAX_SERIES);
        if (followed.isEmpty()) {
            prefs.edit().putLong(KEY_NEW_EP_LAST, now).apply();
            renderNewEpisodes();
            if (force) toast("Chưa có bộ phim nào đang xem dở (cần xem video có ghi số tập trong vòng 30 ngày)");
            return;
        }
        newEpChecking = true;
        if (force) toast("Đang kiểm tra " + followed.size() + " bộ phim…");
        new Thread() {
            @Override
            public void run() {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                int ok = 0;
                for (NewEpisodes.Followed f : followed) {
                    List<FbExtractor.RelatedItem> found = "yt".equals(f.platform) ? YtExtractor.findNewer(f.title)
                            : FbExtractor.findNewer(f.title);
                    if (found == null) continue; // lỗi mạng: giữ nguyên thẻ cũ, không coi là hết tập mới
                    newEpStore.record(f.key, NewEpisodes.evaluate(f, found, now));
                    ok++;
                }
                final int checked = ok;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        newEpChecking = false;
                        if (checked > 0) prefs.edit().putLong(KEY_NEW_EP_LAST, now).apply(); // lỗi hết thì lần mở sau thử lại
                        if (isFinishing()) return;
                        renderNewEpisodes();
                        if (force) {
                            int n = newEpStore.visible(followed).size();
                            toast(checked == 0 ? "Không kiểm tra được, xem lại kết nối mạng"
                                    : n > 0 ? "Có tập mới ở " + n + " bộ phim, xem ở trang chủ" : "Chưa có tập mới");
                        }
                    }
                });
            }
        }.start();
    }

    /** Vẽ các thẻ "Phim X có tập N mới" ở trang chủ từ các thẻ đã lưu (bỏ thẻ đã xem hoặc đã ẩn). */
    private void renderNewEpisodes() {
        if (newEpBox == null || newEpStore == null || store == null) return;
        newEpBox.removeAllViews();
        if (!newEpOn) {
            newEpBox.setVisibility(View.GONE);
            return;
        }
        List<NewEpisodes.Followed> followed = NewEpisodes.followed(watchedHistory(), System.currentTimeMillis(),
                NewEpisodes.MAX_SERIES);
        List<NewEpisodes.Alert> alerts = newEpStore.visible(followed);
        newEpBox.setVisibility(alerts.isEmpty() ? View.GONE : View.VISIBLE);
        for (final NewEpisodes.Alert a : alerts) {
            LinearLayout card = row(this);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(14), dp(10), dp(8), dp(10));
            card.setBackground(pressable(this, PANEL, 14));
            card.setClickable(true);
            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openEpisodeNow(a.nextUrl, a.nextTitle);
                }
            });
            LinearLayout texts = column(this);
            TextView head = label(this, a.message(), 14, TEXT);
            head.setTypeface(Typeface.DEFAULT_BOLD);
            texts.addView(head);
            texts.addView(label(this, "Bấm để xem tập " + a.nextEpisode, 12, DIM));
            card.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
            TextView hide = pill(this, "✕", Color.TRANSPARENT, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    newEpStore.dismiss(a.key);
                    renderNewEpisodes();
                }
            });
            hide.setContentDescription("Ẩn thông báo này");
            card.addView(hide, size(this, -2, 36, 4));
            newEpBox.addView(card, spaced(6));
        }
    }

    /** Mở một tập theo link của nó (YouTube hay Facebook). */
    private void openEpisodeNow(String url, String title) {
        if (url == null || url.isEmpty()) return;
        String yt = YtExtractor.findLink(url);
        if (yt != null) {
            activeTab = "yt";
            updateTabVisuals();
            openYouTubeNow(yt, title);
        } else {
            openLink(url);
        }
    }

    private void toggleLibraryGroup() {
        libraryGroupEnabled = !libraryGroupEnabled;
        prefs.edit().putBoolean(KEY_LIBRARY_GROUP, libraryGroupEnabled).apply();
        refreshLibrary();
    }

    // ---------------------------------------------------------------- hẹn giờ ngủ

    private static String sleepMinutesLabel(int minutes) {
        if (minutes < 60) return minutes + " phút";
        int h = minutes / 60, m = minutes % 60;
        return m == 0 ? h + " giờ" : h + " giờ " + m + " phút";
    }

    private long sleepLeftMs() {
        return Math.max(0, sleepDeadline - SystemClock.elapsedRealtime());
    }

    private void askSleep() {
        if (currentId == null) return;
        final List<String> labels = new ArrayList<String>();
        final List<Integer> values = new ArrayList<Integer>(); // -1 tắt, 0 hết video, -2 tự nhập, còn lại là số phút
        if (sleepMode != SLEEP_NONE) {
            labels.add("Tắt hẹn giờ");
            values.add(-1);
        }
        labels.add("Khi hết video này");
        values.add(0);
        for (int m : SLEEP_CHOICES) {
            labels.add(sleepMinutesLabel(m));
            values.add(m);
        }
        labels.add("Nhập số phút…");
        values.add(-2);
        String title = "Hẹn giờ ngủ";
        if (sleepMode == SLEEP_MINUTES) title += " (còn " + time((int) Math.min(Integer.MAX_VALUE, sleepLeftMs() + 999)) + ")";
        else if (sleepMode == SLEEP_END) title += " (dừng khi hết video)";
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(labels.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        int v = values.get(which);
                        if (v == -1) cancelSleep(true);
                        else if (v == 0) setSleepAtEnd();
                        else if (v == -2) askSleepCustom();
                        else setSleepMinutes(v);
                    }
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void askSleepCustom() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint("Số phút (1 đến 600)");
        input.setSingleLine(true);
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(dp(20), dp(8), dp(20), 0);
        wrap.addView(input);
        new AlertDialog.Builder(this)
                .setTitle("Dừng sau bao nhiêu phút?")
                .setView(wrap)
                .setPositiveButton("Đặt", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        int minutes = 0;
                        try {
                            minutes = Integer.parseInt(input.getText().toString().trim());
                        } catch (NumberFormatException ignored) {
                        }
                        if (minutes < 1 || minutes > 600) {
                            toast("Hãy nhập số phút từ 1 đến 600");
                            return;
                        }
                        setSleepMinutes(minutes);
                    }
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void setSleepMinutes(int minutes) {
        disarmEndGuard();
        restoreSleepVolume();
        sleepMode = SLEEP_MINUTES;
        sleepDeadline = SystemClock.elapsedRealtime() + minutes * 60000L;
        handler.removeCallbacks(sleepTick);
        handler.post(sleepTick);
        updateSleepButton();
        toast("Sẽ dừng sau " + sleepMinutesLabel(minutes) + " (âm lượng nhỏ dần ở 30 giây cuối)");
    }

    private void setSleepAtEnd() {
        long total = usingYtWeb ? ytWebDurMs : (exoPlayer != null ? exoPlayer.getDuration() : 0);
        if (ready && total <= 0) {
            toast("Video này không có điểm kết thúc (có thể đang phát trực tiếp)");
            return;
        }
        handler.removeCallbacks(sleepTick);
        restoreSleepVolume();
        sleepMode = SLEEP_END;
        if (usingYtWeb) evalYtJs(JS_SLEEP_GUARD);
        updateSleepButton();
        toast("Sẽ dừng khi hết video này");
    }

    private void disarmEndGuard() {
        if (sleepMode == SLEEP_END && usingYtWeb) evalYtJs("window.__mocSleepEnd=0;");
    }

    /** Nhỏ âm lượng dần: factor 1 là như cũ, 0 là tắt tiếng. */
    private void applySleepFade(float factor) {
        sleepFading = true;
        if (usingYtWeb) {
            // Nhớ âm lượng gốc của trang một lần để trả lại đúng (YouTube có thể tự hạ âm lượng khi chuẩn hóa)
            evalYtJs("var v=document.querySelector('video');if(v){if(window.__mocVol===undefined)window.__mocVol=v.volume;"
                    + "v.volume=Math.max(0,Math.min(1,window.__mocVol*" + factor + "));}");
        } else if (exoPlayer != null) {
            exoPlayer.setVolume(factor);
        }
    }

    private void restoreSleepVolume() {
        if (!sleepFading) return;
        sleepFading = false;
        if (exoPlayer != null) exoPlayer.setVolume(1f);
        if (usingYtWeb) {
            evalYtJs("var v=document.querySelector('video');if(v&&window.__mocVol!==undefined)v.volume=window.__mocVol;"
                    + "window.__mocVol=undefined;");
        }
    }

    private void cancelSleep(boolean announce) {
        restoreSleepVolume();
        if (sleepMode == SLEEP_NONE) return;
        disarmEndGuard();
        sleepMode = SLEEP_NONE;
        handler.removeCallbacks(sleepTick);
        updateSleepButton();
        if (announce) toast("Đã tắt hẹn giờ ngủ");
    }

    /** Hết giờ hoặc hết video: dừng phát, lưu mốc, tắt thông báo nền để máy được ngủ. */
    private void fireSleep(boolean atEnd) {
        stopPlaybackForSleep(atEnd, atEnd ? "Video đã hết, đã dừng theo hẹn giờ" : "Hết giờ hẹn, đã dừng video");
    }

    /** Phần dừng chung của hẹn giờ ngủ và tự dừng khi ngủ quên. */
    private void stopPlaybackForSleep(boolean atEnd, String message) {
        if (usingYtWeb) {
            watch.appAction(SystemClock.elapsedRealtime(), atEnd ? "dừng vì hết video theo hẹn giờ" : "dừng theo hẹn giờ");
            ytWebUserPaused = true;
            evalYtJs("var v=document.querySelector('video');if(v)v.pause();");
            ytWebPlaying = false;
        } else if (exoPlayer != null && exoPlayer.isPlaying()) {
            exoPlayer.pause();
        }
        cancelSleep(false); // dừng rồi mới trả âm lượng, để lần phát sau không bị tắt tiếng
        savePosition();
        if (atEnd && currentId != null && ready) {
            seek(0); // xem hết rồi thì lần sau xem lại từ đầu (video đang dừng nên không tự phát)
        }
        syncPlayState(false, resumed);
        PlaybackService.stop(this);
        if (inBackgroundMode) {
            inBackgroundMode = false;
            handler.removeCallbacks(bgKeepAliveRunnable);
            if (usingYtWeb && ytWebPlayer != null) ytWebPlayer.onPause();
        }
        toast(message);
    }

    private final Runnable sleepTick = new Runnable() {
        @Override
        public void run() {
            if (sleepMode != SLEEP_MINUTES) return;
            long left = sleepLeftMs();
            if (left <= 0) {
                fireSleep(false);
                return;
            }
            updateSleepButton();
            long delay;
            if (left <= SLEEP_FADE_MS) {
                applySleepFade(left / (float) SLEEP_FADE_MS);
                delay = Math.min(left, 500);
            } else {
                // Tắt màn hình thì ngủ lâu hơn, nhưng vẫn dậy đúng lúc bắt đầu nhỏ dần
                delay = Math.min(resumed ? 1000 : 60000, left - SLEEP_FADE_MS);
            }
            handler.postDelayed(this, delay);
        }
    };

    private void updateSleepButton() {
        if (sleepButton == null) return;
        boolean on = sleepMode != SLEEP_NONE;
        String text = "Hẹn giờ";
        if (sleepMode == SLEEP_MINUTES) text = time((int) Math.min(Integer.MAX_VALUE, sleepLeftMs() + 999));
        else if (sleepMode == SLEEP_END) text = "Hết video";
        if (!text.contentEquals(sleepButton.getText())) sleepButton.setText(text);
        if (on != sleepShownOn) {
            sleepShownOn = on;
            sleepButton.setBackground(pressable(this, on ? ACCENT : PANEL, 20));
        }
    }

    // ---------------------------------------------------------------- chất lượng & tốc độ

    private String speedLabelFor(float speed) {
        for (int i = 0; i < SPEEDS.length; i++) {
            if (Math.abs(SPEEDS[i] - speed) < 0.01f) {
                return SPEED_LABELS[i];
            }
        }
        return "1x";
    }

    private void askQuality() {
        if (currentId == null) return;
        if (usingYtWeb) {
            askYtWebQuality();
            return;
        }
        if (playingLocal) {
            toast("Đang phát file đã tải về máy (chất lượng gốc)");
            return;
        }
        final FbExtractor.Video found = resolved.get(currentId);
        if (found == null) {
            toast("Đang tải thông tin chất lượng…");
            return;
        }
        final List<String> options = found.availableQualities();
        if (options.size() <= 1) {
            String cur = options.isEmpty() ? (selectedQuality != null ? selectedQuality : "HD") : options.get(0);
            toast("Video này chỉ có 1 mức chất lượng (" + cur + ")");
            return;
        }
        showControlsTemporarily(isPlayingNow());
        String[] labels = new String[options.size()];
        int checked = 0;
        for (int i = 0; i < options.size(); i++) {
            String q = options.get(i);
            if ("HD".equals(q)) labels[i] = "Chất lượng cao (HD)";
            else if ("SD".equals(q)) labels[i] = "Tiết kiệm dữ liệu (SD)";
            else labels[i] = q + (i == 0 ? " (Nét nhất)" : "");
            if (q.equals(selectedQuality)) checked = i;
        }
        new AlertDialog.Builder(this)
                .setTitle("Chất lượng phát trực tiếp")
                .setSingleChoiceItems(labels, checked, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        dialog.dismiss();
                        String chosen = options.get(which);
                        if (!chosen.equals(selectedQuality)) {
                            selectedQuality = chosen;
                            switchStreamQuality(found);
                        }
                    }
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void switchStreamQuality(FbExtractor.Video found) {
        boolean wasPlaying = ready && isPlayingNow();
        savePosition();
        stopPlayer();
        autoPlay = wasPlaying;
        playStream(found);
    }

    private void updateQualityBadge(String label) {
        if (qualityButton == null) return;
        if (usingYtWeb) {
            qualityButton.setAlpha(1f);
            qualityButton.setText(label != null ? label : "Tự động");
            return;
        }
        if (playingLocal) {
            qualityButton.setText("Gốc");
            qualityButton.setAlpha(0.6f);
            return;
        }
        qualityButton.setAlpha(1f);
        qualityButton.setText(label != null ? label : "HD");
    }

    /** Tốc độ người dùng đã chọn cho video này (không tính lúc đang giữ ngón để tua nhanh). */
    private float userSpeed() {
        return currentIsMusic ? musicSpeed : playbackSpeed;
    }

    private float effectiveSpeed() {
        return holdBoost ? HOLD_SPEED : userSpeed();
    }

    private String speedButtonText() {
        return speedLabelFor(userSpeed()) + (currentIsMusic ? " ♪" : "");
    }

    /** Đoán nhạc hay phim/truyện cho video đang xem (người dùng đã chọn tay thì theo lựa chọn đó). */
    private void refreshKind() {
        boolean music = false;
        if (currentId != null) {
            String chosen = prefs.getString("kind:" + currentId, null);
            if ("music".equals(chosen)) {
                music = true;
            } else if (!"video".equals(chosen)) {
                FbExtractor.Video v = resolved.get(currentId);
                Store.Item item = store.item(currentId);
                String title = v != null && v.title != null ? v.title : (item != null ? item.title : null);
                music = (v != null && v.isMusic) || MediaKind.isMusic(title, null, null);
            }
        }
        boolean changed = music != currentIsMusic;
        currentIsMusic = music;
        if (changed) {
            musicSpeed = 1.0f;
            if (speedButton != null) speedButton.setText(speedButtonText());
            applyPlaybackSpeed();
        }
    }

    /** Mở hộp hướng dẫn cử chỉ (nút ? khi xem toàn màn hình, và tự mở một lần lần đầu xoay ngang); đóng rồi thì ghi nhớ là đã xem. */
    private void showGestureGuide() {
        if (guideShowing || isFinishing() || !fullscreen) return;
        guideShowing = true;
        GestureGuideDialog.open(this, new Runnable() {
            @Override
            public void run() {
                guideShowing = false;
                prefs.edit().putBoolean(KEY_GESTURE_GUIDE_SEEN, true).apply();
            }
        });
    }

    private final Runnable gestureGuideRunnable = new Runnable() {
        @Override
        public void run() {
            if (currentId != null && playerScreen.getVisibility() == View.VISIBLE && fullscreen) showGestureGuide();
        }
    };

    /** Lần đầu vào toàn màn hình (xoay ngang), kể cả máy đã cài bản cũ: hiện hướng dẫn cử chỉ một lần. */
    private void maybeShowGestureGuide() {
        if (prefs.getBoolean(KEY_GESTURE_GUIDE_SEEN, false) || guideShowing) return;
        handler.removeCallbacks(gestureGuideRunnable);
        handler.postDelayed(gestureGuideRunnable, 700);   // chờ màn hình xoay xong
    }

    private void toggleLoop() {
        if (currentId == null) return;
        setLoop(!loopEnabled);
        toast(loopEnabled ? "Lặp video: Bật" : "Lặp video: Tắt");
        showControlsTemporarily(isPlayingNow());
    }

    /** Bật hoặc tắt lặp video đang xem. Bật thì video hết sẽ phát lại từ đầu, không tự chuyển tập. */
    private void setLoop(boolean on) {
        loopEnabled = on;
        if (exoPlayer != null) exoPlayer.setRepeatMode(on ? Player.REPEAT_MODE_ONE : Player.REPEAT_MODE_OFF);
        if (usingYtWeb && ytWebPlayer != null) {
            evalYtJs("var v=document.querySelector('video');if(v)v.loop=" + on + ";");
        }
        if (loopButton != null) {
            updateLoopTint();
            loopButton.setContentDescription(on ? "Tắt lặp video" : "Lặp video");
        }
    }

    private void askSpeed() {
        if (currentId == null) return;
        showControlsTemporarily(isPlayingNow());
        final float now = userSpeed();
        int checked = 2;
        for (int i = 0; i < SPEEDS.length; i++) {
            if (Math.abs(SPEEDS[i] - now) < 0.01f) {
                checked = i;
                break;
            }
        }
        final String videoId = currentId;
        final boolean wasMusic = currentIsMusic;
        new AlertDialog.Builder(this)
                .setTitle(wasMusic ? "Tốc độ phát (nhạc, không lưu)" : "Tốc độ phát")
                .setSingleChoiceItems(SPEED_LABELS, checked, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        dialog.dismiss();
                        if (currentIsMusic) {
                            musicSpeed = SPEEDS[which]; // chỉ cho bài này, bài sau về 1x
                        } else {
                            playbackSpeed = SPEEDS[which];
                            prefs.edit().putFloat(KEY_PLAYBACK_SPEED, playbackSpeed).apply();
                        }
                        speedButton.setText(speedButtonText());
                        applyPlaybackSpeed();
                        showControlsTemporarily(isPlayingNow());
                    }
                })
                .setNeutralButton(wasMusic ? "Không phải nhạc" : "Đây là nhạc", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (!videoId.equals(currentId)) return;
                        prefs.edit().putString("kind:" + videoId, wasMusic ? "video" : "music").apply();
                        refreshKind();
                        toast(wasMusic ? "Đã chuyển thành phim/truyện: dùng tốc độ đã lưu"
                                : "Đã đánh dấu là nhạc: luôn phát 1x");
                    }
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void applyPlaybackSpeed() {
        if (usingYtWeb) {
            evalYtJs("var v=document.querySelector('video');if(v)v.playbackRate=" + effectiveSpeed() + ";");
            updateMediaSessionState(isPlayingNow());
            return;
        }
        if (exoPlayer != null) {
            exoPlayer.setPlaybackParameters(new PlaybackParameters(effectiveSpeed()));
            updateMediaSessionState(isPlayingNow());
        }
    }

    private void sizeStage() {
        LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) stage.getLayoutParams();
        if (fullscreen || miniMode) {
            p.height = 0;
            p.weight = 1;
            stage.setLayoutParams(p);
        } else {
            DisplayMetrics screen = getResources().getDisplayMetrics();
            int width = Math.min(screen.widthPixels, screen.heightPixels);
            int tall = Math.max(screen.widthPixels, screen.heightPixels);
            float ratio = videoWidth > 0 && videoHeight > 0 ? (float) videoHeight / videoWidth : 9f / 16f;
            p.height = Math.max(dp(180), Math.round(Math.min(width * ratio, tall * 0.48f)));
            p.weight = 0;
            stage.setLayoutParams(p);
        }

        stage.post(new Runnable() {
            @Override
            public void run() {
                int sw = stage.getWidth();
                int sh = stage.getHeight();
                if (sw <= 0 || sh <= 0) return;

                if (usingYtWeb && ytWebPlayer != null) {
                    FrameLayout.LayoutParams wlp = (FrameLayout.LayoutParams) ytWebPlayer.getLayoutParams();
                    wlp.width = sw;
                    wlp.height = sh;
                    wlp.gravity = Gravity.CENTER;
                    ytWebPlayer.setLayoutParams(wlp);
                    injectYtCleanPlayerJs();
                    return;
                }

                if (videoSurface == null) return;
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) videoSurface.getLayoutParams();
                if (videoWidth <= 0 || videoHeight <= 0) {
                    lp.width = sw;
                    lp.height = sh;
                } else {
                    float videoRatio = (float) videoWidth / videoHeight;
                    float stageRatio = (float) sw / sh;
                    if (fullscreen && cropToFill) {
                        if (videoRatio < stageRatio) {
                            lp.width = sw;
                            lp.height = Math.round(sw / videoRatio);
                        } else {
                            lp.height = sh;
                            lp.width = Math.round(sh * videoRatio);
                        }
                    } else {
                        if (videoRatio > stageRatio) {
                            lp.width = sw;
                            lp.height = Math.round(sw / videoRatio);
                        } else {
                            lp.height = sh;
                            lp.width = Math.round(sh * videoRatio);
                        }
                    }
                }
                lp.gravity = Gravity.CENTER;
                videoSurface.setLayoutParams(lp);
            }
        });
    }

    /**
     * Toàn màn hình: hàng điều khiển chuyển vào trong khung video và nổi trên hình (không nền, chỉ có lớp tối mờ dần),
     * khung video chiếm cả màn hình. Thoát ra thì trả hàng điều khiển về dưới khung video như cũ.
     */
    private void placeControls(boolean overlay) {
        ViewGroup parent = (ViewGroup) controls.getParent();
        if (overlay && parent != stage) {
            if (parent != null) parent.removeView(controls);
            stage.addView(controls, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        } else if (!overlay && parent == stage) {
            stage.removeView(controls);
            LinearLayout screen = (LinearLayout) stage.getParent();
            screen.addView(controls, screen.indexOfChild(stage) + 1, new LinearLayout.LayoutParams(-1, -2));
        }
        styleControls(overlay);
        if (overlay) {
            applyControlsInsets();
            stage.post(new Runnable() { // lúc này cửa sổ có thể chưa báo tai thỏ, tính lại sau khi bố cục xong
                @Override
                public void run() {
                    applyControlsInsets();
                }
            });
        } else {
            controls.setPadding(dp(10), dp(4), dp(10), dp(6));
        }
        FrameLayout.LayoutParams ep = (FrameLayout.LayoutParams) episodesButton.getLayoutParams();
        ep.bottomMargin = overlay ? dp(90) : dp(8); // nổi trên hàng điều khiển cho khỏi chồng nhau
        episodesButton.setLayoutParams(ep);
        updateStageTitleBar();
    }

    /** Màu phần đã đệm trên thanh thời lượng: màu của phần đã chạy (colorAccent #a9b8ff) nhưng mờ hơn. */
    private static final int BUFFERED_TINT = 0x73A9B8FF;
    /** Khi thanh nổi trên video (toàn màn hình): trắng mờ, nằm giữa nền thanh và phần đã chạy. */
    private static final int BUFFERED_TINT_OVERLAY = 0x8CFFFFFF;

    private void tintBuffered(boolean overlay) {
        // Kiểu SRC để màu đặt ra là màu hiện đúng; kiểu mặc định nhân thêm với độ trong sẵn của hình (chỉ 30%) nên quá nhạt
        seekBar.setSecondaryProgressTintMode(PorterDuff.Mode.SRC);
        seekBar.setSecondaryProgressTintList(ColorStateList.valueOf(overlay ? BUFFERED_TINT_OVERLAY : BUFFERED_TINT));
    }

    /** Vẽ phần đã đệm; {@code bufferedMs} âm hoặc chưa biết thời lượng thì không vẽ. Cùng thang với phần đã chạy. */
    private void showBuffered(long bufferedMs, long positionMs, boolean durationKnown) {
        seekBar.setSecondaryProgress(BufferedBar.secondary(bufferedMs, positionMs, durationKnown ? seekBar.getMax() : 0));
    }

    /** Kiểu hàng điều khiển: nổi trên video thì nút không nền, chữ trắng có bóng, nền là lớp tối mờ dần; ngược lại như cũ. */
    private void styleControls(boolean overlay) {
        controlsOverlay = overlay;
        int clear = Color.TRANSPARENT;
        playButton.setBackground(pressable(this, overlay ? clear : ACCENT, 20));
        loopButton.setBackground(pressable(this, overlay ? clear : PANEL, 20));
        copyButton.setBackground(pressable(this, overlay ? clear : PANEL, 20));
        speedButton.setBackground(pressable(this, overlay ? clear : PANEL, 20));
        qualityButton.setBackground(pressable(this, overlay ? clear : PANEL, 20));
        fullscreenButton.setBackground(pressable(this, overlay ? clear : PANEL, 20));
        TextView[] texts = {speedButton, qualityButton, timeNow, timeTotal};
        for (TextView t : texts) t.setShadowLayer(overlay ? dp(3) : 0, 0, 1, 0xCC000000);
        speedButton.setTextColor(overlay ? Color.WHITE : TEXT);
        qualityButton.setTextColor(overlay ? Color.WHITE : TEXT);
        timeNow.setTextColor(overlay ? Color.WHITE : TEXT);
        timeTotal.setTextColor(overlay ? 0xCCFFFFFF : DIM);
        seekBar.setProgressBackgroundTintList(overlay ? ColorStateList.valueOf(0x66FFFFFF) : null);
        tintBuffered(overlay);
        controls.setBackground(overlay ? new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000, 0xB3000000}) : null);
        updateLoopTint();
    }

    private void updateLoopTint() {
        loopButton.setColorFilter(loopEnabled ? ACCENT : (controlsOverlay ? 0xB3FFFFFF : DIM));
    }

    /** Chừa lề theo tai thỏ (camera) ở hai bên khi hàng điều khiển và tên phim nổi trên video. */
    private void applyControlsInsets() {
        if (!fullscreen || !controlsOverlay) return;
        int left = 0, right = 0, top = 0;
        if (Build.VERSION.SDK_INT >= 28) {
            WindowInsets insets = getWindow().getDecorView().getRootWindowInsets();
            DisplayCutout cutout = insets == null ? null : insets.getDisplayCutout();
            if (cutout != null) {
                left = cutout.getSafeInsetLeft();
                right = cutout.getSafeInsetRight();
                top = cutout.getSafeInsetTop(); // xem video dọc toàn màn hình: tai thỏ nằm ở đầu màn hình
            }
        }
        int side = dp(16);
        controls.setPadding(Math.max(side, left + dp(8)), dp(26), Math.max(side, right + dp(8)), dp(8));
        stageTopBar.setPadding(Math.max(side, left + dp(8)), Math.max(dp(10), top + dp(6)), right + dp(72), dp(26));
        FrameLayout.LayoutParams ep = (FrameLayout.LayoutParams) episodesButton.getLayoutParams();
        int rightMargin = Math.max(dp(8), right + dp(8));
        if (ep.rightMargin != rightMargin) { // chỉ đổi khi khác: hàm này chạy mỗi lần bố cục khung video đổi, đừng gây bố cục lại liên tục
            ep.rightMargin = rightMargin;
            episodesButton.setLayoutParams(ep);
        }
    }

    private void setControlsVisible(boolean visible) {
        if (miniMode) visible = false; // khung nhỏ chỉ có nút tạm dừng và đóng
        controls.setVisibility(visible ? View.VISIBLE : View.GONE);
        updateStageTitleBar();
    }

    private void updateStageTitleBar() {
        boolean show = fullscreen && controls.getVisibility() == View.VISIBLE && !episodesOpen;
        if (show) stageTitle.setText(titleLabel.getText());
        stageTopBar.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void setFullscreen(boolean on) {
        if (on && miniMode) exitMini(false);
        fullscreen = on;
        if (on) maybeShowGestureGuide();
        else handler.removeCallbacks(gestureGuideRunnable);
        if (!on) closeEpisodes(false);
        topBar.setVisibility(on ? View.GONE : View.VISIBLE);
        detailScroll.setVisibility(on ? View.GONE : View.VISIBLE);
        placeControls(on);
        applyFullscreenOrientation();
        applySystemBars();
        sizeStage();
        showControlsTemporarily(isPlayingNow());
        updateMiniUi();
    }

    /**
     * Chọn hướng màn hình: không toàn màn hình thì dọc. Toàn màn hình thì video dọc giữ màn dọc (khóa, không xoay), video
     * ngang xoay ngang (cả hai chiều). Gọi lại khi biết kích thước video hoặc chuyển sang video khác chiều.
     */
    private void applyFullscreenOrientation() {
        int want = fullscreen ? FullscreenOrientation.forVideo(videoWidth, videoHeight) : FullscreenOrientation.PORTRAIT;
        if (want == fsOrientation) return;
        fsOrientation = want;
        setRequestedOrientation(want == FullscreenOrientation.LANDSCAPE
                ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
    }

    private void applySystemBars() {
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = fullscreen
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;
            getWindow().setAttributes(lp);
        }
        getWindow().getDecorView().setSystemUiVisibility(fullscreen
                ? View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION : 0);
    }

    private void showHome() {
        cancelAutoNextCountdown();
        abortMiniAnim();
        if (miniMode) leaveMiniLayout();
        savePosition();
        cancelSleep(false);
        playHistory.clear();
        relatedItems = new ArrayList<FbExtractor.RelatedItem>();
        if (fullscreen) setFullscreen(false);
        sourceSequence++;
        inBackgroundMode = false;
        handler.removeCallbacks(bgKeepAliveRunnable);
        stopPlayer();
        PlaybackService.stop(this);
        if (mediaSession != null) mediaSession.setActive(false);
        currentId = null;
        currentIsYoutube = false;
        playerScreen.setVisibility(View.GONE);
        homeScreen.setVisibility(View.VISIBLE);
        updateMiniUi();
        refreshLibrary();
        renderNewEpisodes();
        updateLoginVisuals();
    }

    // ---------------------------------------------------------------- khung xem thu nhỏ

    /** Vuốt xuống ở giữa video hoặc bấm ˅: video thu nhỏ thành khung nổi góc dưới phải, phía sau hiện danh sách. */
    /** Thu nhỏ có hiệu ứng (bấm nút ˅): khung video trượt về góc dưới bên phải. */
    private void enterMini() {
        if (miniMode || miniDragging || currentId == null || fullscreen || playerScreen.getVisibility() != View.VISIBLE) return;
        beginMiniDrag();
        finishMiniDragToMini();
    }

    /** Bắt đầu kéo: trang phía sau là màn chính, nền trang xem mờ dần theo tay. */
    private void beginMiniDrag() {
        if (miniDragging || miniMode) return;
        cancelMiniAnim();
        miniDragging = true;
        miniProgress = 0f;
        closeEpisodes(false);
        if (idleBanner != null) idleBanner.setVisibility(View.GONE);
        hudLabel.setVisibility(View.GONE);
        handler.removeCallbacks(hideControlsRunnable);
        if (miniBackdrop == null) miniBackdrop = new GlassBackground();
        miniBackdrop.setAlpha(255);
        playerScreen.setBackground(miniBackdrop);
        homeScreen.setVisibility(View.VISIBLE);
        stage.setTranslationZ(dp(4));
        stage.setPivotX(0f);
        stage.setPivotY(0f);
        // Quãng kéo = quãng mép trên khung video phải đi tới khung nhỏ, để khung bám sát ngón tay
        float density = getResources().getDisplayMetrics().density;
        int[] size = MiniPlayerGeometry.sizeDp(videoWidth, videoHeight);
        float miniTop = miniTarget(dp(size[0]), dp(size[1]), playerScreen.getWidth(), playerScreen.getHeight())[1];
        miniDragRange = MiniPlayerGeometry.dragRange(stage.getTop(), miniTop, density);
    }

    /** Khung video đi theo ngón tay xuống, theo tọa độ màn hình. */
    private void updateMiniDrag(MotionEvent event) {
        float rawY = event.getRawY();
        long now = event.getEventTime();
        long dt = now - miniLastT;
        if (dt > 0) {
            float inst = (rawY - miniLastY) / dt * 1000f;
            miniVel = miniVel * 0.5f + inst * 0.5f;
            miniLastY = rawY;
            miniLastT = now;
        }
        float p = MiniPlayerGeometry.dragProgress(rawY - touchStartRawY, miniDragRange);
        applyMiniProgress(p);
    }

    /** Đặt khung video, độ mờ các phần khác và nền theo tiến độ p (0 là xem đầy đủ, 1 là khung nhỏ). */
    private void applyMiniProgress(float p) {
        miniProgress = p;
        int pw = playerScreen.getWidth();
        int ph = playerScreen.getHeight();
        if (pw <= 0 || ph <= 0 || stage.getWidth() <= 0 || stage.getHeight() <= 0) return;
        int[] size = MiniPlayerGeometry.sizeDp(videoWidth, videoHeight);
        int mw = dp(size[0]);
        int mh = dp(size[1]);
        float[] target = miniTarget(mw, mh, pw, ph);
        float[] t = MiniPlayerGeometry.stageTransform(p, stage.getLeft(), stage.getTop(), stage.getWidth(), stage.getHeight(),
                target[0], target[1], mw, mh);
        stage.setScaleX(t[0]);
        stage.setScaleY(t[1]);
        stage.setTranslationX(t[2]);
        stage.setTranslationY(t[3]);
        float fade = Math.max(0f, 1f - p * 1.6f); // các phần khác mờ nhanh hơn, khung video còn rõ
        topBar.setAlpha(fade);
        detailScroll.setAlpha(fade);
        controls.setAlpha(fade);
        overlayLayer.setAlpha(fade);
        if (miniBackdrop != null) miniBackdrop.setAlpha(Math.round(255f * (1f - p)));
    }

    private void cancelMiniAnim() {
        if (miniAnim != null) {
            miniAnim.removeAllListeners();
            miniAnim.cancel();
            miniAnim = null;
        }
    }

    /** Chạy tiến độ từ from tới to rồi gọi end (không gọi nếu bị hủy giữa chừng). */
    private void animateMini(float from, float to, final Runnable end) {
        cancelMiniAnim();
        ValueAnimator a = ValueAnimator.ofFloat(from, to);
        a.setDuration(Math.round(110 + 150 * Math.abs(to - from)));
        a.setInterpolator(new DecelerateInterpolator());
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                applyMiniProgress((Float) animation.getAnimatedValue());
            }
        });
        a.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                miniAnim = null;
                end.run();
            }
        });
        miniAnim = a;
        a.start();
    }

    private void finishMiniDragToMini() {
        animateMini(miniProgress, 1f, new Runnable() {
            @Override
            public void run() {
                endMiniDrag(true);
                enterMiniNow();
            }
        });
    }

    /** Trả khung video, độ mờ và nền về như cũ. toMini: sắp vào khung nhỏ nên màn chính vẫn hiện. */
    private void endMiniDrag(boolean toMini) {
        miniDragging = false;
        miniProgress = 0f;
        stage.setScaleX(1f);
        stage.setScaleY(1f);
        stage.setTranslationX(0f);
        stage.setTranslationY(0f);
        stage.setTranslationZ(0f);
        topBar.setAlpha(1f);
        detailScroll.setAlpha(1f);
        controls.setAlpha(1f);
        overlayLayer.setAlpha(1f);
        playerScreen.setBackground(null);
        if (!toMini && !miniMode && playerScreen.getVisibility() == View.VISIBLE) homeScreen.setVisibility(View.GONE);
    }

    /** Dừng hiệu ứng đang chạy và trả mọi thứ về như cũ (về màn chính, mở video khác...). */
    private void abortMiniAnim() {
        cancelMiniAnim();
        if (miniDragging) endMiniDrag(false);
    }

    private void enterMiniNow() {
        if (miniMode || currentId == null || fullscreen || playerScreen.getVisibility() != View.VISIBLE) return;
        savePosition();
        closeEpisodes(false);
        if (idleBanner != null) idleBanner.setVisibility(View.GONE);
        hudLabel.setVisibility(View.GONE);
        handler.removeCallbacks(hideControlsRunnable);
        int[] size = MiniPlayerGeometry.sizeDp(videoWidth, videoHeight);
        float[] pos = miniTarget(dp(size[0]), dp(size[1]), playerScreen.getWidth(), playerScreen.getHeight());
        // Khung đặt ở góc trên trái rồi dời bằng translation, để kéo theo ngón tay không phải đo lại bố cục
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(size[0]), dp(size[1]), Gravity.TOP | Gravity.LEFT);
        miniMode = true;
        playerScreen.setLayoutParams(lp);
        playerScreen.setTranslationX(pos[0]);
        playerScreen.setTranslationY(pos[1]);
        final int radius = dp(10);
        playerScreen.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        playerScreen.setClipToOutline(true);
        playerScreen.setElevation(dp(10));
        topBar.setVisibility(View.GONE);
        detailScroll.setVisibility(View.GONE);
        controls.setVisibility(View.GONE);
        overlayLayer.setVisibility(View.GONE);
        miniLayer.setVisibility(View.VISIBLE);
        homeScreen.setVisibility(View.VISIBLE);
        sizeStage();
        updateMiniPlayIcon();
        updateMiniUi();
        refreshLibrary();
    }

    /** Bấm vào khung nhỏ hoặc vuốt lên: về xem đầy đủ. */
    private void exitMini() {
        exitMini(true);
    }

    /** animate: khung video trượt từ góc ra đầy màn hình; không thì đổi ngay. */
    private void exitMini(boolean animate) {
        if (!miniMode) return;
        // Phóng to khung nổi thì trang chủ phía sau về đúng tab của video đang phát (Facebook hay YouTube)
        if (!browserOpen()) switchTab(currentIsYoutube ? "yt" : "fb");
        cancelMiniAnim();
        leaveMiniLayout();
        sizeStage();
        updateMiniUi();
        if (!animate) {
            homeScreen.setVisibility(View.GONE);
            return;
        }
        miniDragging = true;
        if (miniBackdrop == null) miniBackdrop = new GlassBackground();
        miniBackdrop.setAlpha(0);
        playerScreen.setBackground(miniBackdrop);
        stage.setPivotX(0f);
        stage.setPivotY(0f);
        // Đợi khung đo xong để biết khung video đầy đủ nằm ở đâu, rồi đặt nó ở góc và cho trượt ra
        final ViewTreeObserver vto = playerScreen.getViewTreeObserver();
        vto.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                ViewTreeObserver now = playerScreen.getViewTreeObserver();
                if (now.isAlive()) now.removeOnPreDrawListener(this);
                if (!miniDragging || miniMode) return true;
                stage.setTranslationZ(dp(4));
                applyMiniProgress(1f);
                animateMini(1f, 0f, new Runnable() {
                    @Override
                    public void run() {
                        endMiniDrag(false);
                    }
                });
                return true;
            }
        });
    }

    /** Trả màn xem về bố cục đầy đủ (chưa đổi ẩn hiện hai màn, chưa đo lại khung). */
    private void leaveMiniLayout() {
        miniMode = false;
        miniMoving = false;
        playerScreen.animate().cancel();
        playerScreen.setTranslationX(0f);
        playerScreen.setTranslationY(0f);
        playerScreen.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
        playerScreen.setClipToOutline(false);
        playerScreen.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        playerScreen.setElevation(0);
        miniLayer.setVisibility(View.GONE);
        overlayLayer.setVisibility(View.VISIBLE);
        topBar.setVisibility(fullscreen ? View.GONE : View.VISIBLE);
        detailScroll.setVisibility(fullscreen ? View.GONE : View.VISIBLE);
        setControlsVisible(true);
    }

    private void updateMiniUi() {
        if (miniChevron != null) {
            miniChevron.setVisibility(!fullscreen && !miniMode && currentId != null ? View.VISIBLE : View.GONE);
        }
    }

    private void updateMiniPlayIcon() {
        if (miniPlayButton != null) {
            miniPlayButton.setImageResource(isPlayingNow() ? R.drawable.ic_pause : R.drawable.ic_play);
        }
    }

    /** Góc trên trái (px) của khung nhỏ cỡ mw x mh trong khung chứa pw x ph, theo vị trí người dùng đã kéo (hoặc mặc định). */
    private float[] miniTarget(int mw, int mh, int pw, int ph) {
        float top = dp(MiniPlacement.TOP_MARGIN_DP);
        float bottom = dp(MiniPlacement.BOTTOM_MARGIN_DP);
        float frac = miniYFrac;
        if (frac < 0f) {
            frac = MiniPlacement.fractionOfY(ph - mh - dp(MiniPlacement.DEFAULT_BOTTOM_DP), mh, ph, top, bottom);
        }
        float y = MiniPlacement.yFromFraction(frac, mh, ph, top, bottom);
        float x = MiniPlacement.snappedX(miniSnapRight, mw, pw, dp(MiniPlacement.SIDE_MARGIN_DP));
        return new float[]{x, y};
    }

    /** Đặt lại khung nhỏ theo vị trí đã nhớ (sau khi xoay màn hình, màn hình đổi cỡ). */
    private void placeMini() {
        if (!miniMode || !(playerScreen.getParent() instanceof View)) return;
        View parent = (View) playerScreen.getParent();
        if (parent.getWidth() <= 0 || parent.getHeight() <= 0) return;
        float[] pos = miniTarget(playerScreen.getWidth(), playerScreen.getHeight(), parent.getWidth(), parent.getHeight());
        playerScreen.animate().cancel();
        playerScreen.setTranslationX(pos[0]);
        playerScreen.setTranslationY(pos[1]);
    }

    /**
     * Chạm vào khung nhỏ: chạm nhẹ thì phóng to; đặt ngón rồi kéo thì khung đi theo tay và thả ra thì hít vào mép trái
     * hoặc phải gần nhất. Nút tạm dừng và đóng tự xử lý.
     */
    private boolean miniTouch(MotionEvent event) {
        View parent = playerScreen.getParent() instanceof View ? (View) playerScreen.getParent() : null;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                playerScreen.animate().cancel();
                miniMoving = false;
                miniDownRawX = event.getRawX();
                miniDownRawY = event.getRawY();
                miniStartTx = playerScreen.getTranslationX();
                miniStartTy = playerScreen.getTranslationY();
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (parent == null) return true;
                float dx = event.getRawX() - miniDownRawX;
                float dy = event.getRawY() - miniDownRawY;
                if (!miniMoving && MiniPlacement.isDrag(dx, dy, touchSlop)) {
                    miniMoving = true;
                    playerScreen.getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (miniMoving) {
                    int w = playerScreen.getWidth();
                    int h = playerScreen.getHeight();
                    playerScreen.setTranslationX(MiniPlacement.clampX(miniStartTx + dx, w, parent.getWidth(), 0f));
                    playerScreen.setTranslationY(MiniPlacement.clampY(miniStartTy + dy, h, parent.getHeight(),
                            dp(MiniPlacement.TOP_MARGIN_DP), dp(MiniPlacement.BOTTOM_MARGIN_DP)));
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (miniMoving) {
                    miniMoving = false;
                    if (parent != null) snapMini(parent);
                } else if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                    exitMini();
                }
                return true;
            default:
                return true;
        }
    }

    /** Thả tay sau khi kéo: ghi nhớ bên và độ cao rồi cho khung trượt vào mép gần nhất. */
    private void snapMini(View parent) {
        int w = playerScreen.getWidth();
        int h = playerScreen.getHeight();
        float top = dp(MiniPlacement.TOP_MARGIN_DP);
        float bottom = dp(MiniPlacement.BOTTOM_MARGIN_DP);
        float y = MiniPlacement.clampY(playerScreen.getTranslationY(), h, parent.getHeight(), top, bottom);
        miniSnapRight = MiniPlacement.snapRight(playerScreen.getTranslationX(), w, parent.getWidth());
        miniYFrac = MiniPlacement.fractionOfY(y, h, parent.getHeight(), top, bottom);
        float x = MiniPlacement.snappedX(miniSnapRight, w, parent.getWidth(), dp(MiniPlacement.SIDE_MARGIN_DP));
        playerScreen.animate().translationX(x).translationY(y).setDuration(180)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    // ---------------------------------------------------------------- mở video (tách riêng Facebook & YouTube)

    private void pasteAndOpen() {
        ClipboardManager clip = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        ClipData data = clip.getPrimaryClip();
        if (data == null || data.getItemCount() == 0) {
            toast("Ô đang trống và chưa sao chép link nào");
            return;
        }
        CharSequence text = data.getItemAt(0).coerceToText(this);
        linkInput.setText(text);
        submitInput(String.valueOf(text));
    }

    /** Nút kính lúp: bình thường hiện biểu tượng; đang tải thì hiện "…" và tạm khóa. */
    private void setOpenBusy(boolean busy) {
        openButton.setEnabled(!busy);
        if (busy) {
            openButton.setCompoundDrawablesWithIntrinsicBounds(0, 0, 0, 0);
            openButton.setText("…");
        } else {
            openButton.setText("");
            openButton.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_search, 0, 0, 0);
        }
    }

    /** Ô nhập: link thì mở video như trước; ở tab YouTube, chữ không phải link thì đem đi tìm kiếm. */
    private void submitInput(String text) {
        hideSuggestions();
        String t = text == null ? "" : text.trim();
        boolean searchable = "yt".equals(activeTab) && !t.isEmpty()
                && YtExtractor.findLink(t) == null && FbExtractor.findLink(t) == null
                && !YtExtractor.looksLikeUrl(t);
        if (searchable) {
            startSearch(t);
            return;
        }
        if (t.isEmpty() && "yt".equals(activeTab)) {
            toast("Dán link YouTube hoặc gõ từ khóa để tìm");
            return;
        }
        openLink(t);
    }

    // ---------------------------------------------------------------- tìm kiếm YouTube

    private void onInputChanged(String text) {
        handler.removeCallbacks(suggestRunnable);
        suggestSeq++; // bỏ kết quả gợi ý của chữ cũ đang chờ về
        if (suppressSuggest) return;
        String t = text.trim();
        if (!"yt".equals(activeTab)) {
            hideSuggestions();
            return;
        }
        if (t.isEmpty()) {
            // Ô vừa trống (xóa chữ): đang được chọn thì hiện lịch sử tìm kiếm, không thì ẩn hộp
            ytSuggest = new ArrayList<String>();
            if (linkInput != null && linkInput.hasFocus()) renderSuggestBox();
            else hideSuggestions();
            return;
        }
        if (YtExtractor.findLink(t) != null || FbExtractor.findLink(t) != null || YtExtractor.looksLikeUrl(t)) {
            hideSuggestions();
            return;
        }
        if (t.length() < 2) ytSuggest = new ArrayList<String>(); // chưa đủ chữ để hỏi YouTube, bỏ gợi ý của chữ cũ
        renderSuggestBox(); // từ khóa đã tìm hiện ngay, gợi ý YouTube (nếu có) hiện cùng
        if (t.length() >= 2) handler.postDelayed(suggestRunnable, 250);
    }

    /** Ô đang trống ở tab YouTube thì hiện các từ khóa đã tìm gần nhất. */
    private void showHistoryWhenEmpty() {
        if (linkInput == null || !"yt".equals(activeTab)) return;
        if (linkInput.getText().toString().trim().isEmpty()) {
            ytSuggest = new ArrayList<String>();
            renderSuggestBox();
        }
    }

    private void fetchSuggestions(final String text) {
        final int seq = ++suggestSeq;
        new Thread() {
            @Override
            public void run() {
                List<String> found;
                try {
                    found = YtExtractor.suggest(text);
                } catch (Throwable e) {
                    found = new ArrayList<String>();
                }
                final List<String> list = found;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || seq != suggestSeq || !"yt".equals(activeTab)) return;
                        ytSuggest = list;
                        renderSuggestBox();
                    }
                });
            }
        }.start();
    }

    private void hideSuggestions() {
        suggestSeq++;
        handler.removeCallbacks(suggestRunnable);
        ytSuggest = new ArrayList<String>();
        if (suggestBox == null) return;
        suggestBox.removeAllViews();
        suggestBox.setVisibility(View.GONE);
    }

    /**
     * Dựng lại hộp dưới ô nhập theo chữ đang có trong ô: ô trống thì các từ khóa đã tìm gần nhất; đang gõ thì từ khóa
     * đã tìm có chứa chữ đó, rồi tới gợi ý của YouTube. Từ khóa đã tìm có nút ✕ để xóa riêng dòng đó.
     */
    private void renderSuggestBox() {
        if (suggestBox == null || linkInput == null || !"yt".equals(activeTab)) return;
        String typed = linkInput.getText().toString().trim();
        List<String> past = typed.isEmpty() ? searchHistory.recent(SUGGEST_MAX) : searchHistory.match(typed, SUGGEST_MAX);
        List<SearchHistory.Row> rows = SearchHistory.mix(past, typed.isEmpty() ? null : ytSuggest, SUGGEST_MAX);
        suggestBox.removeAllViews();
        if (rows.isEmpty()) {
            suggestBox.setVisibility(View.GONE);
            return;
        }
        for (SearchHistory.Row r : rows) {
            suggestBox.addView(suggestRow(r), new LinearLayout.LayoutParams(-1, -2));
        }
        suggestBox.setVisibility(View.VISIBLE);
    }

    private View suggestRow(final SearchHistory.Row r) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(42));
        row.setPadding(dp(14), 0, r.fromHistory ? 0 : dp(14), 0);
        row.setBackground(pressable(this, PANEL, 14));
        ImageView lead = new ImageView(this);
        lead.setImageResource(r.fromHistory ? R.drawable.ic_history : R.drawable.ic_search);
        lead.setScaleType(ImageView.ScaleType.CENTER);
        lead.setAlpha(r.fromHistory ? 0.75f : 0.4f);
        row.addView(lead, new LinearLayout.LayoutParams(dp(22), dp(22)));
        TextView text = label(this, r.text, 14, TEXT);
        text.setSingleLine(true);
        text.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(0, -2, 1);
        textParams.leftMargin = dp(12);
        row.addView(text, textParams);
        if (r.fromHistory) {
            ImageView remove = new ImageView(this);
            remove.setImageResource(R.drawable.ic_close);
            remove.setScaleType(ImageView.ScaleType.CENTER);
            remove.setContentDescription("Xóa khỏi lịch sử tìm kiếm: " + r.text);
            remove.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    searchHistory.remove(r.text);
                    renderSuggestBox();
                }
            });
            row.addView(remove, new LinearLayout.LayoutParams(dp(46), dp(42)));
        }
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickSuggestion(r.text);
            }
        });
        return row;
    }

    private void pickSuggestion(String suggestion) {
        suppressSuggest = true;
        linkInput.setText(suggestion);
        linkInput.setSelection(suggestion.length());
        suppressSuggest = false;
        hideSuggestions();
        startSearch(suggestion);
    }

    private void startSearch(String query) {
        hideKeyboard();
        searchHistory.record(query);
        searchQuery = query;
        searchItems = new ArrayList<YtExtractor.SearchItem>();
        searchToken = null;
        searchError = null;
        runSearch(null);
    }

    /** token null: tìm mới; khác null: tải thêm trang sau. */
    private void runSearch(final String token) {
        final int seq = ++searchSeq;
        final String query = searchQuery;
        searchLoading = true;
        searchError = null;
        refreshLibrary();
        new Thread() {
            @Override
            public void run() {
                YtExtractor.SearchPage page = null;
                String error = null;
                try {
                    page = YtExtractor.search(query, token);
                } catch (Throwable e) {
                    error = message(e);
                }
                final YtExtractor.SearchPage got = page;
                final String problem = error;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || seq != searchSeq) return;
                        searchLoading = false;
                        if (got == null) {
                            searchError = problem == null ? "Không tìm được" : problem;
                        } else {
                            Set<String> have = new HashSet<String>();
                            for (YtExtractor.SearchItem it : searchItems) have.add(it.id);
                            for (YtExtractor.SearchItem it : got.items) {
                                if (have.add(it.id)) searchItems.add(it);
                            }
                            searchToken = got.items.isEmpty() ? null : got.continuation;
                        }
                        if (searchQuery != null && "yt".equals(activeTab)) refreshLibrary();
                    }
                });
            }
        }.start();
    }

    /** token null: tải lại từ trang đầu; khác null: tải trang sau. Chỉ đọc, không đổi gì trên tài khoản YouTube. */
    private void loadHistory(final String token) {
        final int seq = ++historySeq;
        historyLoading = true;
        historyError = null;
        if (token == null) {
            historyItems = new ArrayList<YtExtractor.SearchItem>();
            historyToken = null;
            historyLoaded = false;
        }
        refreshLibrary();
        new Thread() {
            @Override
            public void run() {
                YtExtractor.HistoryResult result = null;
                String error = null;
                try {
                    result = YtExtractor.history(token);
                } catch (Throwable e) {
                    error = message(e);
                }
                final YtExtractor.HistoryResult got = result;
                final String problem = error;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || seq != historySeq) return;
                        historyLoading = false;
                        String where = token == null ? "Lịch sử YouTube, trang đầu: " : "Lịch sử YouTube, trang sau: ";
                        if (got == null) {
                            historyError = problem == null ? "Không tải được lịch sử" : problem;
                            openLog(where + "lỗi, " + historyError);
                        } else {
                            historyLoaded = true;
                            Set<String> have = new HashSet<String>();
                            for (YtExtractor.SearchItem it : historyItems) have.add(it.id);
                            for (YtExtractor.SearchItem it : got.page.items) {
                                if (have.add(it.id)) historyItems.add(it);
                            }
                            historyToken = got.page.items.isEmpty() ? null : got.page.continuation;
                            if (got.signedOut && historyItems.isEmpty()) {
                                historyError = "Phiên đăng nhập YouTube đã hết hạn. Hãy đăng nhập lại ở Cài đặt";
                            }
                            openLog(where + got.hint);
                        }
                        if (ytHistoryMode && "yt".equals(activeTab) && searchQuery == null) refreshLibrary();
                    }
                });
            }
        }.start();
    }

    /** Danh sách lịch sử xem YouTube (thay cho danh sách video đã xem khi chip "Lịch sử YouTube" đang sáng). */
    private void renderHistory() {
        LinearLayout top = row(this);
        top.addView(pill(this, "Tải lại", PANEL, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                loadHistory(null);
            }
        }), size(this, -2, 34, 0));
        libraryBox.addView(top, spaced(4));

        if (historyItems.isEmpty()) {
            String text;
            int color = DIM;
            if (historyLoading) {
                text = "Đang tải lịch sử YouTube…";
            } else if (historyError != null) {
                text = historyError;
                color = ERROR;
            } else if (historyLoaded) {
                text = "Lịch sử xem trống. Có thể tài khoản đã tắt lưu lịch sử xem trên YouTube.";
            } else {
                text = "Chạm Tải lại để xem lịch sử YouTube.";
            }
            TextView hint = label(this, text, 14, color);
            hint.setPadding(dp(2), dp(12), 0, 0);
            libraryBox.addView(hint);
            if (!historyLoading && historyError != null) {
                libraryBox.addView(pill(this, "Thử lại", ACCENT, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        loadHistory(null);
                    }
                }), size(this, -2, 36, 0));
            }
            return;
        }
        for (YtExtractor.SearchItem item : historyItems) libraryBox.addView(searchCard(item), spaced(8));

        if (historyLoading) {
            TextView more = label(this, "Đang tải thêm…", 13, DIM);
            more.setPadding(dp(2), dp(12), 0, 0);
            libraryBox.addView(more);
        } else if (historyError != null) {
            TextView err = label(this, historyError, 13, ERROR);
            err.setPadding(dp(2), dp(12), 0, dp(4));
            libraryBox.addView(err);
            libraryBox.addView(pill(this, "Thử lại", ACCENT, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    loadHistory(historyToken);
                }
            }), size(this, -2, 36, 0));
        } else if (historyToken != null) {
            LinearLayout.LayoutParams p = size(this, -2, 40, 0);
            p.topMargin = dp(10);
            libraryBox.addView(pill(this, "Xem thêm", PANEL, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    loadHistory(historyToken);
                }
            }), p);
        }
    }

    private void closeSearch() {
        searchSeq++;
        searchQuery = null;
        searchToken = null;
        searchError = null;
        searchLoading = false;
        searchItems = new ArrayList<YtExtractor.SearchItem>();
        refreshLibrary();
    }

    private void renderSearch() {
        libraryBox.removeAllViews();
        jobLabels.clear();
        setViewedHeader(libraryHeader, "Kết quả YouTube cho “" + searchQuery + "”"
                + (searchItems.isEmpty() ? "" : " (" + searchItems.size() + ")"), false);

        LinearLayout top = row(this);
        top.addView(pill(this, "Đóng kết quả", PANEL, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeSearch();
            }
        }), size(this, -2, 34, 0));
        libraryBox.addView(top, spaced(4));

        if (searchItems.isEmpty()) {
            String text;
            int color = DIM;
            if (searchLoading) {
                text = "Đang tìm…";
            } else if (searchError != null) {
                text = searchError;
                color = ERROR;
            } else {
                text = "Không có kết quả phù hợp.";
            }
            TextView hint = label(this, text, 14, color);
            hint.setPadding(dp(2), dp(12), 0, 0);
            libraryBox.addView(hint);
            if (!searchLoading && searchError != null) {
                libraryBox.addView(pill(this, "Thử lại", ACCENT, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startSearch(searchQuery);
                    }
                }), size(this, -2, 36, 0));
            }
            return;
        }
        for (YtExtractor.SearchItem item : searchItems) libraryBox.addView(searchCard(item), spaced(8));

        if (searchLoading) {
            TextView more = label(this, "Đang tải thêm…", 13, DIM);
            more.setPadding(dp(2), dp(12), 0, 0);
            libraryBox.addView(more);
        } else if (searchError != null) {
            TextView err = label(this, searchError, 13, ERROR);
            err.setPadding(dp(2), dp(12), 0, dp(4));
            libraryBox.addView(err);
            libraryBox.addView(pill(this, "Thử lại", ACCENT, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    runSearch(searchToken);
                }
            }), size(this, -2, 36, 0));
        } else if (searchToken != null) {
            LinearLayout.LayoutParams p = size(this, -2, 40, 0);
            p.topMargin = dp(10);
            libraryBox.addView(pill(this, "Xem thêm", PANEL, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    runSearch(searchToken);
                }
            }), p);
        }
    }

    private View searchCard(final YtExtractor.SearchItem item) {
        LinearLayout card = row(this);
        card.setBackground(pressable(this, PANEL, 12));
        card.setPadding(dp(8), dp(8), dp(2), dp(8));
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openSearchResult(item);
            }
        });

        FrameLayout box = new FrameLayout(this);
        ImageView picture = new ImageView(this);
        picture.setBackground(round(this, PANEL_HI, 8));
        picture.setClipToOutline(true);
        thumbs.load(item.thumbUrl(), YtExtractor.hqThumbUrlForId(item.id), null, picture);
        box.addView(picture, new FrameLayout.LayoutParams(-1, -1));
        if (item.durationMs > 0) {
            TextView dur = label(this, time((int) item.durationMs), 11, Color.WHITE);
            dur.setBackground(round(this, 0xCC000000, 4));
            dur.setPadding(dp(4), dp(1), dp(4), dp(1));
            FrameLayout.LayoutParams badgePos = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
            badgePos.setMargins(0, 0, dp(4), dp(4));
            box.addView(dur, badgePos);
        }
        card.addView(box, size(this, 120, 68, 0));

        LinearLayout info = column(this);
        TextView title = label(this, item.title, 14, TEXT);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(title);
        String second = item.channel.isEmpty() ? item.info
                : (item.info.isEmpty() ? item.channel : item.channel + " · " + item.info);
        if (!second.isEmpty()) {
            TextView sub = label(this, second, 12, DIM);
            sub.setMaxLines(2);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            info.addView(sub);
        }
        LinearLayout.LayoutParams infoParams = new LinearLayout.LayoutParams(0, -2, 1);
        infoParams.leftMargin = dp(10);
        card.addView(info, infoParams);
        card.addView(queueToggle(new WatchQueue.Entry(item.id, item.url(), item.title, item.thumbUrl(), item.durationMs)),
                size(this, 36, 40, 0));
        return card;
    }

    private void openSearchResult(YtExtractor.SearchItem item) {
        activeTab = "yt";
        updateTabVisuals();
        if (ytBgPlayEnabled) requestNotificationPermissionIfNeeded();
        hideKeyboard();
        openYouTubeNow(item.url(), item.title);
    }

    private void openLink(String text) {
        final String ytLink = YtExtractor.findLink(text);
        final String fbLink = ytLink == null ? FbExtractor.findLink(text) : null;
        final String link = ytLink != null ? ytLink : fbLink;
        final boolean isYoutube = ytLink != null;

        if (link == null) {
            autoNextOpening = false;
            toast("Hãy dán link Facebook hoặc YouTube hợp lệ");
            return;
        }
        activeTab = isYoutube ? "yt" : "fb";
        updateTabVisuals();
        if (isYoutube && ytBgPlayEnabled) {
            requestNotificationPermissionIfNeeded();
        }

        hideKeyboard();
        if (isYoutube) {
            openYouTubeNow(link);
            return;
        }
        setOpenBusy(true);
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
                            autoNextOpening = false;
                            showError("Không mở được video", problem + "\n\n" + link);
                            return;
                        }
                        savePosition();
                        resolved.put(found.id, found);
                        store.upsert(found.id, link, found.title, found.durationMs);
                        applyLinkStartTime(found.id, link);
                        fetchThumbnail(found.id, found.thumbnail);
                        linkInput.setText("");
                        openVideo(found.id);
                    }
                });
            }
        }.start();
    }

    /** Link có ghi giây bắt đầu (t=48s...) thì lưu làm vị trí xem, để video mở đúng chỗ đó. */
    private void applyLinkStartTime(String id, String link) {
        long startMs = LinkTime.startMs(link);
        if (startMs >= 0 && startMs <= Integer.MAX_VALUE) store.savePosition(id, (int) startMs, 0);
    }

    /** Nút sao chép: link video đang xem, kèm giây đang xem để mở ở app khác thì phát tiếp đúng chỗ. */
    private void copyCurrentLink() {
        if (currentId == null) return;
        Store.Item item = store.item(currentId);
        int at = ready ? position() : resumeAt;
        String link = item == null ? null : LinkTime.shareLink(item.url, at);
        ClipboardManager clip = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (link == null || clip == null) {
            toast("Video này không có liên kết để sao chép");
            return;
        }
        clip.setPrimaryClip(ClipData.newPlainText("Liên kết video", link));
        toast(at >= LinkTime.MIN_SHARE_MS ? "Đã sao chép liên kết (đến " + time(at) + ")" : "Đã sao chép liên kết");
    }

    private void resetOpenButton() {
        setOpenBusy(false);
    }

    private void openVideo(String id) {
        abortMiniAnim();
        savePosition();
        Store.Item item = store.item(id);
        if (item == null) return;
        if (miniMode && id.equals(currentId) && !autoNextOpening) { // chọn đúng video đang ở khung nhỏ: chỉ phóng to lại
            exitMini();
            return;
        }
        boolean keepMini = miniMode && autoNextOpening; // tự phát tiếp khi đang ở khung nhỏ thì giữ nguyên khung nhỏ
        if (miniMode && !keepMini) leaveMiniLayout();
        queue.remove(id); // video đã được phát thì rời hàng đợi
        if (sleepMode == SLEEP_END && !id.equals(currentId)) cancelSleep(true); // "hết video" chỉ áp cho video đang xem
        if (currentId != null && !id.equals(currentId) && !skippingBack) pushHistory(currentId);
        boolean stayFullscreen = autoNextOpening; // tự phát tiếp: đang xem toàn màn hình thì xem tiếp toàn màn hình
        autoNextOpening = false;
        if (fullscreen && !stayFullscreen) setFullscreen(false);
        cancelAutoNextCountdown();
        openSequence++;
        sourceSequence++;
        cancelRelatedWait();
        resetOpenButton();
        hideKeyboard();
        stopPlayer();
        if (!inBackgroundMode) PlaybackService.stop(this); // đang chạy nền thì giữ thông báo, chỉ đổi tiêu đề
        store.savePosition(id, item.position, 0);
        boolean sameVideo = id.equals(currentId);
        currentId = id;
        if (!sameVideo) setLoop(false); // lặp chỉ áp cho một video
        currentIsYoutube = YtExtractor.isYouTubeUrl(item.url);
        updateBgPlayVisuals();
        if (currentIsYoutube && ytBgPlayEnabled) {
            requestNotificationPermissionIfNeeded();
        }
        if (mediaSession != null) mediaSession.setActive(true);
        resumeAt = item.position;
        autoPlay = true;
        lastPlayRequestAt = SystemClock.elapsedRealtime();
        jobWasRunning = false;
        videoWidth = 0;
        videoHeight = 0;
        selectedQuality = null;
        if (!sameVideo) musicSpeed = 1.0f; // mỗi bài nhạc mới bắt đầu từ 1x
        refreshKind();
        if (speedButton != null) speedButton.setText(speedButtonText());
        if (copyButton != null) copyButton.setVisibility(LinkTime.shareLink(item.url, 0) != null ? View.VISIBLE : View.GONE);
        titleLabel.setText(FbExtractor.cleanTitle(item.title));
        refreshMediaSession(false);
        hideSettings();
        closeBrowser();
        if (!keepMini) {
            homeScreen.setVisibility(View.GONE);
            playerScreen.setVisibility(View.VISIBLE);
            setControlsVisible(true);
        }
        sizeStage();
        updateMiniUi();
        seekBar.setMax(Math.max(1, item.duration));
        seekBar.setProgress(resumeAt);
        seekBar.setSecondaryProgress(0);
        timeNow.setText(time(resumeAt));
        timeTotal.setText(time(item.duration));
        refreshMarks();
        detailScroll.scrollTo(0, 0);
        loadSource(item);
        showJob();
    }

    private void loadSource(final Store.Item item) {
        sourceLabel.setTextColor(DIM);
        final boolean isYoutube = YtExtractor.isYouTubeUrl(item.url);

        if (isYoutube) {
            playingLocal = false;
            String vid = YtExtractor.videoIdFromUrl(item.url);
            if (vid == null) vid = item.id;
            startYtWebPlayback(vid);

            FbExtractor.Video known = resolved.get(item.id);
            if (known != null) {
                loadRelatedAfterPlay(known);
            } else if (pendingYtInfo.contains(item.id)) {
                clearRelated(); // fetchYtInfo sẽ tải danh sách khi đã có tiêu đề
            } else {
                FbExtractor.Video stub = new FbExtractor.Video();
                stub.platform = "yt";
                stub.id = vid;
                stub.title = item.title;
                stub.sourceUrl = item.url;
                loadRelatedAfterPlay(stub);
            }
            return;
        }

        abandonOpenTimer();
        usingYtWeb = false;
        if (ytWebPlayer != null) ytWebPlayer.setVisibility(View.GONE);
        playingLocal = fileExists(item.file);
        if (playingLocal) {
            updateQualityBadge(null);
            sourceLabel.setText("Đang xem file đã tải (nét nhất)");
            Uri uri = item.file.startsWith("content:") ? Uri.parse(item.file) : Uri.fromFile(new File(item.file));
            startExoUri(uri);
            FbExtractor.Video knownLocal = resolved.get(item.id);
            if (knownLocal != null) {
                loadRelatedVideos(knownLocal);
            } else {
                FbExtractor.Video stub = new FbExtractor.Video();
                stub.platform = "fb";
                stub.id = item.id;
                stub.title = item.title;
                stub.sourceUrl = item.url;
                loadRelatedVideos(stub);
            }
            return;
        }
        FbExtractor.Video known = resolved.get(item.id);
        if (known != null) {
            playStream(known);
            loadRelatedAfterPlay(known);
            return;
        }
        updateQualityBadge(null);
        sourceLabel.setText("Đang lấy video từ Facebook…");
        if (relatedBox != null) relatedBox.removeAllViews();
        if (relatedHeader != null) relatedHeader.setText("");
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
                            loadRelatedAfterPlay(found);
                        }
                    }
                });
            }
        }.start();
    }

    private void loadRelatedVideos(final FbExtractor.Video found) {
        loadRelatedVideos(found, false);
    }

    /** Quét danh sách phần tiếp theo và video liên quan. {@code deep}: quét sâu (nút "Quét lại"), giữ danh sách cũ trong lúc quét. */
    private void loadRelatedVideos(final FbExtractor.Video found, final boolean deep) {
        if (relatedBox == null || relatedHeader == null) return;
        prepareRelated(found, deep);
        scanRelated(found, deep);
    }

    /**
     * Video đang mở qua mạng: chưa quét tập kế ngay mà đợi video chạy được (rồi thêm vài giây) mới quét, để việc quét
     * không giành băng thông với việc tải video lúc mạng yếu. Xem {@link RelatedGate}.
     */
    private void loadRelatedAfterPlay(final FbExtractor.Video found) {
        if (relatedBox == null || relatedHeader == null) return;
        relatedPending = found;
        prepareRelated(found, false);
        relatedHeader.setText("Đang đợi video chạy rồi mới tìm các phần tiếp theo…");
        relatedGate.arm(sourceSequence);
        if (ready) onVideoReadyForRelated(); // video đã chạy trước khi có tên (YouTube lấy tên sau)
    }

    /** Video vừa chạy được: hẹn giờ rồi mới quét tập kế. */
    private void onVideoReadyForRelated() {
        long wait = relatedGate.videoReady(sourceSequence);
        if (wait < 0) return;
        handler.removeCallbacks(startRelatedRunnable);
        handler.postDelayed(startRelatedRunnable, wait);
    }

    private final Runnable startRelatedRunnable = new Runnable() {
        @Override
        public void run() {
            if (relatedGate.due(sourceSequence)) startPendingRelated();
        }
    };

    private void startPendingRelated() {
        handler.removeCallbacks(startRelatedRunnable);
        FbExtractor.Video found = relatedPending;
        relatedPending = null;
        if (found == null || isFinishing()) return;
        updateRescanButtons();
        scanRelated(found, false);
    }

    private void cancelRelatedWait() {
        boolean wasWaiting = relatedPending != null;
        relatedGate.cancel();
        handler.removeCallbacks(startRelatedRunnable);
        relatedPending = null;
        if (wasWaiting) updateRescanButtons(); // nút không còn chữ "Quét ngay" của video cũ
    }

    /** Đặt lại giao diện danh sách tập kế cho video {@code found}, chưa gọi mạng. */
    private void prepareRelated(final FbExtractor.Video found, final boolean deep) {
        if (!deep) {
            relatedBox.removeAllViews();
            relatedItems = new ArrayList<FbExtractor.RelatedItem>();
            findingEpisode = 0;
        }
        final boolean isYoutube = "yt".equals(found.platform) || YtExtractor.isYouTubeUrl(found.sourceUrl);
        relatedYoutube = isYoutube;
        relatedSource = found;
        relatedTitle = found.title;
        relatedLoading = true;
        updateRescanButtons();
        refreshEpisodes();
    }

    private void scanRelated(final FbExtractor.Video found, final boolean deep) {
        final boolean isYoutube = "yt".equals(found.platform) || YtExtractor.isYouTubeUrl(found.sourceUrl);
        relatedHeader.setText(deep ? "Đang quét kỹ các phần tiếp theo…"
                : (isYoutube ? "Đang tìm video YouTube tiếp theo…" : "Đang tìm các phần Facebook tiếp theo…"));
        final int seq = sourceSequence;
        final long curDurMs = currentDurationForRelated(found); // đọc ở luồng chính, vì trình phát chỉ cho đọc ở đây
        new Thread() {
            @Override
            public void run() {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND); // nhường mạng và CPU cho video
                List<FbExtractor.RelatedItem> raw = isYoutube
                        ? YtExtractor.findRelatedVideos(found, deep)
                        : FbExtractor.findRelatedVideos(found, deep);
                final List<FbExtractor.RelatedItem> list = withSeriesMemory(found, isYoutube ? "yt" : "fb", raw, curDurMs);
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || seq != sourceSequence) return;
                        relatedItems = list;
                        relatedLoading = false;
                        relatedHintText = seriesHint(list, found.title, deep);
                        updateRelatedHint();
                        updateRescanButtons();
                        if (deep) toast(rescanSummary(list, found.title));
                        renderRelated();
                    }
                });
            }
        }.start();
    }

    /** Danh sách đang hiển thị: {@link #relatedItems} sau khi áp bộ lọc "Chỉ cùng kênh" và "Ẩn video ngắn". */
    private List<FbExtractor.RelatedItem> shownRelated() {
        if (!filterSameChannel && !filterHideShort) return relatedItems;
        String channel = relatedSource == null ? null : relatedSource.channel;
        return SeriesScanPlan.filter(relatedItems, channel, currentDurationForRelated(relatedSource),
                filterSameChannel, filterHideShort);
    }

    /** Vẽ lại danh sách phần tiếp theo ở trang chi tiết (và bảng tập khi xem ngang) từ {@link #relatedItems}. */
    private void renderRelated() {
        if (relatedBox == null || relatedHeader == null) return;
        relatedBox.removeAllViews();
        refreshRelatedTools();
        refreshEpisodes();
        if (relatedItems.isEmpty()) {
            relatedHeader.setText("Không tìm thấy phần tiếp theo công khai.");
            return;
        }
        List<FbExtractor.RelatedItem> shown = shownRelated();
        relatedHeader.setText("Các phần tiếp theo & liên quan ("
                + (shown.size() == relatedItems.size() ? "" + shown.size() : shown.size() + "/" + relatedItems.size())
                + ")");
        if (shown.isEmpty()) {
            TextView none = label(this, "Không có video nào khớp bộ lọc.", 13, DIM);
            none.setPadding(dp(4), dp(6), dp(4), 0);
            relatedBox.addView(none);
            return;
        }
        for (FbExtractor.RelatedItem item : shown) {
            relatedBox.addView(relatedCard(item, relatedYoutube, false), spaced(6));
        }
    }

    private void refreshRelatedTools() {
        fillRelatedTools(relatedTools);
        fillRelatedTools(episodesTools);
    }

    private TextView toolChip(String text, boolean on, View.OnClickListener listener) {
        TextView chip = pill(this, (on ? "✓ " : "") + text, on ? ACCENT : PANEL, listener);
        chip.setTextSize(12);
        chip.setPadding(dp(12), 0, dp(12), 0);
        return chip;
    }

    private HorizontalScrollView chipRow(LinearLayout row) {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.addView(row);
        return scroll;
    }

    /** Hàng bộ lọc ("Chỉ cùng kênh", "Ẩn video ngắn") và dòng "còn thiếu tập N" kèm nút "Tìm tập N". */
    private void fillRelatedTools(LinearLayout box) {
        if (box == null) return;
        box.removeAllViews();
        if (relatedSource == null || relatedItems.isEmpty()) {
            box.setVisibility(View.GONE);
            return;
        }
        box.setVisibility(View.VISIBLE);

        LinearLayout filters = row(this);
        String channel = relatedSource.channel;
        if (channel != null && !channel.trim().isEmpty() && SeriesScanPlan.anyChannelKnown(relatedItems)) {
            filters.addView(toolChip("Chỉ cùng kênh", filterSameChannel, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    filterSameChannel = !filterSameChannel;
                    renderRelated();
                }
            }), size(this, -2, 30, 0));
        }
        filters.addView(toolChip("Ẩn video ngắn", filterHideShort, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                filterHideShort = !filterHideShort;
                renderRelated();
            }
        }), size(this, -2, 30, filters.getChildCount() == 0 ? 0 : 6));
        box.addView(chipRow(filters), spaced(2));

        List<Integer> missing = EpisodeTitle.parse(relatedTitle).finalEp ? new ArrayList<Integer>()
                : SeriesScanPlan.missingEpisodes(relatedItems, relatedTitle, SeriesScanPlan.MISSING_CAP);
        if (missing.isEmpty()) return;
        TextView note = label(this, "Còn thiếu " + SeriesScanPlan.missingLabel(missing) + ". Bấm để tìm riêng:", 12, MARK);
        note.setPadding(dp(2), dp(6), 0, dp(2));
        box.addView(note);
        LinearLayout buttons = row(this);
        for (int i = 0; i < missing.size(); i++) {
            final int ep = missing.get(i);
            boolean busy = findingEpisode == ep;
            TextView b = toolChip(busy ? "Đang tìm tập " + ep + "…" : "Tìm tập " + ep, false,
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            findOneEpisode(ep);
                        }
                    });
            b.setAlpha(findingEpisode != 0 && !busy ? 0.5f : 1f);
            buttons.addView(b, size(this, -2, 30, i == 0 ? 0 : 6));
        }
        box.addView(chipRow(buttons));
    }

    /** Nút "Tìm tập N": tìm riêng một tập còn thiếu rồi gộp vào danh sách. */
    private void findOneEpisode(final int episode) {
        final FbExtractor.Video src = relatedSource;
        if (src == null || src.title == null) return;
        if (relatedLoading || relatedPending != null) {
            toast("Đang quét, đợi một chút…");
            return;
        }
        if (findingEpisode != 0) {
            toast("Đang tìm tập " + findingEpisode + "…");
            return;
        }
        final boolean isYoutube = relatedYoutube;
        final int seq = sourceSequence;
        final long curDurMs = currentDurationForRelated(src);
        final List<FbExtractor.RelatedItem> base = new ArrayList<FbExtractor.RelatedItem>(relatedItems);
        findingEpisode = episode;
        refreshRelatedTools();
        new Thread() {
            @Override
            public void run() {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                List<FbExtractor.RelatedItem> got = isYoutube ? YtExtractor.findEpisode(src, episode)
                        : FbExtractor.findEpisode(src, episode);
                final List<FbExtractor.RelatedItem> merged;
                if (got.isEmpty()) {
                    merged = null;
                } else {
                    List<FbExtractor.RelatedItem> raw = new ArrayList<FbExtractor.RelatedItem>(base);
                    raw.addAll(got);
                    merged = withSeriesMemory(src, isYoutube ? "yt" : "fb", raw, curDurMs);
                }
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || seq != sourceSequence) return;
                        findingEpisode = 0;
                        if (merged == null) {
                            refreshRelatedTools();
                            toast("Chưa thấy tập " + episode + ". Có thể chưa được đăng hoặc đặt tên khác");
                            return;
                        }
                        relatedItems = merged;
                        relatedHintText = seriesHint(merged, src.title, false);
                        updateRelatedHint();
                        renderRelated();
                        toast("Đã tìm thấy tập " + episode);
                    }
                });
            }
        }.start();
    }

    /** Nút "Quét lại": quét sâu hơn (nhiều câu tìm hơn) cho video đang xem. */
    private void rescanRelated() {
        if (currentId == null) return;
        if (relatedPending != null) { // đang đợi video chạy: người dùng muốn quét ngay thì quét ngay
            relatedGate.cancel();
            startPendingRelated();
            return;
        }
        if (relatedLoading) {
            toast("Đang quét, đợi một chút…");
            return;
        }
        if (relatedSource == null) {
            toast("Video chưa tải xong nên chưa quét được. Thử lại sau vài giây");
            return;
        }
        loadRelatedVideos(relatedSource, true);
    }

    private void updateRescanButtons() {
        boolean waiting = relatedPending != null; // đang đợi video chạy: bấm để quét ngay
        String text = waiting ? "⟳ Quét ngay" : (relatedLoading ? "Đang quét…" : "⟳ Quét lại");
        float alpha = relatedLoading && !waiting ? 0.6f : 1f;
        if (rescanButton != null) {
            rescanButton.setText(text);
            rescanButton.setAlpha(alpha);
        }
        if (episodesRescanButton != null) {
            episodesRescanButton.setText(text);
            episodesRescanButton.setAlpha(alpha);
        }
    }

    /**
     * Dòng báo dưới tiêu đề danh sách: "Đây là tập cuối", hoặc thiếu tập (sẽ phát tập sau gần nhất); null nếu không
     * có gì cần báo.
     */
    private String seriesHint(List<FbExtractor.RelatedItem> list, String title, boolean deepDone) {
        if (title == null) return null;
        SeriesMemory.NextPlan plan = SeriesMemory.planNext(list, currentId, title);
        EpisodeTitle cur = EpisodeTitle.parse(title);
        if (plan.item == null && plan.finalEpisode) return "Đây là tập cuối của phim.";
        if (plan.hasGap()) {
            return "Chưa tìm thấy " + plan.missingLabel() + (deepDone ? " dù đã quét kỹ" : "")
                    + ". Hết tập này sẽ phát tập " + plan.playingEpisode + ".";
        }
        if (deepDone && cur.episode > 0 && !FbExtractor.hasExactNext(list, cur)) {
            return "Quét kỹ xong nhưng chưa thấy tập " + (cur.episodeEnd + 1) + ".";
        }
        return null;
    }

    private String rescanSummary(List<FbExtractor.RelatedItem> list, String title) {
        EpisodeTitle cur = EpisodeTitle.parse(title);
        if (cur.finalEp) return "Quét lại xong: đây là tập cuối";
        if (cur.episode > 0) {
            return FbExtractor.hasExactNext(list, cur) ? "Quét lại xong: đã có tập " + (cur.episodeEnd + 1)
                    : "Quét lại xong: chưa thấy tập " + (cur.episodeEnd + 1);
        }
        return "Quét lại xong: " + list.size() + " video";
    }

    private void updateRelatedHint() {
        boolean show = relatedHintText != null && relatedHintText.length() > 0;
        if (relatedHint != null) {
            relatedHint.setText(show ? relatedHintText : "");
            relatedHint.setVisibility(show ? View.VISIBLE : View.GONE);
        }
        if (episodesHint != null) {
            episodesHint.setText(show ? relatedHintText : "");
            episodesHint.setVisibility(show ? View.VISIBLE : View.GONE);
        }
    }

    /**
     * Một dòng video liên quan / phần tiếp theo: ảnh bìa bên trái (thời lượng ở góc ảnh), nhãn và tiêu đề ở giữa,
     * nút ＋ thêm vào hàng đợi ở cuối. Dùng cho danh sách dọc và cho bảng danh sách tập khi xem ngang.
     */
    private View relatedCard(final FbExtractor.RelatedItem item, boolean isYoutube, final boolean fromPanel) {
        LinearLayout card = row(this);
        card.setBackground(pressable(this, PANEL, 10));
        card.setPadding(dp(8), dp(8), dp(2), dp(8));
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (fromPanel) playFromEpisodes(item);
                else openLink(item.url);
            }
        });

        card.addView(coverView(item.id, item.thumbnail, isYoutube, item.url, item.durationMs), size(this, 100, 56, 0));

        LinearLayout info = column(this);
        TextView badge = label(this,
                item.isNextPart ? "Phần tiếp" : (item.isPrevPart ? "Tập trước" : "Liên quan"),
                11, item.isNextPart ? (isYoutube ? 0xFFEA4335 : ACCENT) : DIM);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setPadding(0, 0, 0, dp(2));
        info.addView(badge);

        final TextView name = label(this, item.title, 13, TEXT);
        applyTitleExpansion(name, expandedTitles.contains(item.id));
        info.addView(name);
        // Chạm vào chữ thì mở rộng cho đọc đủ tên, chạm lần nữa thì thu lại. Chạm ảnh bìa hoặc phần còn lại thì phát.
        info.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean expand = !expandedTitles.contains(item.id);
                if (expand) expandedTitles.add(item.id);
                else expandedTitles.remove(item.id);
                applyTitleExpansion(name, expand);
            }
        });
        LinearLayout.LayoutParams infoParams = new LinearLayout.LayoutParams(0, -2, 1);
        infoParams.leftMargin = dp(10);
        card.addView(info, infoParams);

        card.addView(queueToggle(new WatchQueue.Entry(item.id, item.url, item.title, item.thumbnail, item.durationMs)),
                size(this, 36, 40, 0));
        return card;
    }

    private static void applyTitleExpansion(TextView name, boolean expanded) {
        name.setMaxLines(expanded ? Integer.MAX_VALUE : 2);
        name.setEllipsize(expanded ? null : TextUtils.TruncateAt.END);
    }

    /** Ảnh bìa có ô thời lượng ở góc dưới phải, dùng cho danh sách tập, hàng đợi. */
    private FrameLayout coverView(String id, String thumbnail, boolean isYoutube, String pageUrl, long durationMs) {
        FrameLayout cover = new FrameLayout(this);
        ImageView picture = new ImageView(this);
        picture.setBackground(round(this, PANEL_HI, 8));
        picture.setClipToOutline(true);
        bindCover(id, thumbnail, isYoutube, pageUrl, picture);
        cover.addView(picture, new FrameLayout.LayoutParams(-1, -1));
        if (durationMs > 0) {
            TextView dur = label(this, time((int) durationMs), 11, Color.WHITE);
            dur.setBackground(round(this, 0xCC000000, 4));
            dur.setPadding(dp(4), dp(1), dp(4), dp(1));
            FrameLayout.LayoutParams durPos = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
            durPos.setMargins(0, 0, dp(4), dp(4));
            cover.addView(dur, durPos);
        }
        return cover;
    }

    /**
     * Gắn ảnh bìa cho một video. Ưu tiên ảnh đã lưu trong máy (video từng mở, không tốn mạng), rồi địa chỉ ảnh đi kèm,
     * rồi ảnh dựng từ mã video (YouTube, có cỡ dự phòng), rồi với Facebook thì đọc thẻ og:image ở phần đầu trang video.
     * Không có gì thì hiện ô xám có biểu tượng phát.
     */
    private void bindCover(String id, String thumbnail, boolean isYoutube, String pageUrl, ImageView picture) {
        if (id != null && id.matches("[A-Za-z0-9_-]{1,40}")) {
            Bitmap saved = thumbnail(id);
            if (saved != null) {
                picture.setTag(null);
                picture.setScaleType(ImageView.ScaleType.CENTER_CROP);
                picture.setImageBitmap(saved);
                return;
            }
        }
        String given = thumbnail != null && thumbnail.startsWith("http") ? thumbnail : null;
        String url = given;
        String backup = null;
        String page = null;
        if (isYoutube) {
            String medium = YtExtractor.thumbUrlForId(id);
            String large = YtExtractor.hqThumbUrlForId(id);
            if (given == null) {
                url = medium;
                backup = large;
            } else {
                backup = medium != null ? medium : large;
            }
        } else if (pageUrl != null && FbExtractor.isFacebookUrl(pageUrl)) {
            page = pageUrl;
        }
        thumbs.load(url, backup, page, picture);
    }

    // ---------------------------------------------------------------- hàng đợi "Xem sau"

    /** Nút ＋ (thêm) / ✓ (đã trong hàng đợi) ở cuối dòng video; chạm để đổi qua lại. */
    private TextView queueToggle(final WatchQueue.Entry entry) {
        final TextView button = label(this, "", 22, DIM);
        button.setGravity(Gravity.CENTER);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setBackground(pressable(this, 0, 20));
        showQueueState(button, queue.contains(entry.id));
        button.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (queue.contains(entry.id)) {
                    queue.remove(entry.id);
                    toast("Đã bỏ khỏi hàng đợi");
                } else {
                    int result = queue.add(entry);
                    toast(result == WatchQueue.FULL ? "Hàng đợi đã đầy (tối đa " + WatchQueue.MAX + " video)"
                            : "Đã thêm vào hàng đợi (" + queue.size() + ")");
                }
                showQueueState(button, queue.contains(entry.id));
            }
        });
        return button;
    }

    private void showQueueState(TextView button, boolean queued) {
        button.setText(queued ? "✓" : "+");
        button.setTextColor(queued ? ACCENT : DIM);
        button.setContentDescription(queued ? "Bỏ khỏi hàng đợi" : "Thêm vào hàng đợi xem sau");
    }

    /** Một dòng của mục "Hàng đợi" ở Trang chủ: chạm để phát ngay, ✕ để bỏ khỏi hàng đợi. */
    private View queueCard(final WatchQueue.Entry entry) {
        boolean isYoutube = YtExtractor.isYouTubeUrl(entry.url);
        LinearLayout card = row(this);
        card.setBackground(pressable(this, PANEL, 12));
        card.setPadding(dp(8), dp(8), dp(2), dp(8));
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openLink(entry.url);
            }
        });
        card.addView(coverView(entry.id, entry.thumbnail, isYoutube, entry.url, entry.durationMs), size(this, 104, 58, 0));

        LinearLayout info = column(this);
        TextView title = label(this, FbExtractor.cleanTitle(entry.title), 14, TEXT);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(title);
        info.addView(label(this, isYoutube ? "YouTube" : "Facebook", 12, DIM));
        LinearLayout.LayoutParams infoParams = new LinearLayout.LayoutParams(0, -2, 1);
        infoParams.leftMargin = dp(10);
        card.addView(info, infoParams);

        card.addView(icon(this, R.drawable.ic_close, 0, "Bỏ khỏi hàng đợi", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                queue.remove(entry.id);
                refreshLibrary();
            }
        }), size(this, 36, 36, 0));
        return card;
    }

    // ---------------------------------------------------------------- bảng danh sách tập (xem ngang)

    /** Dựng sẵn lớp phủ: nền tối nhẹ (chạm để đóng) + bảng bên phải gồm tiêu đề, nút đóng và danh sách cuộn. */
    private void buildEpisodesPanel() {
        episodesLayer = new FrameLayout(this);
        episodesLayer.setVisibility(View.GONE);

        View.OnClickListener close = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeEpisodes(true);
            }
        };
        episodesScrim = new View(this);
        episodesScrim.setBackgroundColor(0x55000000);
        episodesScrim.setOnClickListener(close);
        episodesLayer.addView(episodesScrim, new FrameLayout.LayoutParams(-1, -1));

        episodesPanel = column(this);
        episodesPanel.setBackgroundColor(0xF2111419);
        episodesPanel.setClickable(true); // chạm vào khoảng trống trong bảng không lọt xuống khung video

        LinearLayout head = row(this);
        head.setPadding(dp(14), dp(4), dp(4), dp(4));
        episodesTitle = label(this, "Danh sách tập", 14, TEXT);
        episodesTitle.setTypeface(Typeface.DEFAULT_BOLD);
        episodesTitle.setSingleLine(true);
        episodesTitle.setEllipsize(TextUtils.TruncateAt.END);
        head.addView(episodesTitle, new LinearLayout.LayoutParams(0, -2, 1));
        episodesRescanButton = pill(this, "⟳ Quét lại", PANEL_HI, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                rescanRelated();
            }
        });
        episodesRescanButton.setTextSize(12);
        episodesRescanButton.setPadding(dp(10), 0, dp(10), 0);
        episodesRescanButton.setContentDescription("Quét lại các phần tiếp theo, tìm kỹ hơn");
        head.addView(episodesRescanButton, size(this, -2, 30, 6));
        head.addView(icon(this, R.drawable.ic_close, 0, "Đóng danh sách tập", close), size(this, 40, 40, 0));
        episodesPanel.addView(head);
        episodesHint = label(this, "", 12, MARK);
        episodesHint.setPadding(dp(14), dp(2), dp(10), dp(4));
        episodesHint.setVisibility(View.GONE);
        episodesPanel.addView(episodesHint);
        episodesTools = column(this);
        episodesTools.setPadding(dp(8), 0, dp(4), dp(4));
        episodesTools.setVisibility(View.GONE);
        episodesPanel.addView(episodesTools);

        ScrollView scroll = new ScrollView(this);
        episodesList = column(this);
        episodesList.setPadding(dp(10), dp(2), dp(10), dp(12));
        scroll.addView(episodesList);
        episodesPanel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        episodesLayer.addView(episodesPanel, new FrameLayout.LayoutParams(dp(300), -1, Gravity.RIGHT));
        stage.addView(episodesLayer, new FrameLayout.LayoutParams(-1, -1));
    }

    private void openEpisodes() {
        if (episodesLayer == null || !fullscreen || currentId == null) return;
        int panelWidth = Math.max(dp(240), Math.min(dp(400), Math.round(stage.getWidth() * 0.4f)));
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) episodesPanel.getLayoutParams();
        p.width = panelWidth;
        episodesPanel.setLayoutParams(p);
        episodesPanel.animate().cancel();
        episodesScrim.animate().cancel();
        episodesOpen = true;
        handler.removeCallbacks(hideControlsRunnable);
        setStageOverlayVisible(false);
        setControlsVisible(false);
        rebuildEpisodes();
        episodesPanel.setTranslationX(panelWidth);
        episodesScrim.setAlpha(0f);
        episodesLayer.setVisibility(View.VISIBLE);
        episodesPanel.animate().translationX(0f).setDuration(180).start();
        episodesScrim.animate().alpha(1f).setDuration(180).start();
    }

    /** Đóng bảng. animate = false: ẩn ngay (thoát toàn màn hình, mở video khác). */
    private void closeEpisodes(boolean animate) {
        if (episodesLayer == null) return;
        boolean wasOpen = episodesOpen;
        episodesOpen = false;
        episodesPanel.animate().cancel();
        episodesScrim.animate().cancel();
        if (!animate || !wasOpen) {
            episodesLayer.setVisibility(View.GONE);
        } else {
            episodesScrim.animate().alpha(0f).setDuration(150).start();
            episodesPanel.animate().translationX(episodesPanel.getWidth()).setDuration(150)
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            if (!episodesOpen) episodesLayer.setVisibility(View.GONE);
                        }
                    }).start();
        }
        if (wasOpen) showControlsTemporarily(isPlayingNow());
    }

    /** Danh sách vừa tải xong hoặc vừa đổi: bảng đang mở thì vẽ lại cho khớp. */
    private void refreshEpisodes() {
        if (episodesOpen) rebuildEpisodes();
    }

    private void rebuildEpisodes() {
        if (episodesList == null) return;
        episodesList.removeAllViews();
        if (relatedItems.isEmpty()) {
            episodesTitle.setText("Danh sách tập");
            TextView empty = label(this, relatedLoading ? "Đang tìm…" : "Không tìm thấy phần tiếp theo công khai.",
                    13, DIM);
            empty.setPadding(dp(4), dp(10), dp(4), 0);
            episodesList.addView(empty);
            return;
        }
        List<FbExtractor.RelatedItem> shown = shownRelated();
        episodesTitle.setText("Danh sách tập ("
                + (shown.size() == relatedItems.size() ? "" + shown.size() : shown.size() + "/" + relatedItems.size())
                + ")");
        if (shown.isEmpty()) {
            TextView none = label(this, "Không có video nào khớp bộ lọc.", 13, DIM);
            none.setPadding(dp(4), dp(10), dp(4), 0);
            episodesList.addView(none);
            return;
        }
        for (FbExtractor.RelatedItem item : shown) {
            episodesList.addView(relatedCard(item, relatedYoutube, true), spaced(6));
        }
    }

    /** Chọn một tập trong bảng: đóng bảng rồi mở video đó và vẫn ở toàn màn hình. */
    private void playFromEpisodes(FbExtractor.RelatedItem item) {
        closeEpisodes(true);
        autoNextOpening = fullscreen;
        openLink(item.url);
    }

    /**
     * Nhớ các tập của series đang xem và gộp với những tập đã thấy trước đó, để chuyển từ tập 1 sang tập 2
     * vẫn còn tập 3, 4, 5... trong danh sách. Chạy ở luồng nền.
     */
    /** Độ dài video đang xem (mili giây) để lọc gợi ý lạc đề; 0 là chưa biết. Gọi ở luồng chính. */
    private long currentDurationForRelated(FbExtractor.Video found) {
        if (found != null && found.durationMs > 0) return found.durationMs;
        if (usingYtWeb) return Math.max(0, ytWebDurMs);
        if (exoPlayer != null) {
            long d = exoPlayer.getDuration();
            if (d > 0) return d; // chưa biết thì là số âm (TIME_UNSET)
        }
        return 0;
    }

    private List<FbExtractor.RelatedItem> withSeriesMemory(FbExtractor.Video found, String platform,
                                                           List<FbExtractor.RelatedItem> raw, long curDurMs) {
        try {
            String title = found.title;
            if (title != null && found.id != null && found.sourceUrl != null
                    && FbExtractor.extractPartNumber(title) > 0) {
                seriesMemory.remember(platform, found.id, found.sourceUrl, title, found.durationMs);
                seriesMemory.rememberFound(platform, title, raw);
            }
            return SeriesMemory.arrange(raw, title == null ? null : seriesMemory.episodes(platform, title),
                    found.id, title, curDurMs);
        } catch (Throwable e) {
            return raw;
        }
    }

    private void playStream(FbExtractor.Video found) {
        if (httpDataSourceFactory != null) {
            httpDataSourceFactory.setUserAgent(STREAM_UA);
            httpDataSourceFactory.setDefaultRequestProperties(new HashMap<String, String>());
        }

        FbExtractor.Stream dashVideo = found.videoStreamForLabel(selectedQuality);
        FbExtractor.Stream dashAudio = found.bestAudioStream();

        if (dashVideo != null && dashAudio != null && exoPlayer != null) {
            selectedQuality = dashVideo.label();
            updateQualityBadge(selectedQuality);
            sourceLabel.setText("Đang xem trực tiếp (" + selectedQuality + " gốc)");
            videoSurface.setVisibility(View.VISIBLE);
            exoPlayer.setVideoSurfaceView(videoSurface);

            MediaSource videoSource = new ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(Uri.parse(dashVideo.url)));
            MediaSource audioSource = new ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.fromUri(Uri.parse(dashAudio.url)));
            MergingMediaSource merged = new MergingMediaSource(videoSource, audioSource);

            exoPlayer.setMediaSource(merged);
            if (resumeAt > 0) {
                exoPlayer.seekTo(resumeAt);
            }
            exoPlayer.prepare();
            exoPlayer.setPlayWhenReady(autoPlay);
            return;
        }

        if (selectedQuality == null) {
            selectedQuality = found.hdUrl != null ? "HD" : "SD";
        }
        updateQualityBadge(selectedQuality);
        String url = found.urlForQuality(selectedQuality);
        if (url == null) {
            sourceLabel.setText("Video này không xem trực tiếp được. Bấm tải về rồi xem.");
            return;
        }
        sourceLabel.setText("Đang xem trực tiếp (" + selectedQuality + ")");
        startExoUri(Uri.parse(url));
    }

    private void startExoUri(Uri uri) {
        if (exoPlayer == null) return;
        videoSurface.setVisibility(View.VISIBLE);
        exoPlayer.setVideoSurfaceView(videoSurface);
        exoPlayer.setMediaItem(MediaItem.fromUri(uri));
        if (resumeAt > 0) {
            exoPlayer.seekTo(resumeAt);
        }
        exoPlayer.prepare();
        exoPlayer.setPlayWhenReady(autoPlay);
    }

    // ---------------------------------------------------------------- trình phát ExoPlayer (Facebook)

    /** Thông số bộ đệm hợp với máy này: đọc RAM vật lý, cờ máy RAM thấp và giới hạn bộ nhớ app được cấp. */
    private PlayBuffer.Config playBufferForDevice() {
        long totalRam = 0;
        boolean lowRam = false;
        try {
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(info);
                totalRam = info.totalMem;
                lowRam = am.isLowRamDevice();
            }
        } catch (RuntimeException ignored) {
            // không đọc được thì coi như máy yếu (totalRam = 0)
        }
        return PlayBuffer.forDevice(totalRam, Runtime.getRuntime().maxMemory(), lowRam);
    }

    private void initExoPlayer() {
        httpDataSourceFactory = new DefaultHttpDataSource.Factory()
                .setUserAgent(STREAM_UA)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(20000)
                .setReadTimeoutMs(30000);
        dataSourceFactory = new DefaultDataSource.Factory(this, httpDataSourceFactory)
                .setTransferListener(netCounter);

        // Đệm trước nhiều khi mạng còn chạy được, để che những lúc kết nối bị treo; máy ít RAM thì đệm ít hơn
        PlayBuffer.Config buffer = playBufferForDevice();
        DefaultLoadControl loadControl = new DefaultLoadControl.Builder()
                .setBufferDurationsMs(buffer.minMs, buffer.maxMs,
                        PlayBuffer.FOR_PLAYBACK_MS, PlayBuffer.AFTER_REBUFFER_MS)
                .setTargetBufferBytes(buffer.maxBytes)
                .build();

        AudioAttributes audioAttrs = new AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build();

        exoPlayer = new ExoPlayer.Builder(this)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(dataSourceFactory))
                .setLoadControl(loadControl)
                .setAudioAttributes(audioAttrs, true)
                .setHandleAudioBecomingNoisy(false) // do noisyReceiver lo, có bỏ qua tín hiệu chập chờn ngay sau khi bấm phát
                .setWakeMode(C.WAKE_MODE_NETWORK)
                .build();
        exoPlayer.setRepeatMode(loopEnabled ? Player.REPEAT_MODE_ONE : Player.REPEAT_MODE_OFF);

        exoPlayer.addListener(new Player.Listener() {
            @Override
            public void onVideoSizeChanged(VideoSize size) {
                if (size.width > 0 && size.height > 0) {
                    videoWidth = size.width;
                    videoHeight = size.height;
                    if (fullscreen) applyFullscreenOrientation(); // video khác chiều thì xoay theo
                    sizeStage();
                }
            }

            @Override
            public void onPlaybackStateChanged(int state) {
                if (usingYtWeb) return;
                setBuffering(state == Player.STATE_BUFFERING);
                if (state == Player.STATE_BUFFERING) {
                    if (currentId != null && !playingLocal) {
                        String q = selectedQuality != null ? selectedQuality : "HD";
                        sourceLabel.setText("Đang đệm dữ liệu (" + q + ")…");
                    }
                } else if (state == Player.STATE_READY) {
                    ready = true;
                    onVideoReadyForRelated();
                    if (currentId != null && !playingLocal) {
                        String q = selectedQuality != null ? selectedQuality : "HD";
                        sourceLabel.setText("Đang xem trực tiếp (" + q + " gốc)");
                    }
                    long duration = exoPlayer.getDuration();
                    if (duration > 0) {
                        seekBar.setMax((int) duration);
                        timeTotal.setText(time((int) duration));
                    }
                    applyPlaybackSpeed();
                    if (BackgroundPolicy.autoPlayOnReady(autoPlay, resumed, canKeepPlayingInBackground())) {
                        exoPlayer.play();
                        syncPlayState(true, true);
                    } else {
                        if (autoPlay && exoPlayer.getPlayWhenReady()) exoPlayer.pause(); // đang ở nền: đứng yên chờ quay lại
                        syncPlayState(exoPlayer.isPlaying(), false);
                    }
                    autoPlay = false;
                } else if (state == Player.STATE_ENDED) {
                    syncPlayState(false, true);
                    onVideoEnded();
                }
            }

            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                if (!usingYtWeb && ready) {
                    syncPlayState(isPlaying, false);
                }
            }

            @Override
            public void onPlayWhenReadyChanged(boolean playWhenReady, int reason) {
                if (usingYtWeb || playWhenReady) return;
                if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS) {
                    diag("Facebook bị dừng vì app khác chiếm âm thanh (mất quyền âm thanh)");
                } else if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE) {
                    diag("Facebook bị dừng do thiết bị ngoài ra lệnh (tai nghe, loa, xe...)");
                } else if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_SUPPRESSED_TOO_LONG) {
                    diag("Facebook bị dừng vì bị tạm ngưng âm thanh quá lâu");
                }
            }

            @Override
            public void onPlaybackSuppressionReasonChanged(int reason) {
                if (!usingYtWeb && reason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS) {
                    diag("Facebook tạm ngưng vì app khác đang chiếm âm thanh");
                }
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                if (usingYtWeb) return;
                setBuffering(false);
                ready = false;
                if (relatedGate.videoFailed(sourceSequence)) startPendingRelated(); // video không phát được thì khỏi nhường mạng
                if (currentId != null) resolved.remove(currentId);
                sourceLabel.setTextColor(ERROR);
                sourceLabel.setText("Không phát được (" + error.getErrorCodeName() + "). "
                        + (playingLocal ? "Hãy mở file trong Thư viện của máy."
                        : "Về Trang chủ rồi chọn lại, hoặc tải về rồi xem."));
            }
        });
    }

    private void stopPlayer() {
        ready = false;
        handler.removeCallbacks(hideControlsRunnable);
        if (centerOverlay != null) setStageOverlayVisible(false);
        handler.removeCallbacks(singleTapRunnable);
        handler.removeCallbacks(seekChainEnd);
        handler.removeCallbacks(longPressRunnable);
        tapGesture.reset();
        if (seekHint != null) seekHint.setVisibility(View.GONE);
        longPressActive = false;
        isSeekSwiping = false;
        holdBoost = false;
        showLoading(false);

        abandonOpenTimer();
        usingYtWeb = false;
        ytWebPlaying = false;
        ytWebUserPaused = false;
        ytWebPosMs = 0;
        ytWebDurMs = 0;
        ytSelectedQuality = "auto";
        if (ytWebPlayer != null) {
            ytWebPlayer.stopLoading();
            ytWebPlayer.loadUrl("about:blank");
            ytWebPlayer.setVisibility(View.GONE);
        }

        if (exoPlayer != null) {
            exoPlayer.stop();
            exoPlayer.clearMediaItems();
        }
        if (videoSurface != null) {
            videoSurface.setVisibility(View.INVISIBLE);
        }
    }

    private boolean isPlayingNow() {
        if (usingYtWeb) return ytWebPlaying;
        return exoPlayer != null && exoPlayer.isPlaying();
    }

    private void togglePlay() {
        cancelAutoNextCountdown();
        idleTouch();
        if (!ready) return;
        if (usingYtWeb) {
            watchUser(ytWebPlaying ? "bấm dừng" : "bấm phát");
            if (ytWebPlaying) {
                ytWebUserPaused = true;
                evalYtJs("var v=document.querySelector('video');if(v)v.pause();");
                ytWebPlaying = false;
                savePosition();
                syncPlayState(false, true);
                if (inBackgroundMode) {
                    // Giữ thông báo ở trạng thái tạm dừng: nếu bỏ hẳn, Android coi app đã xong việc và có thể
                    // dọn mất, khi đó bấm phát trên tai nghe sẽ không còn ai nhận.
                    bgNotify(false);
                    scheduleBgIdle();
                } else {
                    PlaybackService.stop(this);
                }
            } else {
                lastPlayRequestAt = SystemClock.elapsedRealtime();
                ytWebUserPaused = false;
                handler.removeCallbacks(bgIdleRunnable);
                if (!resumed && !inBackgroundMode && ytBgPlayEnabled && currentIsYoutube) {
                    // Bấm phát từ tai nghe khi app đang ở nền (đã dọn chế độ nền do tạm dừng lâu hoặc hẹn giờ)
                    inBackgroundMode = true;
                    bgSince = SystemClock.elapsedRealtime();
                    bgGraceMs = 4000;
                    if (ytWebPlayer != null) {
                        ytWebPlayer.onResume();
                        ytWebPlayer.resumeTimers();
                    }
                    startBgLowQuality();
                }
                evalYtJs("var v=document.querySelector('video');if(v){v.muted=false;v.play();}");
                ytWebPlaying = true;
                applyPlaybackSpeed();
                syncPlayState(true, true);
                if (inBackgroundMode) {
                    bgNotify(true);
                    handler.removeCallbacks(bgKeepAliveRunnable);
                    handler.post(bgKeepAliveRunnable);
                }
            }
            return;
        }
        if (exoPlayer == null) return;
        if (exoPlayer.isPlaying()) {
            exoPlayer.pause();
            savePosition();
            syncPlayState(false, true);
            PlaybackService.stop(this);
        } else {
            lastPlayRequestAt = SystemClock.elapsedRealtime();
            exoPlayer.play();
            applyPlaybackSpeed();
            syncPlayState(true, true);
        }
    }

    private int position() {
        if (usingYtWeb) return Math.max(0, ytWebPosMs);
        if (exoPlayer == null) return resumeAt;
        return (int) Math.max(0, exoPlayer.getCurrentPosition());
    }

    private void seek(int ms) {
        if (!ready) return;
        autoNextDoneFor = null; // tua lại thì lần hết video sau vẫn tự phát tiếp
        if (usingYtWeb) {
            posGuard.userSeek(); // người dùng tự tua: đừng ép về vị trí cũ sau quảng cáo
            watchUser("tua");
            int dur = ytWebDurMs;
            ms = Math.max(0, dur > 0 ? Math.min(ms, dur) : ms);
            resumeAt = ms;
            ytWebPosMs = ms;
            float sec = ms / 1000f;
            evalYtJs("var v=document.querySelector('video');if(v)v.currentTime=" + sec + ";");
            seekBar.setProgress(ms);
            timeNow.setText(time(ms));
            store.savePosition(currentId, ms, Math.max(0, dur));
            return;
        }
        if (exoPlayer == null) return;
        long duration = exoPlayer.getDuration();
        ms = Math.max(0, duration > 0 ? Math.min(ms, (int) duration) : ms);
        resumeAt = ms;
        exoPlayer.seekTo(ms);
        seekBar.setProgress(ms);
        timeNow.setText(time(ms));
        store.savePosition(currentId, ms, (int) Math.max(0, duration));
    }

    private void savePosition() {
        if (currentId == null || !ready) return;
        if (usingYtWeb) {
            resumeAt = Math.max(0, ytWebPosMs);
            store.savePosition(currentId, resumeAt, Math.max(0, ytWebDurMs));
            lastSave = System.currentTimeMillis();
            return;
        }
        if (exoPlayer == null) return;
        resumeAt = position();
        store.savePosition(currentId, resumeAt, (int) Math.max(0, exoPlayer.getDuration()));
        lastSave = System.currentTimeMillis();
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            boolean playing = false;
            if (miniMode) updateHomeJobs(); // khung nhỏ: phía sau là danh sách, tiến độ tải vẫn cần cập nhật
            if (currentId == null) {
                updateHomeJobs();
                boolean busy = Downloader.anyRunning();
                if (homeWasBusy && !busy) refreshLibrary();
                homeWasBusy = busy;
            } else if (usingYtWeb) {
                pollYtWebState();
                playing = ready && ytWebPlaying;
                showJob();
            } else {
                playing = ready && isPlayingNow();
                if (ready && !dragging) {
                    int at = position();
                    seekBar.setProgress(at);
                    timeNow.setText(time(at));
                    if (playing && System.currentTimeMillis() - lastSave > 3000) savePosition();
                }
                if (ready && exoPlayer != null) {
                    // file đã tải về nằm sẵn trong máy nên không vẽ phần đệm (chỉ là vài phút phía trước)
                    showBuffered(playingLocal ? -1 : exoPlayer.getBufferedPosition(), position(), exoPlayer.getDuration() > 0);
                }
                if (playing != showingPause) {
                    syncPlayState(playing, false);
                }
                showJob();
            }
            if (currentId != null && ready
                    && MediaCardInfo.refreshDue(SystemClock.elapsedRealtime(), lastCardAt, MediaCardInfo.REFRESH_MS)) {
                refreshMediaSession(playing);
            }
            if (playing || Downloader.anyRunning()) {
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            } else {
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            }
            handler.postDelayed(this, 500);
        }
    };

    // ---------------------------------------------------------------- mốc thời gian (chỉ xem và nhảy tới các mốc đã lưu)

    private void refreshMarks() {
        marksBox.removeAllViews();
        if (currentId == null) return;
        List<Store.Mark> marks = store.marks(currentId);
        // Không còn nút thêm mốc mới: video chưa có mốc cũ thì ẩn cả mục này
        marksHeader.setText(marks.isEmpty() ? "" : "Mốc đã lưu (" + marks.size() + ")");
        marksHeader.setVisibility(marks.isEmpty() ? View.GONE : View.VISIBLE);
        for (final Store.Mark mark : marks) {
            LinearLayout line = row(this);
            line.setBackground(pressable(this, PANEL, 10));
            line.setPadding(dp(12), dp(2), dp(4), dp(2));
            line.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!ready) return;
                    seek(mark.at);
                    if (usingYtWeb) {
                        ytWebUserPaused = false;
                        evalYtJs("var v=document.querySelector('video');if(v){v.muted=false;v.play();}");
                        ytWebPlaying = true;
                        applyPlaybackSpeed();
                        syncPlayState(true, true);
                    } else if (exoPlayer != null) {
                        exoPlayer.play();
                        applyPlaybackSpeed();
                        syncPlayState(true, true);
                    }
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

    // ---------------------------------------------------------------- danh sách lọc theo từng Tab

    private void refreshLibrary() {
        if (!"yt".equals(activeTab) && searchQuery != null) {
            searchSeq++; // rời tab YouTube thì bỏ kết quả tìm kiếm
            searchQuery = null;
            searchToken = null;
            searchError = null;
            searchLoading = false;
            searchItems = new ArrayList<YtExtractor.SearchItem>();
        }
        if ("yt".equals(activeTab) && searchQuery != null) {
            renderSearch();
            return;
        }
        libraryBox.removeAllViews();
        jobLabels.clear();
        boolean isYtTab = "yt".equals(activeTab);
        List<Store.Item> filtered = new ArrayList<Store.Item>();
        for (Store.Item item : store.list()) {
            boolean itemIsYt = YtExtractor.isYouTubeUrl(item.url);
            if (isYtTab == itemIsYt) {
                filtered.add(item);
            }
        }
        String platformName = isYtTab ? "YouTube" : "Facebook";
        // Bản thử: đã đăng nhập thì có thêm mục Lịch sử YouTube (bản chính thức chưa có)
        final boolean historyAvail = isYtTab && Updater.isDemoBuild(this) && YtExtractor.isLoggedIn();
        final boolean historyOn = historyAvail && ytHistoryMode;
        historyShown = historyOn;
        String viewedTitle = filtered.isEmpty()
                ? "Video " + platformName + " đã xem"
                : "Video " + platformName + " đã xem (" + filtered.size() + ")";
        final List<WatchQueue.Entry> queued = queue.list();
        if (queued.isEmpty()) {
            setViewedHeader(libraryHeader, viewedTitle, !filtered.isEmpty() || historyAvail);
        } else {
            // Hàng đợi nằm trên cùng, bên dưới là danh sách đã xem với tiêu đề riêng
            setViewedHeader(libraryHeader, "Hàng đợi xem sau (" + queued.size() + ")", false);
            LinearLayout top = row(this);
            top.addView(pill(this, "Xóa hết hàng đợi", PANEL, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    confirm("Xóa hết " + queued.size() + " video khỏi hàng đợi?", new Runnable() {
                        @Override
                        public void run() {
                            queue.clear();
                            refreshLibrary();
                        }
                    });
                }
            }), size(this, -2, 34, 0));
            libraryBox.addView(top, spaced(4));
            for (WatchQueue.Entry entry : queued) libraryBox.addView(queueCard(entry), spaced(8));
            TextView viewedHeader = label(this, viewedTitle, 13, DIM);
            viewedHeader.setPadding(dp(2), dp(20), 0, 0);
            setViewedHeader(viewedHeader, viewedTitle, !filtered.isEmpty() || historyAvail);
            libraryBox.addView(viewedHeader);
        }
        if (!filtered.isEmpty() || historyAvail) addLibraryFilterBar(filtered, platformName, historyAvail);
        if (historyOn) {
            renderHistory();
            updateHomeJobs();
            return;
        }
        if (filtered.isEmpty()) {
            TextView hint = label(this, "Chưa có video " + platformName + ". Dán link ở trên, hoặc trong app "
                    + platformName + " bấm Chia sẻ rồi chọn Mốc Video.", 14, DIM);
            hint.setPadding(dp(2), dp(10), 0, 0);
            libraryBox.addView(hint);
        }
        List<Store.Item> shownItems = new ArrayList<Store.Item>();
        for (Store.Item item : filtered) {
            if (LibraryFilter.matches(libraryFilter, item.position, item.duration)) shownItems.add(item);
        }
        if (libraryGroupEnabled && shownItems.size() > 1) {
            Map<String, Store.Item> byId = new HashMap<String, Store.Item>();
            List<LibraryGroups.Video> videos = new ArrayList<LibraryGroups.Video>();
            for (Store.Item item : shownItems) {
                byId.put(item.id, item);
                videos.add(new LibraryGroups.Video(item.id, item.title, item.position, item.duration, item.updated));
            }
            for (LibraryGroups.Group group : LibraryGroups.build(videos)) {
                if (group.isSeries()) libraryBox.addView(groupView(group, byId), spaced(8));
                else libraryBox.addView(libraryCard(byId.get(group.latest.id)), spaced(8));
            }
        } else {
            for (Store.Item item : shownItems) libraryBox.addView(libraryCard(item), spaced(8));
        }
        int shown = shownItems.size();
        if (!filtered.isEmpty() && shown == 0) {
            TextView none = label(this, "Không có video nào trong mục này", 14, DIM);
            none.setPadding(dp(2), dp(10), 0, 0);
            libraryBox.addView(none);
        }
        updateHomeJobs();
    }

    /**
     * Tiêu đề "Video … đã xem (N)". Có video thì kèm mũi tên: ▼ khi đóng (kèm tên bộ lọc đang chọn), ▲ khi mở;
     * chạm chữ hoặc mũi tên để mở/đóng hàng bộ lọc và nút dọn bên dưới.
     */
    private void setViewedHeader(TextView header, String title, boolean toggle) {
        int top = header.getPaddingTop();
        if (!toggle) {
            header.setText(title);
            header.setOnClickListener(null);
            header.setClickable(false);
            header.setContentDescription(null);
            header.setPadding(dp(2), top, 0, 0);
            return;
        }
        String filterName = historyShown ? "Lịch sử YouTube"
                : libraryFilter == LibraryFilter.FINISHED ? "Đã xong"
                : libraryFilter == LibraryFilter.UNFINISHED ? "Chưa xong" : "";
        header.setText(libraryFiltersOpen ? title + "  ▲"
                : title + (filterName.isEmpty() ? "" : " · " + filterName) + "  ▼");
        header.setContentDescription(title + (libraryFiltersOpen ? ", bộ lọc đang mở, chạm để đóng"
                : ", bộ lọc đang đóng, chạm để mở"));
        header.setPadding(dp(2), top, dp(12), dp(8));
        header.setClickable(true);
        header.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                libraryFiltersOpen = !libraryFiltersOpen;
                refreshLibrary();
            }
        });
    }

    /** Hàng chọn Chưa xong, Đã xong, và nút dọn các video đã xem xong; chỉ hiện khi mũi tên ▼ đã mở. */
    private void addLibraryFilterBar(final List<Store.Item> filtered, String platformName, boolean historyAvail) {
        if (!libraryFiltersOpen) return;
        int unfinished = 0;
        final List<Store.Item> finished = new ArrayList<Store.Item>();
        for (Store.Item item : filtered) {
            if (LibraryFilter.isFinished(item.position, item.duration)) finished.add(item);
            else unfinished++;
        }
        LinearLayout chips = row(this);
        chips.addView(filterChip("Chưa xong (" + unfinished + ")", LibraryFilter.UNFINISHED), size(this, -2, 34, 0));
        chips.addView(filterChip("Đã xong (" + finished.size() + ")", LibraryFilter.FINISHED), size(this, -2, 34, 6));
        if (historyAvail) chips.addView(historyChip(), size(this, -2, 34, 6));
        HorizontalScrollView scroller = new HorizontalScrollView(this);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.addView(chips);
        libraryBox.addView(scroller, spaced(8));

        if (historyShown || finished.isEmpty()) return;
        int markCount = 0;
        for (Store.Item item : finished) markCount += store.marks(item.id).size();
        final String question = "Xóa " + finished.size() + " video đã xem xong khỏi danh sách " + platformName
                + (markCount > 0 ? ", cùng " + markCount + " mốc đã lưu của chúng" : "")
                + "? File đã tải vẫn được giữ. Không hoàn tác được.";
        LinearLayout clean = row(this);
        clean.addView(pill(this, "Dọn " + finished.size() + " video đã xem xong", PANEL, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirm(question, new Runnable() {
                    @Override
                    public void run() {
                        for (Store.Item item : finished) {
                            store.delete(item.id);
                            resolved.remove(item.id);
                            thumbFile(item.id).delete();
                        }
                        refreshLibrary();
                    }
                });
            }
        }), size(this, -2, 34, 0));
        libraryBox.addView(clean, spaced(8));
    }

    private TextView filterChip(String text, final int mode) {
        TextView chip = pill(this, text, !historyShown && libraryFilter == mode ? ACCENT : PANEL, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ytHistoryMode = false;
                libraryFilter = mode;
                refreshLibrary();
            }
        });
        chip.setPadding(dp(12), 0, dp(12), 0);
        return chip;
    }

    /** Chip "Lịch sử YouTube" (chỉ khi đã đăng nhập): chạm để xem video đã xem trên tài khoản, lần đầu sẽ tải từ YouTube. */
    private TextView historyChip() {
        TextView chip = pill(this, "Lịch sử YouTube", historyShown ? ACCENT : PANEL, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ytHistoryMode = true;
                if (!historyLoaded && !historyLoading) loadHistory(null);
                else refreshLibrary();
            }
        });
        chip.setPadding(dp(12), 0, dp(12), 0);
        return chip;
    }

    private ImageView libraryPicture(String id) {
        ImageView picture = new ImageView(this);
        picture.setBackground(round(this, PANEL_HI, 8));
        picture.setClipToOutline(true);
        Bitmap bitmap = thumbnail(id);
        if (bitmap != null) {
            picture.setScaleType(ImageView.ScaleType.CENTER_CROP);
            picture.setImageBitmap(bitmap);
        } else {
            picture.setScaleType(ImageView.ScaleType.CENTER);
            picture.setImageResource(R.drawable.ic_play);
        }
        return picture;
    }

    /** Thanh tiến độ mỏng dưới tên video trong thư viện. */
    private void addLibraryProgress(LinearLayout info, Store.Item item) {
        float watched = item.duration > 0 ? Math.min(1f, (float) item.position / item.duration) : 0f;
        LinearLayout bar = row(this);
        bar.setBackground(round(this, PANEL_HI, 2));
        View done = new View(this);
        done.setBackground(round(this, "yt".equals(activeTab) ? 0xFFEA4335 : ACCENT, 2));
        bar.addView(done, new LinearLayout.LayoutParams(0, -1, watched));
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, -1, 1f - watched));
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(-1, dp(3));
        barParams.topMargin = dp(5);
        info.addView(bar, barParams);
    }

    private String groupSubtitle(LibraryGroups.Group group, boolean open) {
        StringBuilder sb = new StringBuilder(open ? "▼ " : "▶ ");
        sb.append(group.episodes.size()).append(" tập");
        int done = group.finishedCount();
        if (done > 0 && done < group.episodes.size()) sb.append(" · đã xong ").append(done);
        if (group.latest.part > 0) sb.append(" · gần nhất: Tập ").append(group.latest.part);
        return sb.toString();
    }

    /**
     * Thẻ của một nhóm tập cùng bộ phim: ảnh và tên của tập xem gần nhất, số tập, nút Tiếp tục và ✕ xóa cả nhóm.
     * Chạm thẻ để mở hoặc đóng danh sách tập bên dưới (các thẻ tập chỉ được dựng khi mở lần đầu).
     */
    private View groupView(final LibraryGroups.Group group, final Map<String, Store.Item> byId) {
        final Store.Item latest = byId.get(group.latest.id);
        final LinearLayout box = column(this);
        final LinearLayout body = column(this);
        body.setPadding(dp(14), 0, 0, 0);

        LinearLayout card = row(this);
        card.setBackground(pressable(this, PANEL, 12));
        card.setPadding(dp(8), dp(8), dp(2), dp(8));
        card.addView(libraryPicture(latest.id), size(this, 104, 64, 0));

        LinearLayout info = column(this);
        TextView title = label(this, FbExtractor.cleanTitle(latest.title), 14, TEXT);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(title);
        final TextView subtitle = label(this, groupSubtitle(group, expandedGroups.contains(group.key)), 12, DIM);
        info.addView(subtitle);
        addLibraryProgress(info, latest);
        if (libraryFilter != LibraryFilter.FINISHED) { // trong mục Đã xong không còn gì để xem tiếp
            TextView resume = pill(this, "Tiếp tục", PANEL_HI, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openVideo(latest.id);
                }
            });
            resume.setTextSize(13);
            LinearLayout.LayoutParams resumeParams = size(this, -2, 30, 0);
            resumeParams.topMargin = dp(8);
            info.addView(resume, resumeParams);
        }
        LinearLayout.LayoutParams infoParams = new LinearLayout.LayoutParams(0, -2, 1);
        infoParams.leftMargin = dp(10);
        card.addView(info, infoParams);

        card.addView(icon(this, R.drawable.ic_close, 0, "Xóa cả nhóm", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmDeleteGroup(group, byId);
            }
        }), size(this, 36, 36, 0));

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean open = !expandedGroups.contains(group.key);
                if (open) expandedGroups.add(group.key);
                else expandedGroups.remove(group.key);
                subtitle.setText(groupSubtitle(group, open));
                if (open && body.getChildCount() == 0) {
                    fillGroupBody(body, group, byId);
                    updateHomeJobs();
                }
                body.setVisibility(open ? View.VISIBLE : View.GONE);
            }
        });

        box.addView(card);
        boolean open = expandedGroups.contains(group.key);
        if (open) fillGroupBody(body, group, byId);
        body.setVisibility(open ? View.VISIBLE : View.GONE);
        box.addView(body);
        return box;
    }

    private void fillGroupBody(LinearLayout body, LibraryGroups.Group group, Map<String, Store.Item> byId) {
        for (LibraryGroups.Video video : group.episodes) {
            body.addView(libraryCard(byId.get(video.id)), spaced(6));
        }
    }

    private void confirmDeleteGroup(final LibraryGroups.Group group, Map<String, Store.Item> byId) {
        int marks = 0;
        for (LibraryGroups.Video video : group.episodes) marks += store.marks(video.id).size();
        String which = libraryFilter == LibraryFilter.FINISHED ? " đã xong"
                : libraryFilter == LibraryFilter.UNFINISHED ? " chưa xong" : "";
        String question = "Xóa " + group.episodes.size() + " tập" + which + " của \""
                + FbExtractor.cleanTitle(byId.get(group.latest.id).title) + "\" khỏi danh sách"
                + (marks > 0 ? ", cùng " + marks + " mốc đã lưu" : "")
                + "? File đã tải vẫn được giữ. Không hoàn tác được.";
        confirm(question, new Runnable() {
            @Override
            public void run() {
                for (LibraryGroups.Video video : group.episodes) {
                    store.delete(video.id);
                    resolved.remove(video.id);
                    thumbFile(video.id).delete();
                }
                expandedGroups.remove(group.key);
                refreshLibrary();
            }
        });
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

        card.addView(libraryPicture(item.id), size(this, 104, 64, 0));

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

        addLibraryProgress(info, item);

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

    private void fetchThumbnail(final String id, final String url) {
        final File target = thumbFile(id);
        // thumbBusy: hai nơi cùng xin ảnh một video thì chỉ một luồng tải, khỏi ghi chồng lên cùng file .part
        if (url == null || target.isFile() || !thumbBusy.add(id)) return;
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
                            if (!isFinishing()) onCardArtReady(id);
                        }
                    });
                } catch (Exception ignored) {
                    part.delete();
                } finally {
                    thumbBusy.remove(id);
                }
            }
        }.start();
    }

    // ---------------------------------------------------------------- tải về (Facebook)

    private void download() {
        if (currentId == null || usingYtWeb) return;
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
        boolean granted = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
        if (code == 1 && granted) download();
        if (code == 2 && granted && updateAvailableTag != null) maybeNotifyUpdate(updateAvailableTag);
    }

    private void showJob() {
        if (currentId == null) return;
        if (usingYtWeb) {
            downloadButton.setVisibility(View.GONE);
            progressBar.setVisibility(View.GONE);
            statusLabel.setVisibility(View.GONE);
            return;
        }
        downloadButton.setVisibility(View.VISIBLE);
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
        if (jobWasRunning && !running && job != null && !job.failed) {
            jobWasRunning = false;
            Store.Item item = store.item(currentId);
            if (item != null && fileExists(item.file)) {
                boolean wasPlaying = ready && isPlayingNow();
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