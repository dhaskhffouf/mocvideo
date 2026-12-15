package app.mocvideo;

import static app.mocvideo.Ui.*;

import android.annotation.SuppressLint;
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
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.webkit.ScriptHandler;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.security.SecureRandom;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Tab Web: duyệt web có chặn quảng cáo, khóa bằng vân tay/khuôn mặt hoặc mật khẩu.
 *
 * Khóa chỉ che tab này và chặn người mượn máy; nó không mã hóa dữ liệu duyệt web.
 */
final class WebTab extends LinearLayout {
    private static final String PREF_FILE = "mocvideo_web";
    private static final String K_DESKTOP = "desktop", K_ENGINE = "engine", K_HOME = "home_url", K_ALLOW = "ad_allow", K_ASKED = "lock_asked",
            K_GUARD = "nav_guard", K_HISTORY = "history", K_HISTORY_ON = "history_on", K_PLAYER_TOUCH = "player_touch",
            HIDE_PREFIX = "hide:";
    private static final String START_PAGE = "<html><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
            + "<style>body{background:#0f1116;color:#8f97a8;font:16px sans-serif;display:flex;align-items:center;"
            + "justify-content:center;height:100vh;margin:0;text-align:center;line-height:1.6}</style></head>"
            + "<body><div>Nhập địa chỉ hoặc từ khóa<br>ở thanh phía trên</div></body></html>";

    private final Activity activity;
    private final SharedPreferences prefs;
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
    private TextView backButton, forwardButton, statusLine;
    private ProgressBar progress;

    private LinearLayout topBar, lockOverlay;
    private HorizontalScrollView tabScroll; // hàng tab, chỉ hiện khi có từ 2 tab
    private LinearLayout tabChips;
    private final List<AlertDialog> dialogs = new ArrayList<AlertDialog>();
    private BiometricGate verifyGate;
    private EditText lockPassword;
    private TextView lockMessage, lockBioButton, lockOpenButton;

    private boolean locked;
    private boolean shown;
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

    WebTab(Activity activity) {
        super(activity);
        this.activity = activity;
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
                overlayJs = readAsset("moc_overlay.js");
                pickJs = readAsset("moc_pick.js");
                playerJs = readAsset("moc_player.js");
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

    private void buildUi() {
        LinearLayout bar = row(activity);
        bar.setPadding(0, dp(activity, 8), 0, dp(activity, 6));

        backButton = iconButton("‹", new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (web.canGoBack()) web.goBack();
            }
        });
        forwardButton = iconButton("›", new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (web.canGoForward()) web.goForward();
            }
        });
        bar.addView(backButton, size(activity, 34, 40, 0));
        bar.addView(forwardButton, size(activity, 34, 40, 4));
        TextView homeButton = iconButton("🏠", new OnClickListener() {
            @Override
            public void onClick(View v) {
                goHomePage();
            }
        });
        homeButton.setTextSize(16);
        homeButton.setContentDescription("Trang chủ");
        bar.addView(homeButton, size(activity, 34, 40, 4));

        address = new EditText(activity);
        address.setHint("Địa chỉ hoặc từ khóa");
        address.setSingleLine(true);
        address.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        address.setTextSize(14);
        address.setTextColor(TEXT);
        address.setHintTextColor(DIM);
        address.setBackground(round(activity, PANEL, 20));
        address.setPadding(dp(activity, 14), 0, dp(activity, 14), 0);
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

        bar.addView(iconButton("↻", new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (progress.getVisibility() == View.VISIBLE) web.stopLoading();
                else web.reload();
            }
        }), size(activity, 34, 40, 6));
        bar.addView(iconButton("⋮", new OnClickListener() {
            @Override
            public void onClick(View v) {
                showMenu();
            }
        }), size(activity, 34, 40, 2));
        addView(bar);
        topBar = bar;

        tabScroll = new HorizontalScrollView(activity);
        tabScroll.setHorizontalScrollBarEnabled(false);
        tabChips = row(activity);
        tabChips.setGravity(Gravity.CENTER_VERTICAL);
        tabScroll.addView(tabChips, new FrameLayout.LayoutParams(-2, -1));
        tabScroll.setVisibility(View.GONE);
        LinearLayout.LayoutParams stripParams = new LinearLayout.LayoutParams(-1, dp(activity, 36));
        stripParams.bottomMargin = dp(activity, 4);
        addView(tabScroll, stripParams);

        statusLine = label(activity, "", 12, 0xff5ec27a);
        statusLine.setPadding(dp(activity, 4), 0, 0, dp(activity, 4));
        statusLine.setVisibility(View.GONE);
        addView(statusLine);

        progress = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgressTintList(ColorStateList.valueOf(ACCENT));
        progress.setVisibility(View.GONE);
        addView(progress, new LinearLayout.LayoutParams(-1, dp(activity, 3)));

        body = new FrameLayout(activity);
        addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        web = newTabView(tabs.add(TabSet.NO_TAB));
        body.addView(web, new FrameLayout.LayoutParams(-1, -1));
        buildNotice();
        buildLockOverlay();
        body.addView(lockOverlay, new FrameLayout.LayoutParams(-1, -1));
        lockOverlay.setVisibility(View.GONE);
        updateNav();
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
        TextView title = label(activity, "Tab Web đang khóa", 18, TEXT);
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

    /** Tab Web được hiện hoặc ẩn đi. */
    void onTabVisible(boolean visible) {
        if (visible == shown) return;
        shown = visible;
        updateSecure();
        if (visible) {
            setVisibility(View.VISIBLE);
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
            cancelBiometric();
            hideKeyboard();
            hideCustomView();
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
        if (web.canGoBack()) {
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
                toast("Tab Web chưa hỗ trợ tải file");
            }
        });
        v.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (request.isForMainFrame() || adsOffHere()) return null;
                String host = request.getUrl().getHost();
                // Người dùng chủ động mở một tên miền có trong danh sách thì không chặn chính nó
                if (host != null && !host.equalsIgnoreCase(pageHost) && adBlocker.isBlockedHost(host)) {
                    blocked.incrementAndGet();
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
                    if (allowNav(u, false, request.hasGesture())) return false;
                    blocked.incrementAndGet();
                    showBlocked(u);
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
                noteTab(view, url, "");
                if (view != web) return;
                pageHost = hostOf(url);
                blocked.set(0);
                picking = false;
                injectStage = 0;
                hideNoticeNow();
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
                recordVisit(url, view.getTitle());
                noteTab(view, url, view.getTitle());
                if (view != web) return;
                progress.setVisibility(View.GONE);
                showAddress(url);
                updateNav();
                updateStatus();
                injectCosmetic(view);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame() && String.valueOf(error.getDescription()).contains("CLEARTEXT")) {
                    toast("Trang này chỉ có http (không mã hóa) nên tab Web không mở. Thử gõ lại với https.");
                }
            }

            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                if (!isLiveTabView(view)) return true; // tab này đã đóng hoặc đã dựng lại rồi
                rebuildWebView(view);
                toast("Trang bị lỗi bộ nhớ, đã tải lại tab Web");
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
        tabs.setUrl(id, "");
        tabs.setTitle(id, "");
        if (wasActive) syncToActiveTab();
        else refreshTabStrip();
    }

    private void loadStartPage() {
        web.loadDataWithBaseURL(null, START_PAGE, "text/html", "UTF-8", null);
    }

    private void injectCosmetic(WebView view) {
        String js = hideScript; // phần tử người dùng đã chọn ẩn thì luôn áp dụng
        if (!adsOffHere()) js = AdBlocker.COSMETIC_JS + "\n" + overlayJs + "\n" + js;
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
        refreshTabStrip();
    }

    /** Gắn WebView của tab vừa chọn lên màn hình thay cho tab cũ (tabs đã chọn tab mới trước khi gọi). */
    private void showTabView(WebView next) {
        WebView old = web;
        if (next == old) return;
        hideCustomView(); // video toàn màn hình thuộc về tab cũ
        if (picking) cancelPick();
        hideNoticeNow();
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
        refreshTabStrip();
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
        showTabView(v);
        if (url == null) {
            loadStartPage();
            address.setText("");
            address.requestFocus();
            showKeyboard(address);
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
        removePlayerScript(v);
        if (wasActive) {
            WebView next = views.get(now);
            if (next != null) showTabView(next);
        } else {
            refreshTabStrip();
        }
        v.stopLoading();
        v.destroy();
    }

    private void goHomePage() {
        boolean google = "google".equals(prefs.getString(K_ENGINE, "ddg"));
        web.loadUrl(HomePage.urlFor(prefs.getString(K_HOME, null), google));
        web.requestFocus();
        hideKeyboard();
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

    /** Vẽ lại hàng tab. Chỉ hiện khi có từ 2 tab và tab Web không bị khóa (tiêu đề tab không được lộ ra khi khóa). */
    private void refreshTabStrip() {
        tabChips.removeAllViews();
        if (locked || tabs.size() < 2) {
            tabScroll.setVisibility(View.GONE);
            return;
        }
        tabScroll.setVisibility(View.VISIBLE);
        final View[] activeChip = new View[1];
        for (int i = 0; i < tabs.size(); i++) {
            final int id = tabs.idAt(i);
            boolean on = id == tabs.activeId();
            String name = tabs.label(id);
            LinearLayout chip = row(activity);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setBackground(round(activity, on ? PANEL_HI : PANEL, 16));
            chip.setContentDescription("Tab " + name + (on ? ", đang xem" : ""));
            chip.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    switchTo(id);
                }
            });
            TextView text = label(activity, name, 13, on ? TEXT : DIM);
            text.setSingleLine(true);
            text.setPadding(dp(activity, 12), 0, dp(activity, 2), 0);
            chip.addView(text, new LinearLayout.LayoutParams(-2, -2));
            TextView close = label(activity, "✕", 12, DIM);
            close.setGravity(Gravity.CENTER);
            close.setContentDescription("Đóng tab " + name);
            close.setPadding(dp(activity, 8), 0, dp(activity, 12), 0);
            close.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    closeTab(id);
                }
            });
            chip.addView(close, new LinearLayout.LayoutParams(-2, -1));
            LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(-2, dp(activity, 32));
            chipParams.rightMargin = dp(activity, 6);
            tabChips.addView(chip, chipParams);
            if (on) activeChip[0] = chip;
        }
        if (!tabs.isFull()) {
            TextView plus = pill(activity, "+", PANEL, new OnClickListener() {
                @Override
                public void onClick(View v) {
                    openTab(null);
                }
            });
            plus.setContentDescription("Tab mới");
            plus.setTextSize(18);
            plus.setMinWidth(dp(activity, 32));
            plus.setPadding(0, 0, 0, 0);
            tabChips.addView(plus, size(activity, 34, 32, 0));
        }
        final View target = activeChip[0];
        if (target != null) {
            tabScroll.post(new Runnable() {
                @Override
                public void run() {
                    tabScroll.smoothScrollTo(Math.max(0, target.getLeft() - dp(activity, 40)), 0);
                }
            });
        }
    }

    // ---------------------------------------------------------------- lịch sử

    private boolean historyOn() {
        return !locked && prefs.getBoolean(K_HISTORY_ON, true);
    }

    private void recordVisit(String url, String title) {
        if (historyOn()) history.record(url, title, System.currentTimeMillis());
    }

    /** Hộp thoại lịch sử: tìm, chạm để mở, nút ✕ xóa từng mục, "Xóa tất cả". Tự đóng khi tab khóa lại. */
    private void showHistory() {
        final LinearLayout box = column(activity);
        box.setPadding(dp(activity, 16), dp(activity, 8), dp(activity, 16), 0);

        final EditText search = new EditText(activity);
        search.setHint("Tìm trong lịch sử");
        search.setSingleLine(true);
        search.setTextSize(14);
        search.setTextColor(TEXT);
        search.setHintTextColor(DIM);
        search.setBackground(round(activity, PANEL, 20));
        search.setPadding(dp(activity, 16), 0, dp(activity, 16), 0);
        box.addView(withClearButton(activity, search, false), new LinearLayout.LayoutParams(-1, dp(activity, 40)));

        final LinearLayout list = column(activity);
        android.widget.ScrollView scroll = new android.widget.ScrollView(activity);
        scroll.addView(list);
        int height = (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.55f);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(-1, height);
        scrollParams.topMargin = dp(activity, 8);
        box.addView(scroll, scrollParams);

        final AlertDialog[] self = new AlertDialog[1];
        final Runnable[] render = new Runnable[1];
        render[0] = new Runnable() {
            @Override
            public void run() {
                list.removeAllViews();
                String filter = search.getText().toString();
                List<WebHistory.Entry> entries = history.list(filter);
                if (entries.isEmpty()) {
                    TextView none = label(activity, filter.trim().isEmpty() ? "Chưa có lịch sử." : "Không tìm thấy.", 14, DIM);
                    none.setPadding(dp(activity, 4), dp(activity, 16), 0, 0);
                    list.addView(none);
                    return;
                }
                long now = System.currentTimeMillis();
                java.util.TimeZone zone = java.util.TimeZone.getDefault();
                String lastDay = "";
                int shownRows = 0;
                for (final WebHistory.Entry e : entries) {
                    if (shownRows++ >= 200) break; // danh sách dài thì tìm để thu hẹp
                    String day = WebHistory.dayLabel(e.time, now, zone);
                    if (!day.equals(lastDay)) {
                        lastDay = day;
                        TextView head = label(activity, day, 12, ACCENT);
                        head.setPadding(dp(activity, 4), dp(activity, 12), 0, dp(activity, 2));
                        list.addView(head);
                    }
                    LinearLayout line = row(activity);
                    line.setBackground(pressable(activity, PANEL, 10));
                    line.setPadding(dp(activity, 10), dp(activity, 6), 0, dp(activity, 6));
                    line.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            if (self[0] != null) self[0].dismiss();
                            web.loadUrl(e.url);
                        }
                    });
                    LinearLayout text = column(activity);
                    TextView title = label(activity, e.title, 14, TEXT);
                    title.setSingleLine(true);
                    title.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    text.addView(title);
                    TextView sub = label(activity, e.url.replaceFirst("^https?://", ""), 11, DIM);
                    sub.setSingleLine(true);
                    sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    text.addView(sub);
                    line.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
                    line.addView(icon(activity, R.drawable.ic_close, 0, "Xóa mục này", new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            history.remove(e.url);
                            render[0].run();
                        }
                    }), size(activity, 36, 36, 0));
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                    lp.topMargin = dp(activity, 4);
                    list.addView(line, lp);
                }
            }
        };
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
        render[0].run();

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Lịch sử duyệt web")
                .setView(box)
                .setNeutralButton("Xóa tất cả", null)
                .setNegativeButton("Đóng", null)
                .create();
        self[0] = dialog;
        // Khi tab có khóa, chặn chụp màn hình cả hộp thoại này (cửa sổ riêng, không nằm trong cờ của Activity)
        if (lock.isEnabled() && dialog.getWindow() != null) {
            dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
        showDialog(dialog);
        // Giữ hộp thoại khi bấm "Xóa tất cả" để hỏi lại trước
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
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
        web.loadUrl(url);
        web.requestFocus();
        hideKeyboard();
    }

    private String searchUrl(String query) {
        String q;
        try {
            q = URLEncoder.encode(query, "UTF-8");
        } catch (Exception e) {
            q = query;
        }
        return "google".equals(prefs.getString(K_ENGINE, "ddg"))
                ? "https://www.google.com/search?q=" + q
                : "https://duckduckgo.com/?q=" + q;
    }

    private void showAddress(String url) {
        if (url == null || url.startsWith("about:") || url.startsWith("data:")) url = "";
        if (!address.hasFocus()) address.setText(url);
    }

    private void updateNav() {
        backButton.setAlpha(web.canGoBack() ? 1f : 0.35f);
        forwardButton.setAlpha(web.canGoForward() ? 1f : 0.35f);
    }

    private void updateStatus() {
        String text = null;
        if (!locked && !pageHost.isEmpty()) {
            if (adsOffHere()) text = "Chặn quảng cáo đang TẮT cho trang này";
            else if (blocked.get() > 0) text = "Đã chặn " + blocked.get() + " yêu cầu quảng cáo/theo dõi";
        }
        statusLine.setVisibility(text == null ? View.GONE : View.VISIBLE);
        if (text != null) statusLine.setText(text);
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
        topBar.setVisibility(View.GONE);
        tabScroll.setVisibility(View.GONE); // tiêu đề các tab cũng không được lộ ra khi khóa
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
        topBar.setVisibility(View.VISIBLE);
        refreshTabStrip();
        web.setVisibility(View.VISIBLE);
        web.onResume();
        showAddress(web.getUrl());
        updateNav();
        updateStatus();
        hideKeyboard();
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
        gate.authenticate(activity, "Mở khóa tab Web", "Dùng vân tay hoặc khuôn mặt", new BiometricGate.Callback() {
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
                .setTitle(firstRun ? "Khóa tab Web" : "Đổi mật khẩu")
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
                            toast(firstRun ? "Đã bật khóa tab Web" : "Đã đổi mật khẩu");
                        }
                    }
                });
            }
        });
        showDialog(dialog);
    }

    // ---------------------------------------------------------------- menu

    private void showMenu() {
        final List<String> labels = new ArrayList<String>();
        final List<Runnable> actions = new ArrayList<Runnable>();

        if (!tabs.isFull()) {
            labels.add("Tab mới (đang mở " + tabs.size() + "/" + TabSet.MAX_TABS + ")");
            actions.add(new Runnable() {
                @Override
                public void run() {
                    openTab(null);
                }
            });
        }
        if (web.canGoForward()) {
            labels.add("Tiến");
            actions.add(new Runnable() {
                @Override
                public void run() {
                    web.goForward();
                }
            });
        }
        if (!pageHost.isEmpty()) {
            final boolean off = adsOffHere();
            labels.add(off ? "Bật lại chặn quảng cáo cho " + pageHost : "Tắt chặn quảng cáo cho trang này");
            actions.add(new Runnable() {
                @Override
                public void run() {
                    toggleAdsForPage(off);
                }
            });
        }
        final boolean desktop = prefs.getBoolean(K_DESKTOP, false);
        labels.add("Chế độ máy tính: " + (desktop ? "BẬT" : "TẮT") + " (bấm để " + (desktop ? "tắt" : "bật") + ")");
        actions.add(new Runnable() {
            @Override
            public void run() {
                prefs.edit().putBoolean(K_DESKTOP, !desktop).apply();
                for (WebView v : new ArrayList<WebView>(views.values())) {
                    v.getSettings().setUserAgentString(!desktop ? desktopUserAgent() : defaultUa);
                }
                web.reload();
            }
        });
        final boolean google = "google".equals(prefs.getString(K_ENGINE, "ddg"));
        labels.add("Tìm kiếm bằng: " + (google ? "Google" : "DuckDuckGo") + " (bấm để đổi)");
        actions.add(new Runnable() {
            @Override
            public void run() {
                prefs.edit().putString(K_ENGINE, google ? "ddg" : "google").apply();
                toast("Đã đổi sang " + (google ? "DuckDuckGo" : "Google"));
            }
        });
        final String homeToSave = HomePage.toStore(web.getUrl());
        if (homeToSave != null) {
            labels.add("Đặt trang hiện tại làm trang chủ");
            actions.add(new Runnable() {
                @Override
                public void run() {
                    prefs.edit().putString(K_HOME, homeToSave).apply();
                    toast("Đã đặt làm trang chủ: " + hostOf(homeToSave));
                }
            });
        }
        final String homeNow = prefs.getString(K_HOME, null);
        if (HomePage.isUsable(homeNow)) {
            labels.add("Trang chủ đang đặt: " + hostOf(homeNow) + " (bấm để về trang tìm kiếm mặc định)");
            actions.add(new Runnable() {
                @Override
                public void run() {
                    prefs.edit().remove(K_HOME).apply();
                    toast("Đã đặt lại trang chủ mặc định");
                }
            });
        }
        if (!pageHost.isEmpty()) {
            labels.add("Ẩn quảng cáo nổi (chạm vào để ẩn)");
            actions.add(new Runnable() {
                @Override
                public void run() {
                    startPick();
                }
            });
            final int savedCount = hideSelectors().size();
            if (savedCount > 0) {
                labels.add("Hiện lại " + savedCount + " phần tử đã ẩn trên trang này");
                actions.add(new Runnable() {
                    @Override
                    public void run() {
                        prefs.edit().remove(HIDE_PREFIX + NavGuard.siteOf(pageHost)).apply();
                        refreshHideScript();
                        web.reload();
                    }
                });
            }
        }
        final boolean guard = guardOn();
        labels.add("Chặn nhảy trang: " + (guard ? "BẬT" : "TẮT") + " (bấm để " + (guard ? "tắt" : "bật") + ")");
        actions.add(new Runnable() {
            @Override
            public void run() {
                prefs.edit().putBoolean(K_GUARD, !guard).apply();
                for (WebView v : new ArrayList<WebView>(views.values())) v.getSettings().setSupportMultipleWindows(!guard);
                toast(guard ? "Đã tắt chặn nhảy trang" : "Đã bật chặn nhảy trang");
            }
        });
        final boolean playerOn = playerTouchOn();
        labels.add("Video: chạm không dừng, bấm đúp tua: " + (playerOn ? "BẬT" : "TẮT") + " (bấm để " + (playerOn ? "tắt" : "bật") + ")");
        actions.add(new Runnable() {
            @Override
            public void run() {
                prefs.edit().putBoolean(K_PLAYER_TOUCH, !playerOn).apply();
                installPlayerScript();
                web.reload();
                toast(playerOn ? "Đã tắt: chạm vào video sẽ dừng/phát như trang quy định"
                        : "Đã bật: chạm vào video chỉ hiện nút, bấm đúp trái/phải để tua 10 giây");
            }
        });
        labels.add("Cập nhật danh sách chặn quảng cáo (" + adBlocker.size() + " tên miền)");
        actions.add(new Runnable() {
            @Override
            public void run() {
                updateAdList();
            }
        });
        labels.add("Lịch sử duyệt web (" + history.size() + ")");
        actions.add(new Runnable() {
            @Override
            public void run() {
                showHistory();
            }
        });
        final boolean histOn = prefs.getBoolean(K_HISTORY_ON, true);
        labels.add("Lưu lịch sử: " + (histOn ? "BẬT" : "TẮT") + " (bấm để " + (histOn ? "tắt" : "bật") + ")");
        actions.add(new Runnable() {
            @Override
            public void run() {
                prefs.edit().putBoolean(K_HISTORY_ON, !histOn).apply();
                toast(histOn ? "Đã tắt lưu lịch sử (lịch sử cũ vẫn còn, xóa trong mục Lịch sử)" : "Đã bật lưu lịch sử");
            }
        });
        labels.add("Xóa lịch sử và bộ nhớ đệm");
        actions.add(new Runnable() {
            @Override
            public void run() {
                history.clear();
                web.clearCache(true);
                for (WebView v : new ArrayList<WebView>(views.values())) v.clearHistory();
                updateNav();
                toast("Đã xóa lịch sử và bộ nhớ đệm của tab Web");
            }
        });
        if (lock.isEnabled()) {
            labels.add("Khóa ngay");
            actions.add(new Runnable() {
                @Override
                public void run() {
                    lockNow();
                }
            });
            labels.add("Đổi mật khẩu");
            actions.add(new Runnable() {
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
            labels.add("Tắt khóa tab Web");
            actions.add(new Runnable() {
                @Override
                public void run() {
                    verifyOwner(new Runnable() {
                        @Override
                        public void run() {
                            lock.clear();
                            updateSecure();
                            toast("Đã tắt khóa tab Web");
                        }
                    });
                }
            });
        } else {
            labels.add("Bật khóa tab Web (đặt mật khẩu)");
            actions.add(new Runnable() {
                @Override
                public void run() {
                    showSetPassword(true);
                }
            });
        }

        showDialog(new AlertDialog.Builder(activity)
                .setItems(labels.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        actions.get(which).run();
                    }
                })
                .setNegativeButton("Đóng", null)
                .create());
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

    private void updateAdList() {
        toast("Đang tải danh sách mới...");
        new Thread() {
            @Override
            public void run() {
                String error = null;
                int count = 0;
                try {
                    count = adBlocker.update(activity.getApplicationContext());
                } catch (Exception e) {
                    error = String.valueOf(e.getMessage());
                }
                final String problem = error;
                final int n = count;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (activity.isFinishing()) return;
                        toast(problem != null ? "Không cập nhật được: " + problem : "Đã cập nhật: " + n + " tên miền");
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
            blocked.incrementAndGet();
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
