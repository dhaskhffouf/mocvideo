// Mốc Video, trình duyệt: chặn quảng cáo khi xem YouTube bằng trang web (youtube.com, m.youtube.com).
// Làm hai việc: (1) ẩn các khung quảng cáo nằm giữa danh sách video và biểu ngữ chèn trên trình phát;
// (2) khi trình phát đang chiếu quảng cáo thì bấm "Bỏ qua", tắt tiếng và tua tới cuối quảng cáo, xong trả lại như cũ.
// App chỉ chèn file này vào trang youtube.com. Chèn nhiều lần (mỗi lần tải trang) vẫn chỉ chạy một bản.
// Hàm window.__mocYtAds.tick() chạy một lượt kiểm tra, dùng cho bài thử.
(function () {
  try {
    if (!/(^|\.)youtube\.com$/.test(location.hostname)) return;
    if (window.__mocYtAds) return;

    // Thời lượng video chính gần nhất (giây), để không tua nhầm video chính khi cờ quảng cáo còn sót lại.
    var mainDur = 0;
    var ad = null; // trạng thái trước khi quảng cáo chiếu: { muted, rate, changedRate }
    var clicked = 0;

    var HIDE = [
      'ytd-ad-slot-renderer', 'ytd-in-feed-ad-layout-renderer', 'ytd-display-ad-renderer',
      'ytd-promoted-sparkles-web-renderer', 'ytd-promoted-video-renderer', 'ytd-banner-promo-renderer',
      'ytd-statement-banner-renderer', 'ytd-companion-slot-renderer', 'ytd-action-companion-ad-renderer',
      'ytd-player-legacy-desktop-watch-ads-renderer', 'ytd-engagement-panel-section-list-renderer[target-id="engagement-panel-ads"]',
      'ytm-promoted-sparkles-web-renderer', 'ytm-promoted-video-renderer', 'ytm-companion-slot', 'ytm-companion-ad-renderer',
      'ytm-display-ad-renderer', 'ytm-in-feed-ad-layout-renderer', 'ytm-ad-slot-renderer', 'ytm-statement-banner-renderer',
      '#masthead-ad', '#player-ads', '.ytp-ad-overlay-container', '.ytp-ad-overlay-slot', '.ytp-ad-text-overlay',
      '.ytp-ad-image-overlay', '.ytp-paid-content-overlay', '.ytp-ce-covering-overlay.ytp-ad-overlay'
    ];

    function addCss() {
      if (document.getElementById('__mocYtAdsCss')) return;
      var s = document.createElement('style');
      s.id = '__mocYtAdsCss';
      var out = '';
      for (var i = 0; i < HIDE.length; i++) out += HIDE[i] + '{display:none!important}\n';
      s.textContent = out;
      (document.head || document.documentElement).appendChild(s);
    }

    // Thời lượng video chính theo thông tin trang (nếu khớp mã video trong địa chỉ), 0 nếu không biết.
    function pageMainDur() {
      try {
        var m = /[?&]v=([\w-]{11})/.exec(location.search);
        var d = window.ytInitialPlayerResponse && window.ytInitialPlayerResponse.videoDetails;
        if (m && d && d.videoId === m[1]) {
          var n = Number(d.lengthSeconds);
          if (n > 0 && isFinite(n)) return n;
        }
      } catch (e) {}
      return 0;
    }

    function isMainLength(d) {
      if (mainDur > 0 && Math.abs(d - mainDur) < 1.5) return true;
      var p = pageMainDur();
      return p > 0 && Math.abs(d - p) < 1.5;
    }

    function tick() {
      try {
        var p = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
        if (!p) return;
        var v = p.querySelector('video') || document.querySelector('video');
        var showing = p.classList.contains('ad-showing') || p.classList.contains('ad-interrupting');

        var skip = document.querySelector('.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button, .ytp-ad-skip-button-container button');
        if (skip) { skip.click(); clicked++; }
        var close = document.querySelector('.ytp-ad-overlay-close-button');
        if (close) close.click();

        if (!v) return;
        if (showing) {
          if (!ad) ad = { muted: v.muted, rate: v.playbackRate, changedRate: false };
          v.muted = true;
          var d = v.duration;
          if (d && isFinite(d) && d > 0) {
            if (!isMainLength(d) && v.currentTime < d) v.currentTime = d; // tới cuối quảng cáo: trang tự chuyển về video chính
          } else if (v.playbackRate !== 16) {
            v.playbackRate = 16; // chưa biết thời lượng quảng cáo thì chỉ có thể tua nhanh
            ad.changedRate = true;
          }
        } else if (ad) {
          v.muted = ad.muted;
          if (ad.changedRate) v.playbackRate = ad.rate;
          ad = null;
          if (v.paused && !v.ended) { try { v.play(); } catch (e) {} } // quảng cáo vừa hết mà video chính đang dừng thì phát tiếp
        } else if (v.duration && isFinite(v.duration) && v.duration > 0) {
          mainDur = v.duration;
        }
      } catch (e) {}
    }

    window.__mocYtAds = { tick: tick, clicks: function () { return clicked; } };
    addCss();
    setInterval(function () { if (!document.hidden) tick(); }, 300);
    tick();
  } catch (e) {}
})();
