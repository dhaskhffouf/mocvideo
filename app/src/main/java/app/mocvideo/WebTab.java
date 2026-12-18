package app.mocvideo;

import static app.mocvideo.Ui.*;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.speech.RecognizerIntent;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.SafeBrowsingResponse;
import android.webkit.SslErrorHandler;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.webkit.ProxyConfig;
import androidx.webkit.ProxyController;
import androidx.webkit.ScriptHandler;
import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.security.SecureRandom;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Trình duyệt: duyệt web có chặn quảng cáo, trang chủ có lối tắt, dấu trang, nhiều tab, khóa bằng vân tay/khuôn mặt
 * hoặc mật khẩu.
 *
 * Khóa chỉ che tab này và chặn người mượn máy; nó không mã hóa dữ liệu duyệt web.
 */
final class WebTab extends LinearLayout {
    private static final String PREF_FILE = "mocvideo_web";
    private static final String K_DESKTOP = "desktop", K_ENGINE = "engine", K_ALLOW = "ad_allow", K_ASKED = "lock_asked",
            K_GUARD = "nav_guard", K_HISTORY = "history", K_HISTORY_ON = "history_on", K_PLAYER_TOUCH = "player_touch",
            HIDE_PREFIX = "hide:", K_SHORTCUTS = "shortcuts", K_BOOKMARKS = "bookmarks",
            K_DOH_ON = "doh_on", K_DOH_PROVIDER = "doh_provider", K_DOH_CUSTOM = "doh_custom",
            K_BANNER_ON = "banner_on", K_BANNER_CHECK = "banner_check", K_BANNER_CACHE = "banner_cache",
            K_ENGINE_CUSTOM = "engine_custom", K_TIP_HOME = "tip_home",
            K_ABP_ON = "abp_on", K_YT_ADS_ON = "yt_ads_on", K_CLEAN_URL = "clean_url", K_SAFE_ON = "safe_on";
    /** Danh sách thương hiệu cá độ mới nhất, nằm cùng file với bản đi kèm app. Chưa có trên main thì tải sẽ bị bỏ qua. */
    private static final String BRANDS_URL =
            "https://raw.githubusercontent.com/dhaskhffouf/mocvideo/main/app/src/main/assets/banner_brands.txt";
    private static final int GREEN = 0xff5cd68a;
    private static final int ORANGE = 0xffffa726, DANGER = 0xffe5484d;
    /** Mã yêu cầu của màn hình nhận dạng giọng nói; MainActivity chuyển kết quả về onVoiceResult. */
    static final int REQ_VOICE = 31;

    /** Việc trình duyệt nhờ MainActivity làm: thoát về trang chủ Mốc Video. */
    interface Host {
        void exitBrowser();
    }
    /** Trang trống nằm dưới trang chủ trình duyệt (trang chủ là các view riêng phủ lên, xem buildHomePage). */
    private static final String START_PAGE = "<html><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
            + "<style>html,body{background:#0d1226;margin:0;height:100%}</style></head><body></body></html>";

    private final Activity activity;
    private final Host host;
    private final SharedPreferences prefs;
    private final Bookmarks bookmarks;
    private final Shortcuts shortcuts;
    private final TabLock lock;
    private final WebHistory history;
    private final AdBlocker adBlocker = new AdBlocker();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private FrameLayout body;
    private WebView web; // tab đang hiện; các tab còn lại nằm trong views và không gắn vào màn hình
    private final TabSet tabs = new TabSet();
    private final Map<Integer, WebView> views = new HashMap<Integer, WebView>();
    private final Map<WebView, ScriptHandler> playerHandlers = new HashMap<WebView, ScriptHandler>();
    private String defaultUa;
    private EditText address;
    private TextView statusLine, homeShield, shieldCount, tabCountText, shortcutsEditToggle, shortcutsReset;
    private ImageView shieldIcon, navStar;
    private View navBack, navForward;
    private ScrollView homePage;
    private LinearLayout homeTopRow, bottomBar, shortcutsGrid, tipBox;
    private boolean shortcutsEditing;
    private final Set<Integer> homeTabs = new HashSet<Integer>(); // tab đang ở trang chủ trình duyệt
    private final AtomicInteger totalBlocked = new AtomicInteger(); // số đã chặn từ lúc mở app
    private ProgressBar progress;

    private LinearLayout lockOverlay;
    private final List<AlertDialog> dialogs = new ArrayList<AlertDialog>();
    private BiometricGate verifyGate;
    private EditText lockPassword;
    private TextView lockMessage, lockBioButton, lockOpenButton;

    private boolean locked;
    private boolean shown;
    private boolean destroyed;
    private LinearLayout settingsPage, settingsList;
    private ScrollView settingsScroll;
    private boolean settingsShown;
    private DohProxy dohProxy;
    private boolean dohApplied, dohBroken;
    private int dohPort;
    private volatile BannerBrands brands;
    private volatile String bannerJs = "";
    private volatile String ytAdsJs = "";
    // Cảnh báo an toàn: màn hình phủ (lỗi chứng chỉ, trang nguy hiểm) và dải nhắc khi nhập mật khẩu trên trang http
    private ScrollView safetyRoot;
    private LinearLayout safetyBox, httpBanner;
    private TextView safetyIcon, safetyTitle, safetyMessage, safetyBoxLabel, safetyBoxValue, safetyDetails, safetyDetailsToggle;
    private volatile String safetyHost = "";   // tên miền đang bị cảnh báo, rỗng nếu không có màn hình cảnh báo
    private volatile String lastGoodUrl = "";  // trang an toàn gần nhất, để "Quay lại an toàn" có chỗ về
    private final Set<String> httpQuiet = new HashSet<String>(); // trang http mà người dùng đã bấm Đóng dải nhắc
    private boolean cleanedNoted;
    /** Việc tải ABPVN chỉ chạy khi đã nạp xong bản cũ và trình duyệt đã mở (xem maybeUpdateAbp). */
    private final Object abpLock = new Object();
    private boolean abpLoaded, abpOpened;
    private long abpTryAt;
    private BiometricGate gate;
    private volatile String pageHost = "";
    private volatile Set<String> adAllow = new HashSet<String>();
    private final AtomicInteger blocked = new AtomicInteger();

    private View customView;
    private WebChromeClient.CustomViewCallback customCallback;
    private int savedOrientation, savedUi;

    // Chặn nhảy trang và ẩn quảng cáo nổi
    private LinearLayout notice;
    private TextView noticeText, noticeAction;
    private Runnable noticeRun;
    private final Runnable noticeHider = new Runnable() {
        @Override
        public void run() {
            hideNoticeNow();
        }
    };
    private long lastTouchAt;
    private int popupsPending;
    private volatile String overlayJs = "", pickJs = "", playerJs = "";
    // Lần gài script trình phát cho từng tab (playerHandlers); trống = chưa gài hoặc máy không hỗ trợ gài trước khi trang chạy
    private boolean playerAtStart;
    private String hideScript = "";
    private boolean picking;
    private String pickNonce = "";
    private int injectStage;

    WebTab(Activity activity, Host host) {
        super(activity);
        this.activity = activity;
        this.host = host;
        this.prefs = activity.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE);
        this.lock = new TabLock(prefs);
        this.history = new WebHistory(new WebHistory.Storage() {
            @Override
            public String load() {
                return prefs.getString(K_HISTORY, null);
            }

            @Override
            public void save(String json) {
                prefs.edit().putString(K_HISTORY, json).apply();
            }
        });
        this.bookmarks = new Bookmarks(storageFor(K_BOOKMARKS));
        this.shortcuts = new Shortcuts(storageFor(K_SHORTCUTS));
        adAllow = new HashSet<String>(prefs.getStringSet(K_ALLOW, new HashSet<String>()));
        setOrientation(VERTICAL);
        setVisibility(View.GONE);
        buildUi();
        locked = lock.isEnabled();
        if (locked) showLockOverlay();
        loadStartPage();
        new Thread() {
            @Override
            public void run() {
                adBlocker.load(WebTab.this.activity.getApplicationContext());
                adBlocker.loadAbp(WebTab.this.activity.getApplicationContext());
                synchronized (abpLock) {
                    abpLoaded = true;
                }
                maybeUpdateAbp();
                overlayJs = readAsset("moc_overlay.js");
                pickJs = readAsset("moc_pick.js");
                playerJs = readAsset("moc_player.js");
                bannerJs = readAsset("moc_banner.js");
                ytAdsJs = readAsset("moc_yt_ads.js");
                brands = new BannerBrands(readAsset("banner_brands.txt"), storageFor(K_BANNER_CACHE));
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        installPlayerScript();
                    }
                });
            }
        }.start();
    }

    // ---------------------------------------------------------------- giao diện

    // ---------------------------------------------------------------- giao diện trình duyệt

    private Drawable tinted(int resource, int color) {
        Drawable d = activity.getDrawable(resource).mutate();
        d.setTint(color);
        return d;
    }

    /** Địa chỉ chưa có trang thật: chưa tải gì, hoặc trang trống nội bộ. */
    private static boolean isBlank(String url) {
        return url == null || url.isEmpty() || url.startsWith("about:") || url.startsWith("data:");
    }

    private WebHistory.Storage storageFor(final String key) {
        return new WebHistory.Storage() {
            @Override
            public String load() {
                return prefs.getString(key, null);
            }

            @Override
            public void save(String json) {
                prefs.edit().putString(key, json).apply();
            }
        };
    }

    private void buildUi() {
        buildHomeTopRow();

        progress = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgressTintList(ColorStateList.valueOf(ACCENT));
        progress.setVisibility(View.GONE);
        addView(progress, new LinearLayout.LayoutParams(-1, dp(activity, 3)));

        body = new FrameLayout(activity);
        addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        int firstTab = tabs.add(TabSet.NO_TAB);
        web = newTabView(firstTab);
        homeTabs.add(Integer.valueOf(firstTab)); // tab đầu tiên bắt đầu ở trang chủ trình duyệt
        body.addView(web, new FrameLayout.LayoutParams(-1, -1));
        buildHomePage();
        body.addView(homePage, new FrameLayout.LayoutParams(-1, -1));
        // Màn hình cảnh báo và dải nhắc nằm dưới trang Cài đặt để vào Cài đặt vẫn thấy
        buildSafetyOverlay();
        body.addView(safetyRoot, new FrameLayout.LayoutParams(-1, -1));
        safetyRoot.setVisibility(View.GONE);
        buildHttpBanner();
        buildSettingsPage();
        body.addView(settingsPage, new FrameLayout.LayoutParams(-1, -1));
        buildNotice();
        buildLockOverlay();
        body.addView(lockOverlay, new FrameLayout.LayoutParams(-1, -1));
        lockOverlay.setVisibility(View.GONE);

        statusLine = label(activity, "", 12, 0xff5ec27a);
        statusLine.setPadding(dp(activity, 14), 0, 0, dp(activity, 2));
        statusLine.setVisibility(View.GONE);
        addView(statusLine);

        buildBottomBar();
        updateNav();
    }

    /** Hàng trên của trang chủ trình duyệt: số đã chặn và Thư viện. Chỉ hiện khi đang ở trang chủ. Về Mốc Video dùng nút ở thanh dưới. */
    private void buildHomeTopRow() {
        homeTopRow = row(activity);
        homeTopRow.setPadding(dp(activity, 12), dp(activity, 8), dp(activity, 12), dp(activity, 4));
        homeShield = pill(activity, "0 chặn", PANEL, new OnClickListener() {
            @Override
            public void onClick(View v) {
                toast("Từ lúc mở app đã chặn " + totalBlocked.get() + " yêu cầu quảng cáo/theo dõi");
            }
        });
        homeShield.setTextSize(13);
        homeShield.setTextColor(GREEN);
        homeShield.setCompoundDrawablesWithIntrinsicBounds(tinted(R.drawable.ic_shield, GREEN), null, null, null);
        homeTopRow.addView(homeShield, size(activity, -2, 36, 0));
        TextView library = pill(activity, "★ Thư viện", PANEL, new OnClickListener() {
            @Override
            public void onClick(View v) {
                showLibrary(true);
            }
        });
        library.setTextSize(13);
        homeTopRow.addView(library, size(activity, -2, 36, 8));
        addView(homeTopRow);
    }

    /** Thanh dưới: ô địa chỉ (khiên, tải lại, số tab, menu) và hàng điều hướng. */
    private void buildBottomBar() {
        bottomBar = column(activity);
        bottomBar.setPadding(0, 0, 0, dp(activity, 4));

        LinearLayout bar = row(activity);
        bar.setPadding(dp(activity, 8), dp(activity, 6), dp(activity, 8), dp(activity, 4));

        LinearLayout shield = row(activity);
        shield.setGravity(Gravity.CENTER);
        shield.setBackground(pressable(activity, PANEL, 20));
        shield.setPadding(dp(activity, 10), 0, dp(activity, 10), 0);
        shield.setContentDescription("Khiên chặn quảng cáo");
        shieldIcon = new ImageView(activity);
        shieldIcon.setImageResource(R.drawable.ic_shield);
        shieldIcon.setColorFilter(GREEN);
        shield.addView(shieldIcon, new LinearLayout.LayoutParams(dp(activity, 16), dp(activity, 16)));
        shieldCount = label(activity, "0", 12, GREEN);
        shieldCount.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams countParams = new LinearLayout.LayoutParams(-2, -2);
        countParams.leftMargin = dp(activity, 3);
        shield.addView(shieldCount, countParams);
        shield.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                showShieldPanel();
            }
        });
        bar.addView(shield, size(activity, -2, 40, 0));

        address = new EditText(activity);
        address.setHint("Địa chỉ hoặc từ khóa");
        address.setSingleLine(true);
        address.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        address.setTextSize(14);
        address.setTextColor(TEXT);
        address.setHintTextColor(DIM);
        address.setBackground(round(activity, PANEL, 20));
        address.setPadding(dp(activity, 12), 0, dp(activity, 12), 0);
        address.setCompoundDrawablePadding(dp(activity, 6));
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setSelectAllOnFocus(true);
        address.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                go(address.getText().toString());
                return true;
            }
        });
        LinearLayout.LayoutParams addressParams = new LinearLayout.LayoutParams(0, dp(activity, 40), 1);
        addressParams.leftMargin = dp(activity, 6);
        bar.addView(withClearButton(activity, address, true), addressParams);

        ImageView mic = icon(activity, R.drawable.ic_mic, 0, "Tìm bằng giọng nói", new OnClickListener() {
            @Override
            public void onClick(View v) {
                startVoice();
            }
        });
        bar.addView(mic, size(activity, 36, 40, 2));

        TextView reload = iconButton("↻", new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (progress.getVisibility() == View.VISIBLE) web.stopLoading();
                else if (!homeTabs.contains(Integer.valueOf(tabs.activeId()))) web.reload();
            }
        });
        reload.setMinWidth(dp(activity, 30));
        reload.setContentDescription("Tải lại");
        bar.addView(reload, size(activity, 30, 40, 4));

        FrameLayout tabButton = new FrameLayout(activity);
        tabButton.setContentDescription("Danh sách tab");
        tabButton.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                showTabs();
            }
        });
        tabCountText = label(activity, "1", 13, TEXT);
        tabCountText.setTypeface(Typeface.DEFAULT_BOLD);
        tabCountText.setGravity(Gravity.CENTER);
        GradientDrawable border = new GradientDrawable();
        border.setCornerRadius(dp(activity, 8));
        border.setStroke(dp(activity, 2), 0xAAFFFFFF);
        tabCountText.setBackground(border);
        tabButton.addView(tabCountText, new FrameLayout.LayoutParams(dp(activity, 28), dp(activity, 28), Gravity.CENTER));
        bar.addView(tabButton, size(activity, 38, 40, 2));

        // (đã bỏ nút ⋮: mọi mục của menu cũ nằm trong Cài đặt trình duyệt)
        bottomBar.addView(bar);

        // Hướng dẫn lần đầu: bong bóng nằm ngay trên hàng điều hướng, mũi tên chỉ xuống nút Mốc Video
        tipBox = column(activity);
        tipBox.setVisibility(View.GONE);
        LinearLayout bubble = column(activity);
        bubble.setBackground(round(activity, ACCENT, 16));
        bubble.setPadding(dp(activity, 14), dp(activity, 10), dp(activity, 10), dp(activity, 10));
        bubble.addView(label(activity, "Muốn về Facebook hoặc YouTube thì bấm vào nút Mốc Video ở dưới.", 14, TEXT),
                new LinearLayout.LayoutParams(-1, -2));
        TextView gotIt = pill(activity, "Đã hiểu", 0x33ffffff, new OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissTip();
            }
        });
        gotIt.setTextSize(13);
        LinearLayout.LayoutParams gotParams = size(activity, -2, 34, 0);
        gotParams.gravity = Gravity.END;
        gotParams.topMargin = dp(activity, 8);
        bubble.addView(gotIt, gotParams);
        tipBox.addView(bubble, new LinearLayout.LayoutParams(-1, -2));
        // nút Mốc Video là ô thứ 5 trong 6 ô bằng nhau, nên mũi tên nằm ở ô thứ 5: tỉ lệ 4 : 1 : 1
        LinearLayout arrowRow = row(activity);
        arrowRow.addView(new View(activity), new LinearLayout.LayoutParams(0, 1, 4));
        TextView arrow = label(activity, "▼", 16, ACCENT);
        arrow.setGravity(Gravity.CENTER);
        arrowRow.addView(arrow, new LinearLayout.LayoutParams(0, -2, 1));
        arrowRow.addView(new View(activity), new LinearLayout.LayoutParams(0, 1, 1));
        tipBox.addView(arrowRow, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams tipParams = new LinearLayout.LayoutParams(-1, -2);
        tipParams.setMargins(dp(activity, 8), dp(activity, 4), dp(activity, 8), 0);
        bottomBar.addView(tipBox, tipParams);

        LinearLayout nav = row(activity);
        nav.setBackground(round(activity, PANEL, 24));
        final ImageView[] starHolder = new ImageView[1];
        navBack = navItem(R.drawable.ic_back, 0, "Lùi", new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (safetyShowing()) {
                    leaveSafety();
                    return;
                }
                if (web.canGoBack()) web.goBack();
            }
        }, null);
        navForward = navItem(R.drawable.ic_back, 180, "Tới", new OnClickListener() {
            @Override
            public void onClick(View v) {
                hideSafety();
                if (web.canGoForward()) web.goForward();
            }
        }, null);
        nav.addView(navBack, new LinearLayout.LayoutParams(0, -1, 1));
        nav.addView(navForward, new LinearLayout.LayoutParams(0, -1, 1));
        nav.addView(navItem(R.drawable.ic_home, 0, "Trang chủ", new OnClickListener() {
            @Override
            public void onClick(View v) {
                goHomePage();
            }
        }, null), new LinearLayout.LayoutParams(0, -1, 1));
        nav.addView(navItem(R.drawable.ic_star, 0, "Dấu trang", new OnClickListener() {
            @Override
            public void onClick(View v) {
                showLibrary(true);
            }
        }, starHolder), new LinearLayout.LayoutParams(0, -1, 1));
        navStar = starHolder[0];
        nav.addView(navItem(R.drawable.ic_play, 0, "Mốc Video", new OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissTip();
                host.exitBrowser();
            }
        }, null), new LinearLayout.LayoutParams(0, -1, 1));
        nav.addView(navItem(R.drawable.ic_settings, 0, "Cài đặt", new OnClickListener() {
            @Override
            public void onClick(View v) {
                showSettingsPage();
            }
        }, null), new LinearLayout.LayoutParams(0, -1, 1));
        LinearLayout.LayoutParams navParams = new LinearLayout.LayoutParams(-1, dp(activity, 54));
        navParams.setMargins(dp(activity, 8), dp(activity, 2), dp(activity, 8), dp(activity, 4));
        bottomBar.addView(nav, navParams);
        addView(bottomBar);
    }

    /** Hiện hướng dẫn nếu chưa xem lần nào (và không đang khóa). */
    private void maybeShowTip() {
        if (!locked && !prefs.getBoolean(K_TIP_HOME, false)) tipBox.setVisibility(View.VISIBLE);
    }

    /** Tắt bong bóng và nhớ là đã xem. */
    private void dismissTip() {
        tipBox.setVisibility(View.GONE);
        prefs.edit().putBoolean(K_TIP_HOME, true).apply();
    }

    /** Một nút của thanh điều hướng dưới: biểu tượng và tên. iconOut (nếu có) nhận ImageView để đổi biểu tượng sau. */
    private LinearLayout navItem(int drawable, float rotation, String name, OnClickListener listener, ImageView[] iconOut) {
        LinearLayout item = column(activity);
        item.setGravity(Gravity.CENTER);
        item.setBackground(pressable(activity, Color.TRANSPARENT, 20));
        item.setContentDescription(name);
        item.setOnClickListener(listener);
        ImageView image = new ImageView(activity);
        image.setImageResource(drawable);
        image.setRotation(rotation);
        image.setScaleType(ImageView.ScaleType.CENTER);
        item.addView(image, new LinearLayout.LayoutParams(dp(activity, 28), dp(activity, 26)));
        TextView text = label(activity, name, 11, DIM);
        text.setSingleLine(true);
        text.setGravity(Gravity.CENTER);
        item.addView(text, new LinearLayout.LayoutParams(-2, -2));
        if (iconOut != null) iconOut[0] = image;
        return item;
    }

    // ---------------------------------------------------------------- trang chủ trình duyệt

    /** Trang chủ trình duyệt: ô tìm lớn (giọng nói, Dán) và lưới Lối tắt. Phủ lên WebView khi tab đang ở trang chủ. */
    private void buildHomePage() {
        homePage = new ScrollView(activity);
        homePage.setVerticalScrollBarEnabled(false);
        homePage.setFillViewport(true);
        LinearLayout col = column(activity);
        col.setPadding(dp(activity, 16), dp(activity, 32), dp(activity, 16), dp(activity, 24));
        homePage.addView(col, new FrameLayout.LayoutParams(-1, -2));

        TextView title = label(activity, "Trình duyệt", 34, TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        col.addView(title, new LinearLayout.LayoutParams(-1, -2));
        TextView sub = label(activity, "Duyệt web nhanh, có chặn quảng cáo", 14, DIM);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(activity, 6), 0, dp(activity, 26));
        col.addView(sub, new LinearLayout.LayoutParams(-1, -2));


        // Lối tắt
        LinearLayout head = row(activity);
        head.setPadding(dp(activity, 4), dp(activity, 6), dp(activity, 4), dp(activity, 10));
        TextView headTitle = label(activity, "LỐI TẮT", 12, DIM);
        headTitle.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(headTitle, new LinearLayout.LayoutParams(0, -2, 1));
        shortcutsEditToggle = label(activity, "Sửa", 13, DIM);
        shortcutsEditToggle.setPadding(dp(activity, 10), dp(activity, 6), dp(activity, 10), dp(activity, 6));
        shortcutsEditToggle.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                shortcutsEditing = !shortcutsEditing;
                renderShortcuts();
            }
        });
        head.addView(shortcutsEditToggle);
        TextView add = label(activity, "+ Thêm", 13, ACCENT);
        add.setTypeface(Typeface.DEFAULT_BOLD);
        add.setPadding(dp(activity, 10), dp(activity, 6), dp(activity, 4), dp(activity, 6));
        add.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                showShortcutDialog(-1);
            }
        });
        head.addView(add);
        col.addView(head, new LinearLayout.LayoutParams(-1, -2));

        shortcutsGrid = column(activity);
        col.addView(shortcutsGrid, new LinearLayout.LayoutParams(-1, -2));
        shortcutsReset = label(activity, "Đặt lại lối tắt mặc định", 13, ACCENT);
        shortcutsReset.setGravity(Gravity.CENTER);
        shortcutsReset.setPadding(0, dp(activity, 18), 0, dp(activity, 6));
        shortcutsReset.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                shortcuts.reset();
                renderShortcuts();
                toast("Đã đặt lại lối tắt mặc định");
            }
        });
        col.addView(shortcutsReset, new LinearLayout.LayoutParams(-1, -2));
        renderShortcuts();
    }

    private void renderShortcuts() {
        shortcutsGrid.removeAllViews();
        shortcutsEditToggle.setText(shortcutsEditing ? "Xong" : "Sửa");
        shortcutsEditToggle.setTextColor(shortcutsEditing ? ACCENT : DIM);
        shortcutsReset.setVisibility(shortcutsEditing ? View.VISIBLE : View.GONE);
        final List<Shortcuts.Item> list = shortcuts.list();
        if (list.isEmpty()) {
            TextView none = label(activity, "Chưa có lối tắt. Bấm + Thêm để thêm trang bạn hay vào.", 14, DIM);
            none.setGravity(Gravity.CENTER);
            none.setPadding(0, dp(activity, 12), 0, 0);
            shortcutsGrid.addView(none, new LinearLayout.LayoutParams(-1, -2));
            TextView restore = label(activity, "Khôi phục lối tắt mặc định", 14, ACCENT);
            restore.setGravity(Gravity.CENTER);
            restore.setTypeface(Typeface.DEFAULT_BOLD);
            restore.setPadding(0, dp(activity, 18), 0, dp(activity, 6));
            restore.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    shortcuts.reset();
                    renderShortcuts();
                }
            });
            shortcutsGrid.addView(restore, new LinearLayout.LayoutParams(-1, -2));
            return;
        }
        final int columns = 4;
        for (int start = 0; start < list.size(); start += columns) {
            LinearLayout line = row(activity);
            line.setPadding(0, 0, 0, dp(activity, 14));
            for (int c = 0; c < columns; c++) {
                final int index = start + c;
                if (index >= list.size()) {
                    line.addView(new View(activity), new LinearLayout.LayoutParams(0, 1, 1));
                    continue;
                }
                line.addView(shortcutCell(list.get(index), index), new LinearLayout.LayoutParams(0, -2, 1));
            }
            shortcutsGrid.addView(line, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    private View shortcutCell(final Shortcuts.Item item, final int index) {
        LinearLayout cell = column(activity);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setPadding(dp(activity, 2), dp(activity, 2), dp(activity, 2), dp(activity, 2));
        cell.setContentDescription(item.title);
        FrameLayout ring = new FrameLayout(activity);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(0x22ffffff);
        circle.setStroke(dp(activity, 1), 0x45ffffff);
        TextView letter = label(activity, Shortcuts.letterOf(item), 24, ACCENT);
        letter.setTypeface(Typeface.DEFAULT_BOLD);
        letter.setGravity(Gravity.CENTER);
        letter.setBackground(circle);
        ring.addView(letter, new FrameLayout.LayoutParams(dp(activity, 62), dp(activity, 62), Gravity.CENTER));
        if (shortcutsEditing) {
            TextView badge = label(activity, "✕", 11, TEXT);
            badge.setGravity(Gravity.CENTER);
            GradientDrawable red = new GradientDrawable();
            red.setShape(GradientDrawable.OVAL);
            red.setColor(0xFFE5454F);
            badge.setBackground(red);
            badge.setContentDescription("Xóa lối tắt " + item.title);
            badge.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    shortcuts.remove(index);
                    renderShortcuts();
                }
            });
            ring.addView(badge, new FrameLayout.LayoutParams(dp(activity, 22), dp(activity, 22), Gravity.TOP | Gravity.END));
        }
        cell.addView(ring, new LinearLayout.LayoutParams(dp(activity, 70), dp(activity, 66)));
        TextView name = label(activity, item.title, 12, TEXT);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(activity, 6), 0, 0);
        cell.addView(name, new LinearLayout.LayoutParams(-1, -2));
        cell.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (shortcutsEditing) showShortcutDialog(index);
                else openFromUser(item.url);
            }
        });
        cell.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                showShortcutDialog(index);
                return true;
            }
        });
        return cell;
    }

    /** Thêm (index = -1) hoặc sửa một lối tắt. Khi sửa có nút Xóa. */
    private void showShortcutDialog(final int index) {
        if (locked) return;
        final List<Shortcuts.Item> list = shortcuts.list();
        final Shortcuts.Item old = index >= 0 && index < list.size() ? list.get(index) : null;
        if (old == null && shortcuts.isFull()) {
            toast("Đã đủ " + Shortcuts.MAX + " lối tắt, hãy xóa bớt một ô");
            return;
        }
        LinearLayout box = column(activity);
        box.setPadding(dp(activity, 20), dp(activity, 8), dp(activity, 20), 0);
        final EditText nameField = new EditText(activity);
        nameField.setHint("Tên hiện dưới ô");
        nameField.setSingleLine(true);
        nameField.setText(old == null ? "" : old.title);
        final EditText urlField = new EditText(activity);
        urlField.setHint("Địa chỉ, ví dụ vnexpress.net");
        urlField.setSingleLine(true);
        urlField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        urlField.setText(old == null ? "" : old.url);
        box.addView(nameField);
        box.addView(urlField);
        AlertDialog.Builder builder = new AlertDialog.Builder(activity)
                .setTitle(old == null ? "Thêm lối tắt" : "Sửa lối tắt")
                .setView(box)
                .setNegativeButton("Hủy", null)
                .setPositiveButton(old == null ? "Thêm" : "Lưu", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String title = nameField.getText().toString();
                        String url = urlField.getText().toString();
                        boolean ok = old == null ? shortcuts.add(title, url) : shortcuts.update(index, title, url);
                        if (!ok) toast("Địa chỉ không dùng được hoặc đã có trong lối tắt");
                        renderShortcuts();
                    }
                });
        if (old != null) {
            builder.setNeutralButton("Xóa", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    shortcuts.remove(index);
                    renderShortcuts();
                }
            });
        }
        showDialog(builder.create());
    }

    private void startVoice() {
        if (locked) return;
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN");
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Nói điều bạn muốn tìm");
        try {
            activity.startActivityForResult(i, REQ_VOICE);
        } catch (Exception e) {
            toast("Máy chưa có ứng dụng nhận dạng giọng nói");
        }
    }

    /** MainActivity chuyển kết quả giọng nói sang đây: lấy câu nhận dạng đầu tiên rồi tìm luôn. */
    void onVoiceResult(Intent data) {
        if (locked || data == null) return;
        List<String> results = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (results == null || results.isEmpty() || results.get(0).trim().isEmpty()) return;
        go(results.get(0));
    }

    private void countBlocked() {
        blocked.incrementAndGet();
        totalBlocked.incrementAndGet();
    }

    /** Địa chỉ vừa gõ bị chặn nên chưa có trang thật nào: trả tab về trang chủ thay vì để màn hình trống. */
    private void restoreHomeIfBlank() {
        if (isBlank(web.getUrl())) {
            homeTabs.add(Integer.valueOf(tabs.activeId()));
            updateHome();
        }
    }

    /** Tab đang hiện có đang ở trang chủ trình duyệt không (và nên hiện trang chủ phủ lên WebView). */
    private boolean atHome() {
        return !locked && homeTabs.contains(Integer.valueOf(tabs.activeId()));
    }

    private void updateHome() {
        if (homePage == null) return;
        boolean show = atHome();
        homePage.setVisibility(show ? View.VISIBLE : View.GONE);
        homeTopRow.setVisibility(show && !settingsShown ? View.VISIBLE : View.GONE);
        if (show) homeShield.setText(totalBlocked.get() + " chặn");
    }

    /** Mở một địa chỉ do người dùng chủ động chọn (lối tắt, dấu trang, lịch sử): tab rời trang chủ ngay. */
    private void openFromUser(String url) {
        if (locked) return;
        hideSafety();
        homeTabs.remove(Integer.valueOf(tabs.activeId()));
        updateHome();
        web.loadUrl(url);
        web.requestFocus();
        hideKeyboard();
    }

    // ---------------------------------------------------------------- danh sách tab, thư viện, khiên

    /** Bảng danh sách tab: chạm để chuyển, ✕ để đóng, nút Tab mới. */
    private void showTabs() {
        if (locked) return;
        final LinearLayout box = column(activity);
        box.setPadding(dp(activity, 16), dp(activity, 8), dp(activity, 16), 0);
        final TextView count = label(activity, "", 13, DIM);
        box.addView(count);
        final LinearLayout list = column(activity);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(list);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(-1, -2);
        scrollParams.topMargin = dp(activity, 8);
        box.addView(scroll, scrollParams);

        final AlertDialog[] self = new AlertDialog[1];
        final Runnable[] render = new Runnable[1];
        render[0] = new Runnable() {
            @Override
            public void run() {
                list.removeAllViews();
                count.setText("Đang mở " + tabs.size() + "/" + TabSet.MAX_TABS + " tab");
                for (int i = 0; i < tabs.size(); i++) {
                    final int id = tabs.idAt(i);
                    boolean on = id == tabs.activeId();
                    LinearLayout line = row(activity);
                    line.setBackground(pressable(activity, on ? PANEL_HI : PANEL, 10));
                    line.setPadding(dp(activity, 12), dp(activity, 8), 0, dp(activity, 8));
                    line.setContentDescription("Tab " + tabs.label(id) + (on ? ", đang xem" : ""));
                    line.setOnClickListener(new OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            if (self[0] != null) self[0].dismiss();
                            switchTo(id);
                        }
                    });
                    LinearLayout text = column(activity);
                    boolean home = homeTabs.contains(Integer.valueOf(id));
                    TextView title = label(activity, home ? "Trang chủ" : tabs.label(id), 15, TEXT);
                    title.setSingleLine(true);
                    title.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    text.addView(title);
                    String url = tabs.url(id);
                    TextView sub = label(activity, home || isBlank(url) ? "Trang chủ trình duyệt" : Shortcuts.hostLabel(url), 11, DIM);
                    sub.setSingleLine(true);
                    sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    text.addView(sub);
                    line.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
                    if (tabs.size() > 1) { // tab cuối cùng không đóng được, nên không hiện ✕
                        line.addView(icon(activity, R.drawable.ic_close, 0, "Đóng tab " + tabs.label(id), new OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                closeTab(id);
                                render[0].run();
                            }
                        }), size(activity, 40, 40, 0));
                    } else {
                        line.setPadding(dp(activity, 12), dp(activity, 8), dp(activity, 12), dp(activity, 8));
                    }
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                    lp.topMargin = dp(activity, 4);
                    list.addView(line, lp);
                }
            }
        };
        render[0].run();

        AlertDialog.Builder builder = new AlertDialog.Builder(activity)
                .setTitle("Các tab")
                .setView(box)
                .setNegativeButton("Đóng", null);
        if (!tabs.isFull()) {
            builder.setPositiveButton("+ Tab mới", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    openTab(null);
                }
            });
        }
        AlertDialog dialog = builder.create();
        self[0] = dialog;
        // Tiêu đề các tab không được lộ ra khi chụp màn hình lúc có khóa
        if (lock.isEnabled() && dialog.getWindow() != null) {
            dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
        showDialog(dialog);
    }

    /** Bảng Khiên: số đã chặn của trang, công tắc chặn theo trang, ẩn phần tử. */
    private void showShieldPanel() {
        if (locked) return;
        final boolean hasPage = !pageHost.isEmpty();
        final LinearLayout box = column(activity);
        box.setPadding(dp(activity, 20), dp(activity, 8), dp(activity, 20), 0);
        TextView hostLine = label(activity, hasPage ? pageHost : "Trang chủ trình duyệt", 14, DIM);
        box.addView(hostLine);
        LinearLayout big = row(activity);
        big.setPadding(0, dp(activity, 6), 0, dp(activity, 12));
        TextView number = label(activity, String.valueOf(blocked.get()), 38, GREEN);
        number.setTypeface(Typeface.DEFAULT_BOLD);
        big.addView(number);
        TextView what = label(activity, hasPage ? "yêu cầu quảng cáo, theo dõi đã chặn ở trang này"
                : "chặn từ lúc mở app: " + totalBlocked.get(), 13, DIM);
        what.setPadding(dp(activity, 10), 0, 0, 0);
        big.addView(what, new LinearLayout.LayoutParams(0, -2, 1));
        box.addView(big);

        final AlertDialog[] self = new AlertDialog[1];
        if (hasPage) {
            final boolean off = adsOffHere();
            ToggleSwitch sw = new ToggleSwitch(activity);
            sw.setChecked(!off);
            box.addView(panelRow("Chặn quảng cáo trang này", sw, new Runnable() {
                @Override
                public void run() {
                    toggleAdsForPage(off);
                }
            }, self));
            box.addView(panelRow("Ẩn quảng cáo nổi (chạm vào để ẩn)", null, new Runnable() {
                @Override
                public void run() {
                    startPick();
                }
            }, self));
            final int savedCount = hideSelectors().size();
            if (savedCount > 0) {
                box.addView(panelRow("Hiện lại " + savedCount + " phần tử đã ẩn trên trang này", null, new Runnable() {
                    @Override
                    public void run() {
                        prefs.edit().remove(HIDE_PREFIX + NavGuard.siteOf(pageHost)).apply();
                        refreshHideScript();
                        web.reload();
                    }
                }, self));
            }
        } else {
            TextView note = label(activity, "Mở một trang để bật hoặc tắt chặn quảng cáo cho trang đó.", 13, DIM);
            note.setPadding(0, dp(activity, 4), 0, dp(activity, 8));
            box.addView(note);
        }
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Khiên bảo vệ")
                .setView(box)
                .setNegativeButton("Đóng", null)
                .create();
        self[0] = dialog;
        showDialog(dialog);
    }

    /** Một hàng của bảng Khiên: chữ bên trái, công tắc (nếu có) bên phải; bấm vào là làm việc rồi đóng bảng. */
    private View panelRow(String text, ToggleSwitch sw, final Runnable action, final AlertDialog[] self) {
        LinearLayout line = row(activity);
        line.setMinimumHeight(dp(activity, 52));
        line.setBackground(pressable(activity, Color.TRANSPARENT, 12));
        line.addView(label(activity, text, 16, TEXT), new LinearLayout.LayoutParams(0, -2, 1));
        if (sw != null) line.addView(sw, size(activity, 56, 32, 10));
        else line.addView(label(activity, "›", 22, DIM));
        line.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (self[0] != null) self[0].dismiss();
                action.run();
            }
        });
        return line;
    }

    /** Thư viện: Dấu trang và Lịch sử trong một hộp thoại. startWithBookmarks chọn mục mở sẵn. Tự đóng khi tab khóa lại. */
    private void showLibrary(boolean startWithBookmarks) {
        if (locked) return;
        final boolean[] marks = {startWithBookmarks};
        final LinearLayout box = column(activity);
        box.setPadding(dp(activity, 16), dp(activity, 8), dp(activity, 16), 0);

        LinearLayout seg = row(activity);
        final TextView segMarks = pill(activity, "Dấu trang", PANEL, null);
        final TextView segHistory = pill(activity, "Lịch sử", PANEL, null);
        seg.addView(segMarks, new LinearLayout.LayoutParams(0, dp(activity, 40), 1));
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(0, dp(activity, 40), 1);
        hp.leftMargin = dp(activity, 8);
        seg.addView(segHistory, hp);
        box.addView(seg);

        final EditText search = new EditText(activity);
        search.setSingleLine(true);
        search.setTextSize(14);
        search.setTextColor(TEXT);
        search.setHintTextColor(DIM);
        search.setBackground(round(activity, PANEL, 20));
        search.setPadding(dp(activity, 16), 0, dp(activity, 16), 0);
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(-1, dp(activity, 40));
        searchParams.topMargin = dp(activity, 8);
        box.addView(withClearButton(activity, search, false), searchParams);

        final LinearLayout list = column(activity);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(list);
        int height = (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.5f);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(-1, height);
        scrollParams.topMargin = dp(activity, 8);
        box.addView(scroll, scrollParams);

        final AlertDialog[] self = new AlertDialog[1];
        final Runnable[] render = new Runnable[1];
        render[0] = new Runnable() {
            @Override
            public void run() {
                segMarks.setBackground(pressable(activity, marks[0] ? ACCENT : PANEL, 20));
                segHistory.setBackground(pressable(activity, marks[0] ? PANEL : ACCENT, 20));
                search.setHint(marks[0] ? "Tìm trong dấu trang" : "Tìm trong lịch sử");
                if (self[0] != null) {
                    android.widget.Button middle = self[0].getButton(AlertDialog.BUTTON_NEUTRAL);
                    if (middle != null) middle.setText(marks[0] ? "★ Thêm trang này" : "Xóa tất cả");
                }
                list.removeAllViews();
                String filter = search.getText().toString();
                final List<String[]> rows = new ArrayList<String[]>(); // tên, địa chỉ, nhóm ngày (trống với dấu trang)
                long now = System.currentTimeMillis();
                java.util.TimeZone zone = java.util.TimeZone.getDefault();
                if (marks[0]) {
                    for (Bookmarks.Entry e : bookmarks.list(filter)) rows.add(new String[]{e.title, e.url, ""});
                } else {
                    for (WebHistory.Entry e : history.list(filter)) {
                        rows.add(new String[]{e.title, e.url, WebHistory.dayLabel(e.time, now, zone)});
                    }
                }
                if (rows.isEmpty()) {
                    TextView none = label(activity, !filter.trim().isEmpty() ? "Không tìm thấy."
                            : marks[0] ? "Chưa có dấu trang. Mở một trang rồi bấm ★ Thêm trang này." : "Chưa có lịch sử.", 14, DIM);
                    none.setPadding(dp(activity, 4), dp(activity, 16), 0, 0);
                    list.addView(none);
                    return;
                }
                String lastDay = "";
                int shownRows = 0;
                for (final String[] r : rows) {
                    if (shownRows++ >= 200) break; // danh sách dài thì tìm để thu hẹp
                    if (!r[2].isEmpty() && !r[2].equals(lastDay)) {
                        lastDay = r[2];
                        TextView head = label(activity, r[2], 12, ACCENT);
                        head.setPadding(dp(activity, 4), dp(activity, 12), 0, dp(activity, 2));
                        list.addView(head);
                    }
                    LinearLayout line = row(activity);
                    line.setBackground(pressable(activity, PANEL, 10));
                    line.setPadding(dp(activity, 10), dp(activity, 6), 0, dp(activity, 6));
                    line.setOnClickListener(new OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            if (self[0] != null) self[0].dismiss();
                            openFromUser(r[1]);
                        }
                    });
                    LinearLayout text = column(activity);
                    TextView title = label(activity, r[0], 14, TEXT);
                    title.setSingleLine(true);
                    title.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    text.addView(title);
                    TextView sub = label(activity, r[1].replaceFirst("^https?://", ""), 11, DIM);
                    sub.setSingleLine(true);
                    sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    text.addView(sub);
                    line.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
                    line.addView(icon(activity, R.drawable.ic_close, 0, "Xóa mục này", new OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            if (marks[0]) {
                                bookmarks.remove(r[1]);
                                updateNav();
                            } else {
                                history.remove(r[1]);
                            }
                            render[0].run();
                        }
                    }), size(activity, 36, 36, 0));
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                    lp.topMargin = dp(activity, 4);
                    list.addView(line, lp);
                }
            }
        };
        segMarks.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                marks[0] = true;
                render[0].run();
            }
        });
        segHistory.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                marks[0] = false;
                render[0].run();
            }
        });
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(android.text.Editable e) {
                render[0].run();
            }
        });

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Thư viện")
                .setView(box)
                .setNeutralButton(startWithBookmarks ? "★ Thêm trang này" : "Xóa tất cả", null)
                .setNegativeButton("Đóng", null)
                .create();
        self[0] = dialog;
        // Khi tab có khóa, chặn chụp màn hình cả hộp thoại này (cửa sổ riêng, không nằm trong cờ của Activity)
        if (lock.isEnabled() && dialog.getWindow() != null) {
            dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
        showDialog(dialog);
        render[0].run(); // sau show() mới có nút để đổi chữ
        // Giữ hộp thoại khi bấm nút giữa: thêm dấu trang, hoặc hỏi lại trước khi xóa lịch sử
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (marks[0]) {
                    String url = web.getUrl();
                    if (isBlank(url) || Bookmarks.canonical(url) == null) {
                        toast("Mở một trang web rồi mới thêm vào dấu trang");
                        return;
                    }
                    boolean added = bookmarks.add(url, web.getTitle(), System.currentTimeMillis());
                    toast(added ? "Đã thêm vào dấu trang" : "Trang này đã có trong dấu trang");
                    updateNav();
                    render[0].run();
                    return;
                }
                if (history.size() == 0) {
                    toast("Chưa có lịch sử để xóa");
                    return;
                }
                showDialog(new AlertDialog.Builder(activity)
                        .setMessage("Xóa toàn bộ lịch sử duyệt web đã lưu?")
                        .setNegativeButton("Hủy", null)
                        .setPositiveButton("Xóa", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                history.clear();
                                render[0].run();
                                toast("Đã xóa lịch sử");
                            }
                        })
                        .create());
            }
        });
    }

    private TextView iconButton(String text, View.OnClickListener listener) {
        TextView v = pill(activity, text, PANEL, listener);
        v.setTextSize(20);
        v.setMinWidth(dp(activity, 34));
        v.setPadding(0, 0, 0, 0);
        return v;
    }

    private void buildLockOverlay() {
        lockOverlay = column(activity);
        lockOverlay.setBackgroundColor(BG);
        lockOverlay.setGravity(Gravity.CENTER);
        lockOverlay.setPadding(dp(activity, 28), 0, dp(activity, 28), dp(activity, 60));
        lockOverlay.setClickable(true); // nuốt thao tác chạm, không để lọt xuống trang web phía dưới

        TextView icon = label(activity, "🔒", 44, TEXT);
        icon.setGravity(Gravity.CENTER);
        lockOverlay.addView(icon);
        TextView title = label(activity, "Trình duyệt đang khóa", 18, TEXT);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(activity, 8), 0, dp(activity, 4));
        lockOverlay.addView(title);

        lockMessage = label(activity, "", 13, DIM);
        lockMessage.setGravity(Gravity.CENTER);
        lockOverlay.addView(lockMessage);

        lockBioButton = pill(activity, "Dùng vân tay / khuôn mặt", ACCENT, new OnClickListener() {
            @Override
            public void onClick(View v) {
                startBiometric();
            }
        });
        LinearLayout.LayoutParams bio = new LinearLayout.LayoutParams(-1, dp(activity, 44));
        bio.topMargin = dp(activity, 18);
        lockOverlay.addView(lockBioButton, bio);

        lockPassword = passwordField("Mật khẩu");
        lockPassword.setImeOptions(EditorInfo.IME_ACTION_DONE);
        lockPassword.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                submitPassword();
                return true;
            }
        });
        LinearLayout.LayoutParams pw = new LinearLayout.LayoutParams(-1, dp(activity, 44));
        pw.topMargin = dp(activity, 12);
        lockOverlay.addView(lockPassword, pw);

        lockOpenButton = pill(activity, "Mở khóa", PANEL_HI, new OnClickListener() {
            @Override
            public void onClick(View v) {
                submitPassword();
            }
        });
        LinearLayout.LayoutParams open = new LinearLayout.LayoutParams(-1, dp(activity, 44));
        open.topMargin = dp(activity, 10);
        lockOverlay.addView(lockOpenButton, open);

        TextView leave = pill(activity, "Về Mốc Video", PANEL, new OnClickListener() {
            @Override
            public void onClick(View v) {
                host.exitBrowser();
            }
        });
        LinearLayout.LayoutParams leaveParams = new LinearLayout.LayoutParams(-1, dp(activity, 44));
        leaveParams.topMargin = dp(activity, 10);
        lockOverlay.addView(leave, leaveParams);
    }

    private EditText passwordField(String hint) {
        EditText e = new EditText(activity);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        e.setTextSize(15);
        e.setTextColor(TEXT);
        e.setHintTextColor(DIM);
        e.setBackground(round(activity, PANEL, 20));
        e.setPadding(dp(activity, 16), 0, dp(activity, 16), 0);
        return e;
    }

    // ---------------------------------------------------------------- vòng đời (gọi từ MainActivity)

    /** Trình duyệt được hiện hoặc ẩn đi. */
    void onTabVisible(boolean visible) {
        if (visible == shown) return;
        shown = visible;
        updateSecure();
        if (visible) {
            setVisibility(View.VISIBLE);
            applyDns();
            refreshBrandsIfDue();
            synchronized (abpLock) {
                abpOpened = true;
            }
            maybeUpdateAbp();
            maybeShowTip();
            if (locked) promptUnlock();
            else web.onResume();
            if (!lock.isEnabled() && !prefs.getBoolean(K_ASKED, false)) {
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (shown && !activity.isFinishing() && !lock.isEnabled()) showSetPassword(true);
                    }
                });
            }
        } else {
            setVisibility(View.GONE);
            hideSettingsPage();
            clearDns();
            cancelBiometric();
            hideKeyboard();
            hideCustomView();
            if (!locked) lockNow(); // rời trình duyệt sang tab khác là khóa luôn (nếu đã đặt mật khẩu)
            if (!locked) {
                pauseMedia();
                web.onPause();
            }
        }
    }

    /** App quay lại màn hình: nếu tab đang khóa và đang hiện thì mời mở khóa. */
    void onAppResume() {
        if (!shown) return;
        if (locked) promptUnlock();
        else web.onResume();
    }

    /** Khóa ngay (khi rời app, hoặc người dùng bấm Khóa ngay). Không làm gì nếu chưa đặt mật khẩu. */
    void lockNow() {
        if (!lock.isEnabled()) return;
        hideCustomView();
        cancelBiometric();
        if (verifyGate != null) verifyGate.cancel();
        dismissDialogs(); // đóng cả hộp thoại đổi mật khẩu/menu đang mở, nếu không quay lại vẫn dùng được mà chưa mở khóa
        pauseMedia();
        web.onPause();
        locked = true;
        showLockOverlay();
    }

    /** Nút Back: true nếu tab đã xử lý (đóng video toàn màn hình hoặc lùi một trang). */
    boolean handleBack() {
        if (customView != null) {
            hideCustomView();
            return true;
        }
        if (picking) {
            cancelPick();
            return true;
        }
        if (locked) return false;
        if (settingsShown) {
            hideSettingsPage();
            return true;
        }
        if (safetyShowing()) {
            leaveSafety();
            return true;
        }
        // Đang ở trang chủ trình duyệt thì Back không lùi về trang cũ: đóng tab thừa, hết tab thì thoát về Mốc Video
        if (!atHome() && web.canGoBack()) {
            web.goBack();
            return true;
        }
        if (tabs.size() > 1) {
            closeTab(tabs.activeId());
            return true;
        }
        return false;
    }

    void destroy() {
        destroyed = true;
        clearDns();
        handler.removeCallbacksAndMessages(null);
        cancelBiometric();
        hideCustomView();
        body.removeView(web);
        for (WebView v : new ArrayList<WebView>(views.values())) v.destroy();
        views.clear();
        playerHandlers.clear();
    }

    // ---------------------------------------------------------------- WebView

    @SuppressLint({"SetJavaScriptEnabled", "ClickableViewAccessibility"})
    private WebView createWebView() {
        WebView v = new WebView(activity);
        WebSettings s = v.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setSupportMultipleWindows(guardOn());          // bật: cửa sổ mới đi qua onCreateWindow để kiểm tra; tắt: mở ngay trong tab này
        s.setJavaScriptCanOpenWindowsAutomatically(false); // chặn cửa sổ bật lên không do người dùng bấm
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setSaveFormData(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setGeolocationEnabled(false);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        if (defaultUa == null) defaultUa = s.getUserAgentString();
        s.setUserAgentString(prefs.getBoolean(K_DESKTOP, false) ? desktopUserAgent() : defaultUa);
        CookieManager.getInstance().setAcceptThirdPartyCookies(v, false);
        applySafeBrowsing(v);
        v.setBackgroundColor(BG);
        v.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View view) {
                return onLinkLongPress((WebView) view);
            }
        });
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, MotionEvent event) {
                int a = event.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_UP) lastTouchAt = SystemClock.uptimeMillis();
                return false;
            }
        });
        v.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String userAgent, String contentDisposition, String mimeType, long length) {
                toast("Trình duyệt chưa hỗ trợ tải file");
            }
        });
        v.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (request.isForMainFrame() || adsOffHere()) return null;
                String host = request.getUrl().getHost();
                // Người dùng chủ động mở một tên miền có trong danh sách thì không chặn chính nó
                if (host != null && !host.equalsIgnoreCase(pageHost) && adBlocker.isBlockedHost(host)) {
                    countBlocked();
                    return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
                }
                if (host != null && abpBlocks(request, host)) {
                    countBlocked();
                    return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
                }
                return null;
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (view != web) return !request.isRedirect(); // tab đang ở nền không tự chuyển trang
                Uri u = request.getUrl();
                String scheme = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.ROOT);
                if (scheme.equals("http") || scheme.equals("https")) {
                    if (!request.isForMainFrame()) return false; // khung con: đã có lớp chặn theo tên miền ở shouldInterceptRequest
                    if (allowNav(u, false, request.hasGesture())) {
                        if (cleanUrlOn() && !request.isRedirect() && "GET".equalsIgnoreCase(request.getMethod())) {
                            String cleaned = UrlCleaner.clean(u.toString());
                            if (cleaned != null) {
                                noteCleaned();
                                view.loadUrl(cleaned);
                                return true;
                            }
                        }
                        return false;
                    }
                    countBlocked();
                    showBlocked(u);
                    restoreHomeIfBlank();
                    return true;
                }
                // intent://, market://, link mở app khác...: chặn hết. Chỉ cho gọi điện/gửi thư khi người dùng bấm.
                if (request.hasGesture() && (scheme.equals("tel") || scheme.equals("mailto"))) {
                    try {
                        activity.startActivity(new Intent(Intent.ACTION_VIEW, u));
                    } catch (Exception ignored) {
                    }
                }
                return true;
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                if (isLiveTabView(view)) {
                    if (isBlank(url)) homeTabs.add(Integer.valueOf(idOf(view)));
                    else homeTabs.remove(Integer.valueOf(idOf(view)));
                }
                noteTab(view, url, "");
                if (view != web) return;
                pageHost = hostOf(url);
                blocked.set(0);
                picking = false;
                injectStage = 0;
                hideNoticeNow();
                hideHttpBanner();
                refreshHideScript();
                showAddress(url);
                progress.setProgress(5);
                progress.setVisibility(locked ? View.GONE : View.VISIBLE);
                updateNav();
                updateStatus();
                injectCosmetic(view);
            }

            @Override
            public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                // Cả chuyển trang thường lẫn trang đơn (SPA) đổi địa chỉ mà không tải lại
                if (!isReload) recordVisit(url, null);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                if (isLiveTabView(view) && isBlank(url)) homeTabs.add(Integer.valueOf(idOf(view))); // lùi về trang trống = về trang chủ
                recordVisit(url, view.getTitle());
                noteTab(view, url, view.getTitle());
                if (view != web) return;
                progress.setVisibility(View.GONE);
                showAddress(url);
                updateNav();
                updateStatus();
                injectCosmetic(view);
                noteSafePage(view, url);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame() && String.valueOf(error.getDescription()).contains("CLEARTEXT")) {
                    toast("Trang này chỉ có http (không mã hóa) nên trình duyệt không mở. Thử gõ lại với https.");
                }
                if (request.isForMainFrame() && dohApplied && String.valueOf(error.getDescription()).contains("PROXY")) {
                    dnsFailedHard(view); // máy chủ trung gian trong app hỏng: bỏ DNS bảo mật để vẫn duyệt web được
                }
            }

            @Override
            public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                handler.cancel(); // luôn từ chối, không có cách cho qua
                if (view != web || locked) return;
                String host = hostOf(error.getUrl());
                if (host.isEmpty() || !host.equals(pageHost)) return; // lỗi của tài nguyên phụ: chỉ từ chối, không hiện cảnh báo
                final SafetyNotice notice = SafetyNotice.ssl(host, error.getPrimaryError());
                final String failingUrl = error.getUrl();
                WebTab.this.handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!destroyed) showSafety(notice, failingUrl);
                    }
                });
            }

            @Override
            @android.annotation.TargetApi(27)
            public void onSafeBrowsingHit(WebView view, WebResourceRequest request, int threatType, SafeBrowsingResponse callback) {
                callback.backToSafety(true); // không bao giờ cho đi tiếp
                if (view != web || locked || !request.isForMainFrame()) return;
                final String threatUrl = request.getUrl().toString();
                final SafetyNotice notice = SafetyNotice.threat(hostOf(threatUrl), threatType);
                WebTab.this.handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!destroyed) showSafety(notice, threatUrl);
                    }
                });
            }

            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                if (!isLiveTabView(view)) return true; // tab này đã đóng hoặc đã dựng lại rồi
                rebuildWebView(view);
                toast("Trang bị lỗi bộ nhớ, đã tải lại trình duyệt");
                return true;
            }
        });
        v.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onReceivedTitle(WebView view, String title) {
                if (historyOn()) history.updateTitle(view.getUrl(), title);
                noteTab(view, null, title);
            }

            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (view != web) return;
                progress.setProgress(Math.max(5, newProgress));
                // Chèn script vài lần trong lúc trang tải (trang mới có thể chưa nhận lần chèn ở onPageStarted)
                if (newProgress >= 15 && injectStage < 1) {
                    injectStage = 1;
                    injectCosmetic(view);
                } else if (newProgress >= 60 && injectStage < 2) {
                    injectStage = 2;
                    injectCosmetic(view);
                }
                updateStatus();
            }

            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, android.os.Message resultMsg) {
                // Cửa sổ mới không bao giờ thay trang đang xem. Mượn một WebView tạm chỉ để đọc địa chỉ đích, rồi quyết định.
                if (locked || view != web || popupsPending >= 3 || resultMsg == null || !(resultMsg.obj instanceof WebView.WebViewTransport)) {
                    return false;
                }
                catchPopup(isUserGesture, resultMsg);
                return true;
            }

            @Override
            public boolean onConsoleMessage(ConsoleMessage cm) {
                String m = cm.message();
                String prefix = "__moc__" + pickNonce + "|";
                if (picking && m != null && m.startsWith(prefix)) {
                    onPicked(m.substring(prefix.length()));
                    return true;
                }
                return super.onConsoleMessage(cm);
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                request.deny(); // không cho trang dùng camera, micro
            }

            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                callback.invoke(origin, false, false);
            }

            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                showCustomView(view, callback);
            }

            @Override
            public void onHideCustomView() {
                hideCustomView();
            }
        });
        return v;
    }

    /** WebView của một tab bị hệ thống thu hồi tiến trình hiển thị: dựng lại đúng tab đó để app không bị tắt theo. */
    private void rebuildWebView(WebView broken) {
        int id = idOf(broken);
        boolean wasActive = broken == web;
        int index = wasActive ? body.indexOfChild(broken) : -1;
        if (wasActive) body.removeView(broken);
        removePlayerScript(broken);
        broken.destroy();
        WebView fresh = newTabView(id);
        addPlayerScript(fresh);
        if (wasActive) {
            web = fresh;
            body.addView(web, Math.max(0, index), new FrameLayout.LayoutParams(-1, -1));
            if (locked) web.setVisibility(View.INVISIBLE);
        }
        fresh.loadDataWithBaseURL(null, START_PAGE, "text/html", "UTF-8", null);
        homeTabs.add(Integer.valueOf(id));
        tabs.setUrl(id, "");
        tabs.setTitle(id, "");
        if (wasActive) syncToActiveTab();
        else refreshTabUi();
    }

    private void loadStartPage() {
        web.loadDataWithBaseURL(null, START_PAGE, "text/html", "UTF-8", null);
    }

    // ---------------------------------------------------------------- cảnh báo an toàn

    private boolean safetyShowing() {
        return safetyRoot != null && safetyRoot.getVisibility() == View.VISIBLE;
    }

    private void buildSafetyOverlay() {
        safetyRoot = new ScrollView(activity);
        safetyRoot.setFillViewport(true);
        safetyRoot.setClickable(true); // nuốt thao tác chạm, không để lọt xuống trang phía dưới
        LinearLayout col = column(activity);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(dp(activity, 22), dp(activity, 36), dp(activity, 22), dp(activity, 24));
        safetyRoot.addView(col, new FrameLayout.LayoutParams(-1, -2));

        safetyIcon = label(activity, "\u26A0", 72, ORANGE);
        safetyIcon.setGravity(Gravity.CENTER);
        col.addView(safetyIcon);
        safetyTitle = label(activity, "", 24, TEXT);
        safetyTitle.setTypeface(Typeface.DEFAULT_BOLD);
        safetyTitle.setGravity(Gravity.CENTER);
        safetyTitle.setPadding(0, dp(activity, 6), 0, dp(activity, 14));
        col.addView(safetyTitle);
        safetyMessage = label(activity, "", 15, TEXT);
        safetyMessage.setLineSpacing(0, 1.2f);
        col.addView(safetyMessage, new LinearLayout.LayoutParams(-1, -2));

        safetyBox = column(activity);
        safetyBox.setBackground(round(activity, PANEL, 12));
        safetyBox.setPadding(dp(activity, 14), dp(activity, 10), dp(activity, 14), dp(activity, 10));
        safetyBoxLabel = label(activity, "", 12, DIM);
        safetyBox.addView(safetyBoxLabel);
        safetyBoxValue = label(activity, "", 16, ORANGE);
        safetyBoxValue.setTypeface(Typeface.DEFAULT_BOLD);
        safetyBox.addView(safetyBoxValue);
        LinearLayout.LayoutParams boxParams = new LinearLayout.LayoutParams(-1, -2);
        boxParams.topMargin = dp(activity, 16);
        col.addView(safetyBox, boxParams);

        TextView back = pill(activity, SafetyNotice.BACK_LABEL, ACCENT, new OnClickListener() {
            @Override
            public void onClick(View v) {
                leaveSafety();
            }
        });
        back.setTextSize(16);
        LinearLayout.LayoutParams backParams = new LinearLayout.LayoutParams(-1, dp(activity, 50));
        backParams.topMargin = dp(activity, 18);
        col.addView(back, backParams);

        safetyDetailsToggle = label(activity, "Chi tiết kỹ thuật \u25BE", 14, DIM);
        safetyDetailsToggle.setGravity(Gravity.CENTER);
        safetyDetailsToggle.setPadding(0, dp(activity, 16), 0, dp(activity, 8));
        safetyDetailsToggle.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean open = safetyDetails.getVisibility() != View.VISIBLE;
                safetyDetails.setVisibility(open ? View.VISIBLE : View.GONE);
                safetyDetailsToggle.setText("Chi tiết kỹ thuật " + (open ? "\u25B4" : "\u25BE"));
            }
        });
        col.addView(safetyDetailsToggle, new LinearLayout.LayoutParams(-1, -2));
        safetyDetails = label(activity, "", 13, DIM);
        safetyDetails.setGravity(Gravity.CENTER);
        safetyDetails.setPadding(dp(activity, 8), dp(activity, 8), dp(activity, 8), 0);
        col.addView(safetyDetails, new LinearLayout.LayoutParams(-1, -2));
    }

    /** Hiện màn hình cảnh báo phủ lên trang (lỗi chứng chỉ, trang nguy hiểm). Chỉ có nút quay lại. */
    private void showSafety(SafetyNotice n, String url) {
        if (locked || safetyRoot == null) return;
        safetyHost = n.host.toLowerCase(Locale.ROOT);
        int accent = n.danger ? DANGER : ORANGE;
        safetyRoot.setBackgroundColor(n.danger ? 0xff2b0f1a : BG);
        safetyIcon.setTextColor(accent);
        safetyTitle.setText(n.title);
        safetyMessage.setText(n.message);
        safetyBoxLabel.setText(n.boxLabel);
        safetyBoxValue.setText(n.boxValue);
        safetyBoxValue.setTextColor(accent);
        safetyDetails.setText(n.details);
        safetyDetails.setVisibility(n.detailsCollapsible ? View.GONE : View.VISIBLE);
        safetyDetailsToggle.setText("Chi tiết kỹ thuật \u25BE");
        safetyDetailsToggle.setVisibility(n.detailsCollapsible ? View.VISIBLE : View.GONE);
        safetyRoot.scrollTo(0, 0);
        safetyRoot.setVisibility(View.VISIBLE);
        hideHttpBanner();
        hideNoticeNow();
        hideKeyboard();
        address.clearFocus();
        progress.setVisibility(View.GONE);
        showAddress(url);
        updateStatus();
    }

    private void hideSafety() {
        if (safetyRoot == null || safetyRoot.getVisibility() != View.VISIBLE && safetyHost.isEmpty()) return;
        safetyHost = "";
        safetyRoot.setVisibility(View.GONE);
        if (web != null) {
            showAddress(web.getUrl());
            updateStatus();
        }
    }

    /** Nút "Quay lại an toàn": tắt cảnh báo, nếu trang đang hiện vẫn là trang bị cảnh báo thì về trang an toàn gần nhất hoặc trang chủ. */
    private void leaveSafety() {
        String bad = safetyHost;
        hideSafety();
        String current = web.getUrl();
        boolean onBad = !bad.isEmpty() && current != null && hostOf(current).equals(bad);
        if (!onBad && !isBlank(current)) return;
        String good = lastGoodUrl;
        if (!good.isEmpty() && !hostOf(good).equals(bad)) {
            web.loadUrl(good);
        } else if (web.canGoBack()) {
            web.goBack();
        } else {
            goHomePage();
        }
    }

    /** Dải cam ở đầu trang: trang http có ô nhập mật khẩu. */
    private void buildHttpBanner() {
        httpBanner = column(activity);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xee3a2a1c);
        bg.setStroke(dp(activity, 1), ORANGE);
        bg.setCornerRadius(dp(activity, 12));
        httpBanner.setBackground(bg);
        httpBanner.setPadding(dp(activity, 12), dp(activity, 8), dp(activity, 12), dp(activity, 8));
        TextView title = label(activity, "\u26A0  " + SafetyNotice.HTTP_TITLE, 14, TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        httpBanner.addView(title);
        TextView msg = label(activity, SafetyNotice.HTTP_MESSAGE, 12, DIM);
        msg.setPadding(0, dp(activity, 3), 0, dp(activity, 4));
        httpBanner.addView(msg);
        TextView close = pill(activity, "Đóng", PANEL, new OnClickListener() {
            @Override
            public void onClick(View v) {
                String h = hostOf(web.getUrl());
                if (!h.isEmpty()) httpQuiet.add(h);
                hideHttpBanner();
            }
        });
        close.setTextSize(12);
        LinearLayout.LayoutParams closeParams = size(activity, -2, 28, 0);
        closeParams.gravity = Gravity.END;
        httpBanner.addView(close, closeParams);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        p.setMargins(dp(activity, 10), dp(activity, 8), dp(activity, 10), 0);
        httpBanner.setVisibility(View.GONE);
        body.addView(httpBanner, p);
    }

    private void hideHttpBanner() {
        if (httpBanner != null) httpBanner.setVisibility(View.GONE);
    }

    /**
     * Trang vừa tải xong: nhớ làm trang an toàn gần nhất, và nếu là trang http có ô mật khẩu thì hiện dải nhắc.
     */
    private void noteSafePage(final WebView view, final String url) {
        if (url == null || !safetyHost.isEmpty()) return;
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://")) lastGoodUrl = url;
        if (!SafetyNotice.httpWarns(url) || httpQuiet.contains(hostOf(url))) return;
        view.evaluateJavascript(SafetyNotice.PASSWORD_FIELD_JS, new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                if (destroyed || view != web || !safetyHost.isEmpty() || !SafetyNotice.hasPasswordField(value)) return;
                if (!url.equals(web.getUrl()) || httpQuiet.contains(hostOf(url))) return; // trang đã đổi trong lúc chờ
                httpBanner.setVisibility(View.VISIBLE);
            }
        });
    }

    private boolean safeBrowsingOn() {
        return prefs.getBoolean(K_SAFE_ON, true);
    }

    private static boolean safeBrowsingSupported() {
        return WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE);
    }

    private void applySafeBrowsing(WebView v) {
        try {
            if (safeBrowsingSupported()) WebSettingsCompat.setSafeBrowsingEnabled(v.getSettings(), safeBrowsingOn());
        } catch (Exception ignored) {
        }
    }

    private boolean cleanUrlOn() {
        return prefs.getBoolean(K_CLEAN_URL, true);
    }

    /** Lần đầu bỏ mã theo dõi khỏi một link thì báo một câu cho người dùng biết (các lần sau im lặng). */
    private void noteCleaned() {
        if (cleanedNoted) return;
        cleanedNoted = true;
        toast("Đã bỏ mã theo dõi khỏi link (tắt ở Cài đặt trình duyệt)");
    }

    private void injectCosmetic(WebView view) {
        String js = hideScript; // phần tử người dùng đã chọn ẩn thì luôn áp dụng
        if (!adsOffHere()) js = AdBlocker.COSMETIC_JS + "\n" + overlayJs + "\n" + js;
        if (!adsOffHere() && abpOn()) js = adBlocker.abp().cosmeticJs(pageHost) + "\n" + js; // ẩn khung quảng cáo của web Việt theo từng trang
        if (!adsOffHere() && ytAdsOn() && YtAds.appliesTo(pageHost) && !ytAdsJs.isEmpty()) js = ytAdsJs + "\n" + js; // bỏ qua quảng cáo trong video YouTube
        BannerBrands list = brands;
        if (!adsOffHere() && bannerOn() && list != null && !bannerJs.isEmpty()) {
            js = "(" + bannerJs + "\n)(" + list.json() + ");\n" + js; // ẩn banner cá độ theo đích đến
        }
        // Máy không gài được script trước khi trang chạy thì chèn như các script khác (chỉ khung chính của trang)
        if (!playerAtStart && playerTouchOn()) js = playerJs + "\n" + js;
        if (!js.isEmpty()) view.evaluateJavascript(js, null);
    }

    private boolean playerTouchOn() {
        return prefs.getBoolean(K_PLAYER_TOUCH, true);
    }

    /**
     * Gài script trình phát video (chạm không dừng, bấm đúp tua) để chạy ở mọi khung ngay khi trang bắt đầu tải,
     * kể cả khung trình phát nhúng từ trang khác (nơi nhiều trang phim đặt trình phát). Gài lại khi bật/tắt trong menu.
     */
    private void installPlayerScript() {
        for (ScriptHandler h : new ArrayList<ScriptHandler>(playerHandlers.values())) {
            try {
                h.remove();
            } catch (Exception ignored) {
            }
        }
        playerHandlers.clear();
        playerAtStart = false;
        if (playerJs.isEmpty() || !playerTouchOn()) return;
        for (WebView v : new ArrayList<WebView>(views.values())) addPlayerScript(v);
    }

    private void addPlayerScript(WebView v) {
        if (playerJs.isEmpty() || !playerTouchOn() || playerHandlers.containsKey(v)) return;
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                playerHandlers.put(v, WebViewCompat.addDocumentStartJavaScript(v, playerJs, Collections.singleton("*")));
                playerAtStart = true;
            }
        } catch (Exception ignored) {
        }
    }

    private void removePlayerScript(WebView v) {
        ScriptHandler h = playerHandlers.remove(v);
        if (h == null) return;
        try {
            h.remove();
        } catch (Exception ignored) {
        }
    }

    private void pauseMedia() {
        web.evaluateJavascript("document.querySelectorAll('video,audio').forEach(function(m){try{m.pause()}catch(e){}})", null);
    }

    // ---------------------------------------------------------------- nhiều tab

    /** Tạo WebView cho tab id và ghi vào danh sách (chưa gắn lên màn hình). */
    private WebView newTabView(int id) {
        WebView v = createWebView();
        v.setTag(Integer.valueOf(id));
        views.put(id, v);
        return v;
    }

    private static int idOf(WebView v) {
        Object tag = v == null ? null : v.getTag();
        return tag instanceof Integer ? ((Integer) tag).intValue() : TabSet.NO_TAB;
    }

    /** WebView này còn là WebView hiện hành của một tab (chưa đóng, chưa bị dựng lại)? */
    private boolean isLiveTabView(WebView v) {
        int id = idOf(v);
        return id != TabSet.NO_TAB && views.get(id) == v;
    }

    /** Ghi địa chỉ/tiêu đề mới của một tab (để null thì giữ nguyên) và vẽ lại hàng tab. */
    private void noteTab(WebView view, String url, String title) {
        int id = idOf(view);
        if (id == TabSet.NO_TAB || !tabs.contains(id)) return;
        if (url != null) tabs.setUrl(id, url);
        if (title != null) tabs.setTitle(id, title);
        refreshTabUi();
    }

    /** Gắn WebView của tab vừa chọn lên màn hình thay cho tab cũ (tabs đã chọn tab mới trước khi gọi). */
    private void showTabView(WebView next) {
        WebView old = web;
        if (next == old) return;
        hideCustomView(); // video toàn màn hình thuộc về tab cũ
        if (picking) cancelPick();
        hideNoticeNow();
        hideHttpBanner();
        hideSafety();
        hideKeyboard();
        if (old != null) {
            if (!locked) pauseMedia(); // lúc này web vẫn là tab cũ
            body.removeView(old);
            old.onPause();
        }
        web = next;
        body.addView(web, 0, new FrameLayout.LayoutParams(-1, -1));
        if (locked) {
            web.setVisibility(View.INVISIBLE);
        } else {
            web.setVisibility(View.VISIBLE);
            if (shown) web.onResume();
        }
        syncToActiveTab();
    }

    /** Cập nhật thanh địa chỉ, nút lùi/tiến, trạng thái và hàng tab theo tab đang hiện. */
    private void syncToActiveTab() {
        String url = web.getUrl();
        pageHost = hostOf(url == null ? "" : url);
        blocked.set(0);
        refreshHideScript();
        address.clearFocus();
        showAddress(url);
        int loaded = web.getProgress();
        if (!locked && loaded < 100) {
            progress.setProgress(Math.max(5, loaded));
            progress.setVisibility(View.VISIBLE);
        } else {
            progress.setVisibility(View.GONE);
        }
        updateNav();
        updateStatus();
        refreshTabUi();
    }

    private void switchTo(int id) {
        if (id == tabs.activeId()) return;
        WebView next = views.get(id);
        if (next == null || !tabs.select(id)) return;
        showTabView(next);
    }

    /** Mở tab mới và chuyển sang đó. url = null là tab trống (gõ địa chỉ ngay). false nếu không mở được. */
    private boolean openTab(String url) {
        if (locked) return false;
        if (tabs.isFull()) {
            toast("Đã mở " + TabSet.MAX_TABS + " tab, hãy đóng bớt một tab");
            return false;
        }
        int id = tabs.add(tabs.activeId());
        WebView v = newTabView(id);
        addPlayerScript(v);
        if (url == null) homeTabs.add(Integer.valueOf(id)); // tab trống hiện trang chủ trình duyệt
        showTabView(v);
        if (url == null) {
            loadStartPage();
            address.setText("");
            updateHome();
        } else {
            web.loadUrl(url);
        }
        return true;
    }

    /** Đóng một tab. Tab duy nhất thì giữ lại. Đóng tab đang xem thì về tab đã mở ra nó, không có thì tab kế bên. */
    private void closeTab(int id) {
        WebView v = views.get(id);
        if (v == null) return;
        boolean wasActive = id == tabs.activeId();
        int now = tabs.close(id);
        if (now == TabSet.NO_TAB) return;
        views.remove(id);
        homeTabs.remove(Integer.valueOf(id));
        removePlayerScript(v);
        if (wasActive) {
            WebView next = views.get(now);
            if (next != null) showTabView(next);
        } else {
            refreshTabUi();
        }
        v.stopLoading();
        v.destroy();
    }

    /** Nút Trang chủ: về trang chủ trình duyệt (ô tìm lớn và lối tắt), tab vẫn giữ lịch sử để bấm Lùi quay lại trang cũ. */
    private void goHomePage() {
        if (locked) return;
        hideSafety();
        homeTabs.add(Integer.valueOf(tabs.activeId()));
        loadStartPage();
        address.clearFocus();
        address.setText("");
        hideKeyboard();
        updateHome();
    }

    /** Giữ chạm vào liên kết chữ: hỏi mở trong tab mới. true = đã xử lý (không hiện thao tác mặc định). */
    private boolean onLinkLongPress(WebView view) {
        if (locked || view != web) return false;
        WebView.HitTestResult r = view.getHitTestResult();
        if (r == null || r.getType() != WebView.HitTestResult.SRC_ANCHOR_TYPE) return false;
        final String link = r.getExtra();
        if (link == null) return false;
        Uri u;
        try {
            u = Uri.parse(link);
        } catch (Exception e) {
            return false;
        }
        String scheme = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.ROOT);
        if ((!scheme.equals("http") && !scheme.equals("https")) || u.getHost() == null) return false;
        showDialog(new AlertDialog.Builder(activity)
                .setTitle(u.getHost())
                .setItems(new String[]{"Mở trong tab mới"}, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        openTab(link);
                    }
                })
                .setNegativeButton("Đóng", null)
                .create());
        return true;
    }

    /** Cập nhật nút số tab và hiện/ẩn trang chủ theo tab đang xem. */
    private void refreshTabUi() {
        tabCountText.setText(String.valueOf(tabs.size()));
        updateHome();
    }

    // ---------------------------------------------------------------- lịch sử

    private boolean historyOn() {
        return !locked && prefs.getBoolean(K_HISTORY_ON, true);
    }

    private void recordVisit(String url, String title) {
        if (historyOn()) history.record(url, title, System.currentTimeMillis());
    }


    private void go(String input) {
        String t = input.trim();
        if (t.isEmpty()) return;
        String lower = t.toLowerCase(Locale.ROOT);
        String url;
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            url = t;
        } else if (t.indexOf(' ') < 0 && !t.contains("://") && t.indexOf('.') > 0 && !t.endsWith(".")
                && !lower.startsWith("javascript:")) {
            url = "https://" + t;
        } else {
            url = searchUrl(t);
        }
        if (cleanUrlOn()) {
            String cleaned = UrlCleaner.clean(url);
            if (cleaned != null) {
                noteCleaned();
                url = cleaned;
            }
        }
        openFromUser(url);
    }

    private String searchUrl(String query) {
        return SearchEngines.searchUrl(prefs.getString(K_ENGINE, SearchEngines.DEFAULT_ID),
                prefs.getString(K_ENGINE_CUSTOM, ""), query);
    }

    private void showAddress(String url) {
        if (isBlank(url)) url = "";
        if (!address.hasFocus()) address.setText(url);
        boolean https = url.toLowerCase(Locale.ROOT).startsWith("https://");
        Drawable icon = null;
        if (!safetyHost.isEmpty() && safetyHost.equals(hostOf(url))) icon = tinted(R.drawable.ic_warning, DANGER); // đang hiện cảnh báo cho trang này
        else if (https) icon = tinted(R.drawable.ic_lock, GREEN);
        else if (SafetyNotice.httpWarns(url)) icon = tinted(R.drawable.ic_warning, ORANGE);
        address.setCompoundDrawablesWithIntrinsicBounds(icon, null, null, null);
    }

    private void updateNav() {
        navBack.setAlpha(web.canGoBack() ? 1f : 0.35f);
        navForward.setAlpha(web.canGoForward() ? 1f : 0.35f);
        String url = web.getUrl();
        navStar.setImageResource(!isBlank(url) && bookmarks.contains(url) ? R.drawable.ic_star_filled : R.drawable.ic_star);
        updateHome();
    }

    private void updateStatus() {
        String text = null;
        boolean off = !locked && !pageHost.isEmpty() && adsOffHere();
        if (off) text = "Chặn quảng cáo đang TẮT cho trang này";
        boolean insecure = !locked && safetyHost.isEmpty() && SafetyNotice.httpWarns(web.getUrl());
        if (insecure) text = (text == null ? "" : text + " · ") + SafetyNotice.LABEL_HTTP + ": trang này không mã hóa (http)";
        statusLine.setVisibility(text == null || settingsShown ? View.GONE : View.VISIBLE);
        statusLine.setTextColor(insecure ? ORANGE : 0xff5ec27a);
        if (text != null) statusLine.setText(text);
        // Khiên ở thanh địa chỉ: số đã chặn ở trang này, xám khi đã tắt chặn
        shieldCount.setText(off ? "tắt" : String.valueOf(blocked.get()));
        shieldCount.setTextColor(off ? DIM : GREEN);
        shieldIcon.setColorFilter(off ? DIM : GREEN);
        if (atHome()) homeShield.setText(totalBlocked.get() + " chặn");
    }

    private static String hostOf(String url) {
        try {
            String h = Uri.parse(url).getHost();
            return h == null ? "" : h.toLowerCase(Locale.ROOT);
        } catch (Exception e) {
            return "";
        }
    }

    /** Trang hiện tại đã được tắt chặn quảng cáo chưa (so theo tên miền và tên miền mẹ). */
    private boolean adsOffHere() {
        String host = pageHost;
        Set<String> allow = adAllow;
        if (host.isEmpty() || allow.isEmpty()) return false;
        while (true) {
            if (allow.contains(host)) return true;
            int dot = host.indexOf('.');
            if (dot < 0 || host.indexOf('.', dot + 1) < 0) return false;
            host = host.substring(dot + 1);
        }
    }

    private String desktopUserAgent() {
        String ua = defaultUa == null ? "" : defaultUa;
        ua = ua.replaceAll("\\(Linux; Android [^)]*\\)", "(X11; Linux x86_64)")
                .replace(" Version/4.0", "").replace(" Mobile", "");
        return ua;
    }

    // ---------------------------------------------------------------- video toàn màn hình của trang web

    private void showCustomView(View view, WebChromeClient.CustomViewCallback callback) {
        if (customView != null) {
            callback.onCustomViewHidden();
            return;
        }
        customView = view;
        customCallback = callback;
        view.setBackgroundColor(0xff000000);
        android.widget.FrameLayout decor = (android.widget.FrameLayout) activity.getWindow().getDecorView();
        decor.addView(view, new FrameLayout.LayoutParams(-1, -1));
        savedUi = decor.getSystemUiVisibility();
        decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        savedOrientation = activity.getRequestedOrientation();
        activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
    }

    private void hideCustomView() {
        if (customView == null) return;
        android.widget.FrameLayout decor = (android.widget.FrameLayout) activity.getWindow().getDecorView();
        decor.removeView(customView);
        decor.setSystemUiVisibility(savedUi);
        activity.setRequestedOrientation(savedOrientation);
        customView = null;
        if (customCallback != null) customCallback.onCustomViewHidden();
        customCallback = null;
    }

    // ---------------------------------------------------------------- khóa tab

    private void updateSecure() {
        Window w = activity.getWindow();
        // Khi tab đang hiện và có khóa: chặn chụp màn hình và ảnh xem trước trong màn hình đa nhiệm
        if (shown && lock.isEnabled()) w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else w.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }

    private void showLockOverlay() {
        web.setVisibility(View.INVISIBLE);
        if (picking) cancelPick();
        hideNoticeNow();
        // Ẩn cả thanh địa chỉ và dòng trạng thái, nếu không URL của trang vẫn lộ ra khi đang khóa
        address.clearFocus();
        address.setText("");
        settingsShown = false;
        settingsPage.setVisibility(View.GONE);
        bottomBar.setVisibility(View.GONE); // địa chỉ, số tab, tiêu đề tab đều không được lộ ra khi khóa
        homeTopRow.setVisibility(View.GONE);
        homePage.setVisibility(View.GONE);
        statusLine.setVisibility(View.GONE);
        progress.setVisibility(View.GONE);
        lockPassword.setText("");
        lockMessage.setTextColor(DIM);
        lockMessage.setText("Mở bằng sinh trắc học hoặc nhập mật khẩu");
        lockBioButton.setVisibility(BiometricGate.isAvailable(activity) ? View.VISIBLE : View.GONE);
        lockOverlay.setVisibility(View.VISIBLE);
        hideKeyboard();
        updateLockWait();
    }

    private void unlock() {
        locked = false;
        lockOverlay.setVisibility(View.GONE);
        lockPassword.setText("");
        handler.removeCallbacks(waitTick);
        bottomBar.setVisibility(View.VISIBLE);
        refreshTabUi();
        web.setVisibility(View.VISIBLE);
        web.onResume();
        showAddress(web.getUrl());
        updateNav();
        updateStatus();
        hideKeyboard();
        if (shown) maybeShowTip();
    }

    /** Hiện hộp thoại và nhớ lại để lockNow() đóng được. */
    private void showDialog(final AlertDialog dialog) {
        dialogs.add(dialog);
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface d) {
                dialogs.remove(dialog);
            }
        });
        dialog.show();
    }

    private void dismissDialogs() {
        for (AlertDialog d : new ArrayList<AlertDialog>(dialogs)) d.dismiss();
        dialogs.clear();
    }

    /** Vừa hiện tab đang khóa: thử sinh trắc trước, không dùng được thì để người dùng nhập mật khẩu. */
    private void promptUnlock() {
        if (!locked) return;
        if (BiometricGate.isAvailable(activity)) {
            lockBioButton.setVisibility(View.VISIBLE);
            handler.removeCallbacks(startBio);
            handler.postDelayed(startBio, 250);
        } else {
            lockBioButton.setVisibility(View.GONE);
            focusPassword();
        }
    }

    private final Runnable startBio = new Runnable() {
        @Override
        public void run() {
            if (locked && shown) startBiometric();
        }
    };

    private void startBiometric() {
        if (!locked || (gate != null && gate.isShowing())) return;
        gate = new BiometricGate();
        gate.authenticate(activity, "Mở khóa trình duyệt", "Dùng vân tay hoặc khuôn mặt", new BiometricGate.Callback() {
            @Override
            public void onSuccess() {
                lock.resetFailures();
                unlock();
            }

            @Override
            public void onUsePassword() {
                focusPassword();
            }

            @Override
            public void onCancelled() {
                // Lớp khóa vẫn hiện; bấm nút "Dùng vân tay / khuôn mặt" để thử lại
            }
        });
    }

    private void cancelBiometric() {
        handler.removeCallbacks(startBio);
        if (gate != null) gate.cancel();
    }

    private void focusPassword() {
        if (!locked) return;
        lockPassword.requestFocus();
        InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(lockPassword, InputMethodManager.SHOW_IMPLICIT);
    }

    private void submitPassword() {
        if (lock.waitMs() > 0) {
            updateLockWait();
            return;
        }
        String pw = lockPassword.getText().toString();
        if (lock.verify(pw)) {
            unlock();
            return;
        }
        lockPassword.setText("");
        lockMessage.setTextColor(ERROR);
        lockMessage.setText("Sai mật khẩu");
        updateLockWait();
    }

    private final Runnable waitTick = new Runnable() {
        @Override
        public void run() {
            updateLockWait();
        }
    };

    /** Gõ sai nhiều lần thì khóa ô nhập một lúc và đếm ngược. */
    private void updateLockWait() {
        handler.removeCallbacks(waitTick);
        long wait = lock.waitMs();
        boolean blockedNow = wait > 0;
        lockPassword.setEnabled(!blockedNow);
        lockOpenButton.setEnabled(!blockedNow);
        if (blockedNow) {
            lockMessage.setTextColor(ERROR);
            lockMessage.setText("Nhập sai nhiều lần. Thử lại sau " + ((wait + 999) / 1000) + " giây");
            handler.postDelayed(waitTick, 1000);
        } else if (lockMessage.getCurrentTextColor() == ERROR && lockMessage.getText().toString().startsWith("Nhập sai nhiều lần")) {
            lockMessage.setTextColor(DIM);
            lockMessage.setText("Mở bằng sinh trắc học hoặc nhập mật khẩu");
        }
    }

    /** Xác minh chủ máy (sinh trắc trước, rồi mật khẩu) trước khi đổi hoặc tắt khóa. */
    private void verifyOwner(final Runnable onOk) {
        if (BiometricGate.isAvailable(activity)) {
            if (verifyGate != null) verifyGate.cancel();
            verifyGate = new BiometricGate();
            verifyGate.authenticate(activity, "Xác minh", "Xác nhận bạn là chủ máy", new BiometricGate.Callback() {
                @Override
                public void onSuccess() {
                    onOk.run();
                }

                @Override
                public void onUsePassword() {
                    askPassword(onOk);
                }

                @Override
                public void onCancelled() {
                }
            });
        } else {
            askPassword(onOk);
        }
    }

    private void askPassword(final Runnable onOk) {
        final EditText field = passwordField("Mật khẩu hiện tại");
        LinearLayout box = column(activity);
        box.setPadding(dp(activity, 20), dp(activity, 8), dp(activity, 20), 0);
        box.addView(field, new LinearLayout.LayoutParams(-1, dp(activity, 44)));
        showDialog(new AlertDialog.Builder(activity)
                .setTitle("Nhập mật khẩu")
                .setView(box)
                .setPositiveButton("Xác nhận", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (lock.waitMs() > 0) {
                            toast("Nhập sai nhiều lần, thử lại sau " + ((lock.waitMs() + 999) / 1000) + " giây");
                        } else if (lock.verify(field.getText().toString())) {
                            onOk.run();
                        } else {
                            toast("Sai mật khẩu");
                        }
                    }
                })
                .setNegativeButton("Hủy", null)
                .create());
    }

    /** Đặt mật khẩu mới (lần đầu bật khóa, hoặc đổi mật khẩu). */
    private void showSetPassword(final boolean firstRun) {
        final EditText p1 = passwordField("Mật khẩu mới (ít nhất " + TabLock.MIN_LENGTH + " ký tự)");
        final EditText p2 = passwordField("Nhập lại mật khẩu");
        LinearLayout box = column(activity);
        box.setPadding(dp(activity, 20), dp(activity, 8), dp(activity, 20), 0);
        box.addView(p1, new LinearLayout.LayoutParams(-1, dp(activity, 44)));
        LinearLayout.LayoutParams second = new LinearLayout.LayoutParams(-1, dp(activity, 44));
        second.topMargin = dp(activity, 10);
        box.addView(p2, second);

        AlertDialog.Builder b = new AlertDialog.Builder(activity)
                .setTitle(firstRun ? "Khóa trình duyệt" : "Đổi mật khẩu")
                .setView(box)
                .setPositiveButton("Lưu", null)
                .setNegativeButton(firstRun ? "Để sau" : "Hủy", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (firstRun) prefs.edit().putBoolean(K_ASKED, true).apply();
                    }
                });
        if (firstRun) {
            b.setMessage("Đặt mật khẩu để khóa tab này. Mỗi lần rời app tab sẽ khóa lại, "
                    + "mở bằng vân tay/khuôn mặt hoặc mật khẩu.");
            b.setOnCancelListener(new DialogInterface.OnCancelListener() {
                @Override
                public void onCancel(DialogInterface dialog) {
                    prefs.edit().putBoolean(K_ASKED, true).apply();
                }
            });
        }
        final AlertDialog dialog = b.create();
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String a = p1.getText().toString();
                        if (a.length() < TabLock.MIN_LENGTH) {
                            toast("Mật khẩu cần ít nhất " + TabLock.MIN_LENGTH + " ký tự");
                        } else if (!a.equals(p2.getText().toString())) {
                            toast("Hai lần nhập chưa giống nhau");
                        } else {
                            lock.setPassword(a);
                            prefs.edit().putBoolean(K_ASKED, true).apply();
                            updateSecure();
                            dialog.dismiss();
                            toast(firstRun ? "Đã bật khóa trình duyệt" : "Đã đổi mật khẩu");
                            settingsChanged();
                        }
                    }
                });
            }
        });
        showDialog(dialog);
    }

    // ---------------------------------------------------------------- màn hình Cài đặt trình duyệt

    private boolean settingsOpen() {
        return settingsShown;
    }

    private void showSettingsPage() {
        if (locked || settingsShown) return;
        settingsShown = true;
        hideKeyboard();
        address.clearFocus();
        renderSettings();
        settingsScroll.scrollTo(0, 0);
        settingsPage.setVisibility(View.VISIBLE);
        bottomBar.setVisibility(View.GONE);
        statusLine.setVisibility(View.GONE);
        progress.setVisibility(View.GONE);
        updateHome();
    }

    private void hideSettingsPage() {
        if (!settingsShown) return;
        settingsShown = false;
        settingsPage.setVisibility(View.GONE);
        if (!locked) bottomBar.setVisibility(View.VISIBLE);
        updateStatus();
        updateHome();
    }

    /** Vẽ lại các hàng sau khi đổi một cài đặt (hoặc sau hộp thoại khóa). Không làm gì khi trang chưa mở. */
    private void settingsChanged() {
        if (settingsShown) renderSettings();
    }

    private void buildSettingsPage() {
        settingsPage = column(activity);
        settingsPage.setBackground(new GlassBackground());
        settingsPage.setClickable(true); // nuốt chạm, không cho lọt xuống trang bên dưới
        settingsPage.setVisibility(View.GONE);

        LinearLayout top = row(activity);
        top.setPadding(dp(activity, 14), dp(activity, 14), dp(activity, 14), dp(activity, 4));
        top.addView(icon(activity, R.drawable.ic_back, PANEL, "Quay lại", new OnClickListener() {
            @Override
            public void onClick(View v) {
                hideSettingsPage();
            }
        }), size(activity, 40, 40, 0));
        TextView title = label(activity, "Cài đặt trình duyệt", 22, TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(title, size(activity, -2, -2, 12));
        settingsPage.addView(top);
        TextView note = label(activity, "Chỉ áp dụng cho trình duyệt, không đổi cài đặt của các tab khác.", 12, DIM);
        note.setPadding(dp(activity, 18), dp(activity, 4), dp(activity, 18), dp(activity, 6));
        settingsPage.addView(note);

        settingsScroll = new ScrollView(activity);
        settingsScroll.setVerticalScrollBarEnabled(false);
        settingsList = column(activity);
        settingsList.setPadding(dp(activity, 16), 0, dp(activity, 16), dp(activity, 24));
        settingsScroll.addView(settingsList, new FrameLayout.LayoutParams(-1, -2));
        settingsPage.addView(settingsScroll, new LinearLayout.LayoutParams(-1, 0, 1));
    }

    private void addSection(String text) {
        TextView t = label(activity, text, 12, ACCENT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(dp(activity, 4), dp(activity, 20), 0, dp(activity, 6));
        settingsList.addView(t, new LinearLayout.LayoutParams(-1, -2));
    }

    /** Hàng có công tắc: bấm cả hàng để đổi, rồi tự vẽ lại. */
    private void addSwitchRow(String title, String desc, boolean on, final Runnable toggle) {
        LinearLayout line = row(activity);
        line.setMinimumHeight(dp(activity, 64));
        line.setBackground(pressable(activity, Color.TRANSPARENT, 12));
        line.setPadding(dp(activity, 4), dp(activity, 8), dp(activity, 4), dp(activity, 8));
        line.setContentDescription(title + (on ? ", đang bật" : ", đang tắt"));
        LinearLayout text = column(activity);
        TextView name = label(activity, title, 16, TEXT);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        text.addView(name);
        TextView sub = label(activity, desc, 12, DIM);
        sub.setPadding(0, dp(activity, 2), 0, 0);
        text.addView(sub);
        line.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        ToggleSwitch sw = new ToggleSwitch(activity);
        sw.setChecked(on);
        line.addView(sw, size(activity, 56, 32, 10));
        line.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                toggle.run();
                settingsChanged();
            }
        });
        settingsList.addView(line, new LinearLayout.LayoutParams(-1, -2));
    }

    /** Hàng dạng thẻ: chữ bên trái, giá trị màu nhấn và "›" bên phải; bấm để làm việc. */
    private void addCardRow(String title, String desc, String value, final Runnable action) {
        LinearLayout line = row(activity);
        line.setMinimumHeight(dp(activity, 64));
        line.setBackground(pressable(activity, PANEL, 14));
        line.setPadding(dp(activity, 16), dp(activity, 10), dp(activity, 16), dp(activity, 10));
        LinearLayout text = column(activity);
        TextView name = label(activity, title, 16, TEXT);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        text.addView(name);
        TextView sub = label(activity, desc, 12, DIM);
        sub.setPadding(0, dp(activity, 2), 0, 0);
        text.addView(sub);
        line.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        TextView val = label(activity, value + " ›", 14, ACCENT);
        val.setTypeface(Typeface.DEFAULT_BOLD);
        val.setPadding(dp(activity, 10), 0, 0, 0);
        line.addView(val);
        line.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(activity, 6);
        lp.bottomMargin = dp(activity, 2);
        settingsList.addView(line, lp);
    }

    private void renderSettings() {
        settingsList.removeAllViews();

        addSection("DUYỆT WEB");
        final boolean desktop = prefs.getBoolean(K_DESKTOP, false);
        addSwitchRow("Chế độ máy tính", "Hiện bản máy tính của trang web", desktop, new Runnable() {
            @Override
            public void run() {
                prefs.edit().putBoolean(K_DESKTOP, !desktop).apply();
                for (WebView v : new ArrayList<WebView>(views.values())) {
                    v.getSettings().setUserAgentString(!desktop ? desktopUserAgent() : defaultUa);
                }
                web.reload();
            }
        });
        addCardRow("Công cụ tìm kiếm", "Dùng khi gõ từ khóa ở thanh địa chỉ",
                SearchEngines.labelFor(prefs.getString(K_ENGINE, SearchEngines.DEFAULT_ID), prefs.getString(K_ENGINE_CUSTOM, "")),
                new Runnable() {
                    @Override
                    public void run() {
                        showSearchEngines();
                    }
                });
        final boolean guard = guardOn();
        addSwitchRow("Chặn nhảy trang", "Không cho trang tự mở cửa sổ lạ", guard, new Runnable() {
            @Override
            public void run() {
                prefs.edit().putBoolean(K_GUARD, !guard).apply();
                for (WebView v : new ArrayList<WebView>(views.values())) v.getSettings().setSupportMultipleWindows(!guard);
            }
        });
        final boolean playerOn = playerTouchOn();
        addSwitchRow("Video: chạm không dừng", "Chạm chỉ hiện nút, bấm đúp trái/phải để tua 10 giây", playerOn, new Runnable() {
            @Override
            public void run() {
                prefs.edit().putBoolean(K_PLAYER_TOUCH, !playerOn).apply();
                installPlayerScript();
                web.reload();
            }
        });

        addSection("CHẶN QUẢNG CÁO VÀ AN TOÀN");
        final boolean bannerOn = bannerOn();
        addSwitchRow("Ẩn banner cá độ", "Ẩn banner, ảnh, khung nổi dẫn tới trang cá độ, cờ bạc (áp dụng từ lần tải trang sau)", bannerOn, new Runnable() {
            @Override
            public void run() {
                prefs.edit().putBoolean(K_BANNER_ON, !bannerOn).apply();
            }
        });
        final boolean abpSwitch = abpOn();
        addSwitchRow("Bộ lọc ABPVN (web Việt)", abpSummary(), abpSwitch, new Runnable() {
            @Override
            public void run() {
                prefs.edit().putBoolean(K_ABP_ON, !abpSwitch).apply();
                if (!abpSwitch) maybeUpdateAbp();
                web.reload();
            }
        });
        final boolean ytAdsSwitch = ytAdsOn();
        addSwitchRow("Chặn quảng cáo YouTube", "Khi xem YouTube trong trình duyệt: tự bỏ qua quảng cáo trong video và ẩn khung quảng cáo. YouTube hay đổi giao diện nên có lúc chưa chặn được hết", ytAdsSwitch, new Runnable() {
            @Override
            public void run() {
                prefs.edit().putBoolean(K_YT_ADS_ON, !ytAdsSwitch).apply();
                web.reload();
            }
        });
        final boolean cleanSwitch = cleanUrlOn();
        addSwitchRow("Làm sạch link", "Bỏ utm_, fbclid, gclid... khỏi địa chỉ trước khi mở. Trang vẫn mở bình thường", cleanSwitch, new Runnable() {
            @Override
            public void run() {
                prefs.edit().putBoolean(K_CLEAN_URL, !cleanSwitch).apply();
            }
        });
        final boolean safeSupported = safeBrowsingSupported();
        final boolean safeSwitch = safeBrowsingOn();
        addSwitchRow("Cảnh báo web lừa đảo",
                safeSupported ? "Dùng Google Safe Browsing để chặn trang lừa đảo, mã độc. Cần Google Play Services"
                        : "Máy chưa hỗ trợ (cần cập nhật Android System WebView)",
                safeSwitch && safeSupported, new Runnable() {
                    @Override
                    public void run() {
                        if (!safeSupported) {
                            toast("Máy chưa hỗ trợ Safe Browsing cho trình duyệt");
                            return;
                        }
                        prefs.edit().putBoolean(K_SAFE_ON, !safeSwitch).apply();
                        for (WebView v : new ArrayList<WebView>(views.values())) applySafeBrowsing(v);
                    }
                });
        addCardRow("Cập nhật danh sách chặn", "Tải lại danh sách tên miền quảng cáo và ABPVN", adBlocker.size() + " tên miền", new Runnable() {
            @Override
            public void run() {
                updateAdList();
            }
        });

        addSection("DNS BẢO MẬT");
        final boolean dohOn = dohOn();
        final boolean dohSupported = dohSupported();
        addSwitchRow("DNS bảo mật (DoH)",
                dohSupported ? "Hỏi tên miền qua kết nối mã hóa. Chỉ dùng khi trình duyệt đang mở"
                        : "Máy chưa hỗ trợ tính năng này (cần cập nhật Android System WebView)",
                dohOn && dohSupported, new Runnable() {
                    @Override
                    public void run() {
                        if (!dohSupported) {
                            toast("Máy chưa hỗ trợ DNS bảo mật cho trình duyệt");
                            return;
                        }
                        prefs.edit().putBoolean(K_DOH_ON, !dohOn).apply();
                        dohBroken = false;
                        applyDns();
                    }
                });
        addCardRow("Nhà cung cấp DNS", "Máy chủ dùng để hỏi tên miền", DohProviders.labelFor(
                prefs.getString(K_DOH_PROVIDER, DohProviders.DEFAULT_ID), prefs.getString(K_DOH_CUSTOM, "")), new Runnable() {
            @Override
            public void run() {
                showDnsProviders();
            }
        });
        addCardRow("Thử DNS", "Kiểm tra máy chủ DNS có kết nối được không", "Thử", new Runnable() {
            @Override
            public void run() {
                testDns();
            }
        });

        addSection("RIÊNG TƯ");
        final boolean histOn = prefs.getBoolean(K_HISTORY_ON, true);
        addSwitchRow("Lưu lịch sử duyệt web", "Tắt thì không ghi lại trang đã xem", histOn, new Runnable() {
            @Override
            public void run() {
                prefs.edit().putBoolean(K_HISTORY_ON, !histOn).apply();
            }
        });
        addCardRow("Lịch sử và dấu trang", "Xem, tìm, xóa từng mục", "Mở Thư viện", new Runnable() {
            @Override
            public void run() {
                showLibrary(false);
            }
        });
        addCardRow("Xóa lịch sử và bộ nhớ đệm", "Dọn dữ liệu duyệt web", "Xóa", new Runnable() {
            @Override
            public void run() {
                confirmClearBrowsingData();
            }
        });

        addSection("KHÓA TRÌNH DUYỆT");
        final boolean lockOn = lock.isEnabled();
        addSwitchRow("Khóa bằng mật khẩu / sinh trắc học", "Rời trình duyệt là khóa, mở lại phải nhập mật khẩu", lockOn, new Runnable() {
            @Override
            public void run() {
                if (!lockOn) {
                    showSetPassword(true);
                    return;
                }
                verifyOwner(new Runnable() {
                    @Override
                    public void run() {
                        lock.clear();
                        updateSecure();
                        toast("Đã tắt khóa trình duyệt");
                        settingsChanged();
                    }
                });
            }
        });
        if (lockOn) {
            addCardRow("Đổi mật khẩu", "Cần xác minh trước khi đổi", "Đổi", new Runnable() {
                @Override
                public void run() {
                    verifyOwner(new Runnable() {
                        @Override
                        public void run() {
                            showSetPassword(false);
                        }
                    });
                }
            });
            addCardRow("Khóa ngay", "Khóa trình duyệt lập tức", "Khóa", new Runnable() {
                @Override
                public void run() {
                    lockNow();
                }
            });
        }

        addSection("KHÁC");
        addCardRow("Xem lại hướng dẫn", "Cách quay về Facebook, YouTube", "Xem", new Runnable() {
            @Override
            public void run() {
                prefs.edit().putBoolean(K_TIP_HOME, false).apply();
                hideSettingsPage();
                maybeShowTip();
            }
        });

        TextView footer = label(activity, "Cài đặt chung của app (tự dừng khi ngủ quên...) nằm ở nút bánh răng trên trang chủ Mốc Video.", 12, DIM);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(dp(activity, 8), dp(activity, 24), dp(activity, 8), 0);
        settingsList.addView(footer, new LinearLayout.LayoutParams(-1, -2));
    }

    private void confirmClearBrowsingData() {
        showDialog(new AlertDialog.Builder(activity)
                .setMessage("Xóa lịch sử duyệt web và bộ nhớ đệm của trình duyệt?")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Xóa", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        history.clear();
                        web.clearCache(true);
                        for (WebView v : new ArrayList<WebView>(views.values())) v.clearHistory();
                        updateNav();
                        toast("Đã xóa lịch sử và bộ nhớ đệm của trình duyệt");
                        settingsChanged();
                    }
                })
                .create());
    }

    // ---------------------------------------------------------------- DNS bảo mật (DoH) và danh sách banner

    private boolean dohOn() {
        return prefs.getBoolean(K_DOH_ON, true);
    }

    private boolean dohSupported() {
        try {
            return WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE);
        } catch (Throwable e) {
            return false;
        }
    }

    private String dohUrl() {
        return DohProviders.urlFor(prefs.getString(K_DOH_PROVIDER, DohProviders.DEFAULT_ID), prefs.getString(K_DOH_CUSTOM, ""));
    }

    private DohProxy.Resolver newDohResolver() {
        return new DohResolver(dohUrl(), new DohResolver.HttpTransport());
    }

    /** Chạy ngay trên luồng gọi: dùng cho callback của ProxyController. */
    private static final Executor DIRECT = new Executor() {
        @Override
        public void execute(Runnable r) {
            r.run();
        }
    };

    /**
     * Bật hoặc tắt DNS bảo mật cho đúng với cài đặt: bật thì chạy máy chủ trung gian trong app và trỏ WebView vào đó
     * (ProxyController áp dụng cho mọi WebView của app, nên chỉ bật khi trình duyệt đang mở). Lỗi gì cũng không làm
     * hỏng việc duyệt web: chỉ là không có DoH.
     */
    private void applyDns() {
        if (!dohOn() || dohBroken || !dohSupported()) {
            clearDns();
            return;
        }
        try {
            if (dohProxy == null) dohProxy = new DohProxy(newDohResolver(), DohProxy.systemResolver());
            else dohProxy.setResolver(newDohResolver());
            int port = dohProxy.start();
            if (dohApplied && dohPort == port) return;
            ProxyConfig config = new ProxyConfig.Builder().addProxyRule("127.0.0.1:" + port).build();
            ProxyController.getInstance().setProxyOverride(config, DIRECT, new Runnable() {
                @Override
                public void run() {
                    // đã áp dụng
                }
            });
            dohApplied = true;
            dohPort = port;
        } catch (Throwable e) {
            dohApplied = false;
            clearDns();
        }
    }

    /** Gỡ DNS bảo mật: trả WebView về mạng thường rồi mới tắt máy chủ trung gian. */
    private void clearDns() {
        final DohProxy proxy = dohProxy;
        if (!dohApplied) {
            if (proxy != null) proxy.stop();
            return;
        }
        dohApplied = false;
        try {
            ProxyController.getInstance().clearProxyOverride(DIRECT, new Runnable() {
                @Override
                public void run() {
                    if (proxy != null) proxy.stop();
                }
            });
        } catch (Throwable e) {
            if (proxy != null) proxy.stop();
        }
    }

    /** Trang báo lỗi proxy: tạm bỏ DNS bảo mật trong lần chạy này để duyệt web không bị kẹt. */
    private void dnsFailedHard(WebView view) {
        if (dohBroken) return;
        dohBroken = true;
        clearDns();
        toast("DNS bảo mật gặp lỗi nên đã tạm tắt. Bật lại trong Cài đặt trình duyệt.");
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!destroyed) web.reload();
            }
        }, 400);
    }

    private void showSearchEngines() {
        final String custom = prefs.getString(K_ENGINE_CUSTOM, "");
        String use = SearchEngines.effectiveId(prefs.getString(K_ENGINE, SearchEngines.DEFAULT_ID), custom);
        String[] names = {
                "DuckDuckGo",
                "Google",
                SearchEngines.isValidTemplate(custom) ? "Tự nhập: " + SearchEngines.hostOf(custom) : "Tự nhập..."
        };
        int checked = SearchEngines.GOOGLE.equals(use) ? 1 : SearchEngines.CUSTOM.equals(use) ? 2 : 0;
        showDialog(new AlertDialog.Builder(activity)
                .setTitle("Công cụ tìm kiếm")
                .setSingleChoiceItems(names, checked, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        dialog.dismiss();
                        if (which == 2) {
                            showCustomEngineDialog();
                            return;
                        }
                        String id = which == 1 ? SearchEngines.GOOGLE : SearchEngines.DUCK;
                        prefs.edit().putString(K_ENGINE, id).apply();
                        toast("Đã đổi sang " + SearchEngines.labelFor(id, ""));
                        settingsChanged();
                    }
                })
                .setNegativeButton("Đóng", null)
                .create());
    }

    private void showCustomEngineDialog() {
        LinearLayout box = column(activity);
        box.setPadding(dp(activity, 20), dp(activity, 8), dp(activity, 20), 0);
        final EditText field = new EditText(activity);
        field.setHint("https://www.bing.com/search?q=%s");
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        field.setText(prefs.getString(K_ENGINE_CUSTOM, ""));
        box.addView(field);
        TextView hint = label(activity, "Dán link trang kết quả tìm kiếm của trang bạn muốn dùng, đổi từ khóa trong link thành %s. "
                + "Phải bắt đầu bằng https://. Ví dụ: https://www.bing.com/search?q=%s", 12, DIM);
        hint.setPadding(0, dp(activity, 6), 0, 0);
        box.addView(hint);
        final AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Công cụ tìm kiếm tự nhập")
                .setView(box)
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Lưu", null)
                .create();
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String template = field.getText().toString().trim();
                        if (!SearchEngines.isValidTemplate(template)) {
                            toast("Link chưa đúng: cần bắt đầu bằng https://, có tên miền và có chữ %s thay cho từ khóa (tối đa "
                                    + SearchEngines.MAX_LENGTH + " ký tự)");
                            return;
                        }
                        prefs.edit().putString(K_ENGINE, SearchEngines.CUSTOM).putString(K_ENGINE_CUSTOM, template).apply();
                        toast("Đã đổi sang " + SearchEngines.hostOf(template));
                        dialog.dismiss();
                        settingsChanged();
                    }
                });
            }
        });
        showDialog(dialog);
    }

    private void showDnsProviders() {
        final List<DohProviders.Provider> list = DohProviders.all();
        final String current = prefs.getString(K_DOH_PROVIDER, DohProviders.DEFAULT_ID);
        String[] names = new String[list.size() + 1];
        int checked = -1;
        for (int i = 0; i < list.size(); i++) {
            names[i] = list.get(i).name;
            if (list.get(i).id.equals(current)) checked = i;
        }
        names[list.size()] = "Tự nhập link DoH...";
        if (DohProviders.CUSTOM.equals(current)) checked = list.size();
        if (checked < 0) checked = 0;
        showDialog(new AlertDialog.Builder(activity)
                .setTitle("Nhà cung cấp DNS")
                .setSingleChoiceItems(names, checked, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        dialog.dismiss();
                        if (which >= list.size()) {
                            showCustomDohDialog();
                            return;
                        }
                        prefs.edit().putString(K_DOH_PROVIDER, list.get(which).id).apply();
                        dohBroken = false;
                        applyDns();
                        settingsChanged();
                    }
                })
                .setNegativeButton("Đóng", null)
                .create());
    }

    private void showCustomDohDialog() {
        LinearLayout box = column(activity);
        box.setPadding(dp(activity, 20), dp(activity, 8), dp(activity, 20), 0);
        final EditText field = new EditText(activity);
        field.setHint("https://máy-chủ/dns-query");
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        field.setText(prefs.getString(K_DOH_CUSTOM, ""));
        box.addView(field);
        TextView hint = label(activity, "Dán link DoH của nhà cung cấp, phải bắt đầu bằng https://", 12, DIM);
        hint.setPadding(0, dp(activity, 6), 0, 0);
        box.addView(hint);
        final AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Link DoH tự nhập")
                .setView(box)
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Lưu", null)
                .create();
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String url = field.getText().toString().trim();
                        if (!DohProviders.isValidUrl(url)) {
                            toast("Link không hợp lệ, cần bắt đầu bằng https://");
                            return;
                        }
                        prefs.edit().putString(K_DOH_PROVIDER, DohProviders.CUSTOM).putString(K_DOH_CUSTOM, url).apply();
                        dohBroken = false;
                        applyDns();
                        dialog.dismiss();
                        settingsChanged();
                    }
                });
            }
        });
        showDialog(dialog);
    }

    /** Thử hỏi example.com bằng máy chủ DNS đang chọn và báo kết quả. */
    private void testDns() {
        final String url = dohUrl();
        toast("Đang thử DNS...");
        new Thread() {
            @Override
            public void run() {
                long start = System.nanoTime();
                String message;
                try {
                    List<InetAddress> found = new DohResolver(url, new DohResolver.HttpTransport()).resolve("example.com");
                    long ms = (System.nanoTime() - start) / 1000000L;
                    message = "DNS bảo mật hoạt động: example.com → " + found.get(0).getHostAddress() + " (" + ms + " ms)";
                } catch (Exception e) {
                    message = "Không kết nối được máy chủ DNS (" + e.getMessage() + "). Trình duyệt sẽ dùng DNS của máy.";
                }
                DohProxy proxy = dohProxy;
                if (proxy != null && proxy.isRunning()) {
                    message += "\nĐã dùng DNS bảo mật " + proxy.okCount() + " lần, phải dùng DNS của máy " + proxy.fallbackCount() + " lần.";
                }
                final String shown = message;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (destroyed) return;
                        Toast.makeText(activity, shown, Toast.LENGTH_LONG).show();
                    }
                });
            }
        }.start();
    }

    private boolean bannerOn() {
        return prefs.getBoolean(K_BANNER_ON, true);
    }

    private boolean ytAdsOn() {
        return prefs.getBoolean(K_YT_ADS_ON, true);
    }

    private boolean abpOn() {
        return prefs.getBoolean(K_ABP_ON, true);
    }

    /** Yêu cầu tài nguyên phụ này có bị ABPVN chặn không (chạy ở luồng của WebView, không đụng giao diện). */
    private boolean abpBlocks(WebResourceRequest request, String host) {
        if (!abpOn()) return false;
        AbpFilter abp = adBlocker.abp();
        if (abp.networkRuleCount() == 0) return false;
        String url = request.getUrl().toString();
        java.util.Map<String, String> headers = request.getRequestHeaders();
        String accept = headers == null ? null : headers.get("Accept");
        return abp.blocks(url, host, pageHost, AbpFilter.guessType(url, accept, false));
    }

    /**
     * Mỗi ngày một lần (khi đã mở trình duyệt) tải lại danh sách ABPVN từ GitHub. Lỗi thì giữ bản đang dùng và thử lại sau nửa giờ.
     * Gọi được từ mọi luồng.
     */
    private void maybeUpdateAbp() {
        long now = System.currentTimeMillis();
        long mono = SystemClock.elapsedRealtime();
        synchronized (abpLock) {
            if (!abpLoaded || !abpOpened || !abpOn()) return;
            if (abpTryAt != 0 && mono - abpTryAt < 30L * 60 * 1000) return;
            if (!AdBlocker.abpRefreshDue(adBlocker.abpTime(), now)) return;
            abpTryAt = mono;
        }
        new Thread() {
            @Override
            public void run() {
                try {
                    adBlocker.updateAbp(activity.getApplicationContext());
                } catch (Exception ignored) {
                    // không có mạng hoặc GitHub lỗi: dùng bản đang có
                }
            }
        }.start();
    }

    /** Mỗi ngày một lần (khi mở trình duyệt) thử tải danh sách thương hiệu mới nhất từ GitHub. Lỗi thì bỏ qua, dùng bản đang có. */
    private void refreshBrandsIfDue() {
        long now = System.currentTimeMillis();
        if (brands == null || now - prefs.getLong(K_BANNER_CHECK, 0) < 24L * 3600 * 1000) return;
        prefs.edit().putLong(K_BANNER_CHECK, now).apply();
        final BannerBrands target = brands;
        new Thread() {
            @Override
            public void run() {
                java.net.HttpURLConnection c = null;
                try {
                    c = (java.net.HttpURLConnection) new java.net.URL(BRANDS_URL).openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(10000);
                    if (c.getResponseCode() != 200) return;
                    java.io.InputStream in = c.getInputStream();
                    java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        if (out.size() > 64 * 1024) return; // quá lớn, không phải danh sách của mình
                    }
                    target.acceptRemote(out.toString("UTF-8"));
                } catch (Exception ignored) {
                    // không có mạng hoặc chưa có file trên GitHub: dùng bản đang có
                } finally {
                    if (c != null) c.disconnect();
                }
            }
        }.start();
    }

    private void toggleAdsForPage(boolean currentlyOff) {
        String host = pageHost;
        if (host.startsWith("www.")) host = host.substring(4);
        Set<String> next = new HashSet<String>(adAllow);
        if (currentlyOff) {
            // Gỡ cả tên miền mẹ đã được cho phép, nếu không trang vẫn còn bị coi là đang tắt
            String h = pageHost;
            while (true) {
                next.remove(h);
                int dot = h.indexOf('.');
                if (dot < 0 || h.indexOf('.', dot + 1) < 0) break;
                h = h.substring(dot + 1);
            }
        } else {
            next.add(host);
        }
        adAllow = next;
        prefs.edit().putStringSet(K_ALLOW, new HashSet<String>(next)).apply();
        web.reload();
    }

    /** Dòng mô tả dưới công tắc ABPVN: số quy tắc đang dùng hoặc lý do chưa dùng được. */
    private String abpSummary() {
        AbpFilter abp = adBlocker.abp();
        String base = "Chặn quảng cáo và ẩn khung quảng cáo trên báo, web phim Việt. Danh sách tự cập nhật mỗi ngày";
        if (abp.totalRuleCount() == 0) return base + ". Chưa tải được lần nào (cần có mạng)";
        return base + ". Đang dùng " + abp.totalRuleCount() + " quy tắc";
    }

    private void updateAdList() {
        toast("Đang tải danh sách mới...");
        new Thread() {
            @Override
            public void run() {
                Context app = activity.getApplicationContext();
                String hostsError = null, abpError = null;
                int count = 0, abpCount = -1;
                try {
                    count = adBlocker.update(app);
                } catch (Exception e) {
                    hostsError = String.valueOf(e.getMessage());
                }
                if (abpOn()) {
                    try {
                        abpCount = adBlocker.updateAbp(app);
                    } catch (Exception e) {
                        abpError = String.valueOf(e.getMessage());
                    }
                }
                final String message;
                if (hostsError == null && abpError == null) {
                    message = "Đã cập nhật: " + count + " tên miền" + (abpCount >= 0 ? ", " + abpCount + " quy tắc ABPVN" : "");
                } else {
                    message = "Không cập nhật được: "
                            + (hostsError != null ? "danh sách tên miền (" + hostsError + ")" : "")
                            + (hostsError != null && abpError != null ? "; " : "")
                            + (abpError != null ? "ABPVN (" + abpError + ")" : "");
                }
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (activity.isFinishing()) return;
                        toast(message);
                    }
                });
            }
        }.start();
    }

    // ---------------------------------------------------------------- chặn nhảy trang

    private boolean guardOn() {
        return prefs.getBoolean(K_GUARD, true);
    }

    /** Thứ nằm dưới ngón tay ở lần chạm gần nhất; anchorOut[0] nhận tên miền ghi trên liên kết (nếu là liên kết chữ). */
    private NavGuard.Tap tapKind(String[] anchorOut) {
        if (SystemClock.uptimeMillis() - lastTouchAt > 2500) return NavGuard.Tap.NONE;
        WebView.HitTestResult r = web.getHitTestResult();
        int t = r == null ? WebView.HitTestResult.UNKNOWN_TYPE : r.getType();
        if (t == WebView.HitTestResult.SRC_ANCHOR_TYPE) {
            anchorOut[0] = hostOf(r.getExtra());
            return NavGuard.Tap.LINK;
        }
        if (t == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE) return NavGuard.Tap.IMAGE_LINK;
        return NavGuard.Tap.OTHER;
    }

    /** true = cho đi. */
    private boolean allowNav(Uri u, boolean popup, boolean gesture) {
        String host = u.getHost();
        if (host == null) return false;
        host = host.toLowerCase(Locale.ROOT);
        if (adsOffHere()) return true;
        boolean ad = adBlocker.isBlockedHost(host);
        if (!guardOn()) return gesture || !ad; // chế độ cũ: chỉ chặn trang tự chuyển sang tên miền quảng cáo
        String[] anchor = new String[1];
        NavGuard.Tap tap = gesture ? tapKind(anchor) : NavGuard.Tap.NONE;
        return NavGuard.allow(host, pageHost, popup, gesture, tap, anchor[0], ad);
    }

    /** Mượn một WebView tạm để đọc địa chỉ mà cửa sổ bật lên muốn mở, rồi cho đi hoặc chặn. */
    private void catchPopup(final boolean gesture, android.os.Message resultMsg) {
        final WebView popup = new WebView(activity);
        popup.getSettings().setJavaScriptEnabled(false);
        popupsPending++;
        final boolean[] done = {false};
        popup.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                decidePopup(popup, done, r.getUrl().toString(), gesture);
                return true;
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                if (r.isForMainFrame()) {
                    final String url = r.getUrl().toString();
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            decidePopup(popup, done, url, gesture);
                        }
                    });
                }
                return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
            }

            @Override
            public void onPageStarted(WebView v, String url, Bitmap favicon) {
                decidePopup(popup, done, url, gesture);
            }
        });
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!done[0]) {
                    done[0] = true;
                    disposePopup(popup);
                }
            }
        }, 6000);
        WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
        transport.setWebView(popup);
        resultMsg.sendToTarget();
    }

    private void decidePopup(WebView popup, boolean[] done, String url, boolean gesture) {
        if (done[0] || url == null || url.isEmpty() || url.startsWith("about:") || url.startsWith("data:")) return;
        done[0] = true;
        disposePopup(popup);
        Uri u = Uri.parse(url);
        String scheme = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) return; // intent://, market://... bỏ hẳn
        if (locked) return;
        if (allowNav(u, true, gesture)) {
            if (tabs.isFull()) web.loadUrl(url); // đủ tab thì như cũ: mở ngay trong tab này
            else openTab(url);
        } else {
            countBlocked();
            showBlocked(u);
        }
    }

    private void disposePopup(final WebView popup) {
        handler.post(new Runnable() {
            @Override
            public void run() {
                popup.stopLoading();
                popup.destroy();
                popupsPending = Math.max(0, popupsPending - 1);
            }
        });
    }

    private void buildNotice() {
        notice = row(activity);
        notice.setBackground(round(activity, PANEL_HI, 12));
        notice.setPadding(dp(activity, 12), dp(activity, 6), dp(activity, 6), dp(activity, 6));
        noticeText = label(activity, "", 13, TEXT);
        noticeText.setMaxLines(2);
        noticeText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        notice.addView(noticeText, new LinearLayout.LayoutParams(0, -2, 1));
        noticeAction = pill(activity, "Mở", ACCENT, new OnClickListener() {
            @Override
            public void onClick(View v) {
                Runnable r = noticeRun;
                hideNoticeNow();
                if (r != null) r.run();
            }
        });
        notice.addView(noticeAction, size(activity, -2, 32, 8));
        TextView close = pill(activity, "✕", PANEL, new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (picking) cancelPick();
                else hideNoticeNow();
            }
        });
        close.setMinWidth(dp(activity, 32));
        close.setPadding(0, 0, 0, 0);
        notice.addView(close, size(activity, 32, 32, 6));
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        p.setMargins(dp(activity, 10), 0, dp(activity, 10), dp(activity, 12));
        notice.setVisibility(View.GONE);
        body.addView(notice, p);
    }

    /** Thanh nhỏ ở dưới trang. actionLabel hoặc action để null thì ẩn nút. autoHideMs = 0 là giữ tới khi đóng. */
    private void showNotice(String text, String actionLabel, Runnable action, long autoHideMs) {
        noticeText.setText(text);
        noticeRun = action;
        noticeAction.setText(actionLabel == null ? "" : actionLabel);
        noticeAction.setVisibility(action == null ? View.GONE : View.VISIBLE);
        notice.setVisibility(View.VISIBLE);
        handler.removeCallbacks(noticeHider);
        if (autoHideMs > 0) handler.postDelayed(noticeHider, autoHideMs);
    }

    private void hideNoticeNow() {
        handler.removeCallbacks(noticeHider);
        noticeRun = null;
        notice.setVisibility(View.GONE);
    }

    private void showBlocked(Uri u) {
        final String url = u.toString();
        String host = u.getHost() == null ? url : u.getHost();
        showNotice("Đã chặn chuyển sang " + host, "Mở", new Runnable() {
            @Override
            public void run() {
                web.loadUrl(url);
            }
        }, 9000);
    }

    // ---------------------------------------------------------------- ẩn quảng cáo nổi

    private Set<String> hideSelectors() {
        return new HashSet<String>(prefs.getStringSet(HIDE_PREFIX + NavGuard.siteOf(pageHost), new HashSet<String>()));
    }

    /** Dựng đoạn script áp lại các phần tử người dùng đã chọn ẩn trên trang hiện tại. */
    private void refreshHideScript() {
        Set<String> sels = hideSelectors();
        if (sels.isEmpty() || pageHost.isEmpty()) {
            hideScript = "";
            return;
        }
        StringBuilder sb = new StringBuilder("(function(){var a=[");
        boolean first = true;
        for (String sel : sels) {
            if (!first) sb.append(',');
            first = false;
            sb.append(JSONObject.quote(sel));
        }
        sb.append("];var d=document,e=d.getElementById('__moc_hide');if(!e){e=d.createElement('style');"
                + "e.id='__moc_hide';(d.head||d.documentElement).appendChild(e);}"
                + "e.textContent=a.map(function(s){return s+'{display:none!important}'}).join('\\n');})();");
        hideScript = sb.toString();
    }

    private void startPick() {
        if (locked) return;
        if (pageHost.isEmpty()) {
            toast("Hãy mở một trang web trước");
            return;
        }
        String script = pickJs;
        if (script.isEmpty()) {
            toast("Không nạp được công cụ chọn, thử lại sau vài giây");
            return;
        }
        byte[] r = new byte[8];
        new SecureRandom().nextBytes(r);
        StringBuilder hex = new StringBuilder();
        for (byte b : r) hex.append(String.format(Locale.ROOT, "%02x", b));
        pickNonce = hex.toString(); // trang web không đoán được mã này nên không giả được kết quả chọn
        picking = true;
        showNotice("Chạm vào quảng cáo cần ẩn", "Hủy", new Runnable() {
            @Override
            public void run() {
                cancelPick();
            }
        }, 0);
        web.evaluateJavascript(script.replace("__NONCE__", pickNonce), null);
    }

    private void cancelPick() {
        if (!picking) return;
        picking = false;
        web.evaluateJavascript("window.__mocPickStop&&window.__mocPickStop()", null);
        hideNoticeNow();
    }

    private void onPicked(String json) {
        picking = false;
        try {
            JSONObject o = new JSONObject(json);
            if (!o.optBoolean("ok")) {
                hideNoticeNow();
                toast("Vùng này quá lớn, hãy chạm đúng vào quảng cáo");
                return;
            }
            final String sel = o.optString("sel", "");
            if (sel.isEmpty() || sel.length() > 300) {
                hideNoticeNow();
                toast("Đã ẩn, nhưng không nhớ được cho lần mở sau");
                return;
            }
            final String key = HIDE_PREFIX + NavGuard.siteOf(pageHost);
            Set<String> sels = hideSelectors();
            if (sels.size() < 60) sels.add(sel);
            prefs.edit().putStringSet(key, sels).apply();
            refreshHideScript();
            showNotice("Đã ẩn quảng cáo này", "Hoàn tác", new Runnable() {
                @Override
                public void run() {
                    Set<String> now = hideSelectors();
                    now.remove(sel);
                    prefs.edit().putStringSet(key, now).apply();
                    refreshHideScript();
                    web.reload();
                }
            }, 8000);
        } catch (Exception e) {
            hideNoticeNow();
        }
    }

    private String readAsset(String name) {
        try {
            InputStream in = activity.getAssets().open(name);
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                return out.toString("UTF-8");
            } finally {
                in.close();
            }
        } catch (Exception e) {
            return "";
        }
    }

    // ---------------------------------------------------------------- tiện ích

    private void toast(String text) {
        Toast.makeText(activity, text, Toast.LENGTH_SHORT).show();
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && getWindowToken() != null) imm.hideSoftInputFromWindow(getWindowToken(), 0);
    }

    private void showKeyboard(final View target) {
        target.post(new Runnable() {
            @Override
            public void run() {
                InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(target, InputMethodManager.SHOW_IMPLICIT);
            }
        });
    }
}
