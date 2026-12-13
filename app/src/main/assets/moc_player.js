// Trình phát video trên trang web (tab Web), chạy trong mọi khung của trang, kể cả khung trình phát nhúng từ trang khác:
//  - Chạm một lần vào mặt video không làm dừng video: trang vẫn hiện nút điều khiển như thường (giống bên Facebook),
//    muốn dừng thì bấm nút dừng của trình phát.
//  - Bấm đúp bên trái/phải video để tua lùi/tới 10 giây; chạm tiếp liền sau đó thì tua thêm 10 giây mỗi lần.
// Video có thanh điều khiển sẵn của trình duyệt và trang YouTube (đã có cử chỉ riêng) thì để nguyên.
(function () {
  if (window.__mocPlayer) return;
  window.__mocPlayer = 1;
  try {
    if (/(^|\.)youtube(-nocookie)?\.com$/i.test(location.hostname)) return;

    var DOUBLE_MS = 320, CHAIN_MS = 750, STEP = 10, TAP_MS = 600, SLOP = 14;
    var g = null;          // cú chạm đang diễn ra
    var last = null;       // lần chạm một cái gần nhất lên mặt video (để nhận ra bấm đúp)
    var chain = null;      // đang tua liên tiếp
    var quiet = null;      // nuốt các sự kiện chuột/click giả lập sau một cú chạm đã dùng để tua
    var bubble = null, bubbleTimer = null;

    function now() { return Date.now(); }

    function nameOf(el) {
      var c = el.className;
      if (c && typeof c !== 'string') c = c.baseVal || '';
      return (el.id || '') + ' ' + (c || '');
    }

    function up(n) {
      return n.parentElement || (n.parentNode && n.parentNode.host) || null;
    }

    // Video lớn nhất nằm dưới điểm chạm
    function videoAt(x, y) {
      var vs = document.getElementsByTagName('video'), best = null, bestArea = 0;
      for (var i = 0; i < vs.length; i++) {
        var r = vs[i].getBoundingClientRect();
        if (r.width < 80 || r.height < 60) continue;
        if (x < r.left || x > r.right || y < r.top || y > r.bottom) continue;
        if (r.width * r.height > bestArea) { best = vs[i]; bestArea = r.width * r.height; }
      }
      return best;
    }

    var CTRL_TAG = /^(BUTTON|A|INPUT|SELECT|TEXTAREA|LABEL|OPTION|SUMMARY|DETAILS)$/;
    var CTRL_ROLE = /^(button|link|slider|menu|menuitem|menuitemradio|menuitemcheckbox|option|listbox|checkbox|radio|switch|tab|progressbar|scrollbar|dialog)$/i;
    var PANEL = /setting|menu|popup|dialog|modal|sheet/i;

    // Cú chạm rơi vào mặt video (chính thẻ video hoặc lớp phủ lớn của trình phát), không phải nút, biểu tượng,
    // thanh điều khiển hay bảng cài đặt. Chỉ tính phần tử thuộc khung trình phát (video và vài lớp cha của nó).
    function onSurface(e, v) {
      var path = e.composedPath ? e.composedPath() : [e.target];
      var box = [], n = v;
      for (var b = 0; b < 5 && n && n !== document.body && n !== document.documentElement; b++) { box.push(n); n = up(n); }
      var inBox = false;
      for (var i = 0; i < path.length; i++) if (box.indexOf(path[i]) >= 0) { inBox = true; break; }
      if (!inBox) return false;
      var vr = v.getBoundingClientRect(), va = vr.width * vr.height;
      for (var j = 0; j < path.length && j < 12; j++) {
        var el = path[j];
        if (!el || el.nodeType !== 1) continue;
        if (el === v) return true;
        if (CTRL_TAG.test(el.tagName) || el.isContentEditable) return false;
        var role = el.getAttribute('role');
        if (role && CTRL_ROLE.test(role)) return false;
        var r = el.getBoundingClientRect();
        if (r.width * r.height < va * 0.5) return false;   // phần tử nhỏ đè lên video: nút, biểu tượng, thanh điều khiển
        return !PANEL.test(nameOf(el));                     // lớp lớn phủ video: lớp chạm của trình phát
      }
      return false;
    }

    function stop(e) {
      if (e.cancelable) e.preventDefault();
      e.stopPropagation();
      e.stopImmediatePropagation();
    }

    // Trang dừng video vì cú chạm lên mặt video thì cho phát tiếp ngay
    function keepPlaying(v) {
      var until = now() + 900;
      function resume() {
        if (now() > until || v.ended || !v.paused) return;
        try {
          var p = v.play();
          if (p && p.catch) p.catch(function () {});
        } catch (x) {}
      }
      if (v.paused) { resume(); return; }
      var onPause = function () {
        v.removeEventListener('pause', onPause, true);
        setTimeout(resume, 0);
      };
      v.addEventListener('pause', onPause, true);
      setTimeout(function () { v.removeEventListener('pause', onPause, true); }, 950);
    }

    function showBubble(v, side, total) {
      try {
        var host = document.fullscreenElement || document.webkitFullscreenElement || document.body || document.documentElement;
        if (!host || host.tagName === 'VIDEO') return;
        if (!bubble) {
          bubble = document.createElement('div');
          bubble.setAttribute('data-moc-seek', '1');
          bubble.style.cssText = 'position:fixed;z-index:2147483647;pointer-events:none;transform:translate(-50%,-50%);'
            + 'background:rgba(0,0,0,.6);color:#fff;font:600 15px/1.2 sans-serif;padding:9px 16px;border-radius:22px;'
            + 'white-space:nowrap;transition:opacity .25s;margin:0;border:0';
        }
        if (bubble.parentNode !== host) host.appendChild(bubble);
        var r = v.getBoundingClientRect();
        bubble.textContent = side < 0 ? '« ' + total + ' giây' : total + ' giây »';
        bubble.style.left = (r.left + r.width * (side < 0 ? 0.2 : 0.8)) + 'px';
        bubble.style.top = (r.top + r.height / 2) + 'px';
        bubble.style.opacity = '1';
        clearTimeout(bubbleTimer);
        bubbleTimer = setTimeout(function () { if (bubble) bubble.style.opacity = '0'; }, 650);
      } catch (x) {}
    }

    function seekBy(v, side) {
      var t = now();
      if (!chain || chain.v !== v || chain.side !== side || t > chain.until) chain = { v: v, side: side, total: 0 };
      chain.total += STEP;
      chain.until = t + CHAIN_MS;
      last = null;
      try {
        var to = (v.currentTime || 0) + side * STEP;
        if (isFinite(v.duration) && v.duration > 0) to = Math.min(to, v.duration - 0.3);
        v.currentTime = Math.max(0, to);
      } catch (x) {}
      showBubble(v, side, chain.total);
    }

    function onDown(e) {
      if (e.pointerType !== 'touch' || e.isPrimary === false) { g = null; return; }
      var v = videoAt(e.clientX, e.clientY);
      if (!v || v.controls) { g = null; return; }
      var vr = v.getBoundingClientRect(), rel = (e.clientX - vr.left) / vr.width, t = now();
      g = {
        v: v, x: e.clientX, y: e.clientY, t: t, moved: false, swallow: false,
        surface: onSurface(e, v), side: rel < 0.4 ? -1 : (rel > 0.6 ? 1 : 0), playing: !v.paused && !v.ended
      };
      if (g.surface && g.side) {
        if (chain && chain.v === v && chain.side === g.side && t < chain.until) g.swallow = true;
        else if (last && last.v === v && last.side === g.side && t - last.t < DOUBLE_MS
            && Math.abs(last.x - g.x) < 120 && Math.abs(last.y - g.y) < 120) g.swallow = true;
      }
      if (g.swallow) { stop(e); holdTouch(); }
    }

    function onMove(e) {
      if (!g) return;
      var p = e.touches ? e.touches[0] : e;
      if (p && (Math.abs(p.clientX - g.x) > SLOP || Math.abs(p.clientY - g.y) > SLOP)) g.moved = true;
      if (g.swallow) stop(e);
    }

    function onUp(e) {
      if (!g || e.pointerType !== 'touch') return;
      var cur = g, t = now();
      if (cur.swallow) {
        stop(e);
        quiet = { until: t + 450, x: cur.x, y: cur.y };
        if (!cur.moved && t - cur.t < TAP_MS) seekBy(cur.v, cur.side);
        return;
      }
      if (cur.moved || t - cur.t > TAP_MS || !cur.surface) { last = null; return; }
      last = cur.side ? { v: cur.v, side: cur.side, t: t, x: cur.x, y: cur.y } : null;
      if (cur.playing) keepPlaying(cur.v);
    }

    function onQuiet(e) {
      if (quiet && now() < quiet.until && Math.abs(e.clientX - quiet.x) < 60 && Math.abs(e.clientY - quiet.y) < 60) stop(e);
    }

    // Các sự kiện chạm (touch) chỉ cần chặn trong lúc đang nuốt cú chạm thứ hai của bấm đúp. Gắn cố định thì Chrome
    // phải chờ script mỗi lần cuộn trang, nên chỉ gắn trong đúng cú chạm đó (sự kiện con trỏ đến trước sự kiện chạm).
    var opt = { capture: true, passive: false };
    var holding = false;
    function onTouch(e) {
      if (e.touches && e.touches.length > 1) { g = null; releaseTouch(); return; }  // hai ngón: phóng to, không phải chạm
      if (g && g.swallow) stop(e);
      if (e.type === 'touchend' || e.type === 'touchcancel') releaseTouch();
    }
    function holdTouch() {
      if (holding) return;
      holding = true;
      ['touchstart', 'touchmove', 'touchend', 'touchcancel'].forEach(function (n) { window.addEventListener(n, onTouch, opt); });
    }
    function releaseTouch() {
      if (!holding) return;
      holding = false;
      ['touchstart', 'touchmove', 'touchend', 'touchcancel'].forEach(function (n) { window.removeEventListener(n, onTouch, opt); });
    }

    window.addEventListener('pointerdown', onDown, opt);
    window.addEventListener('pointermove', onMove, opt);
    window.addEventListener('pointerup', onUp, opt);
    window.addEventListener('pointercancel', function () { if (g) g.moved = true; }, opt);
    ['mousedown', 'mouseup', 'click', 'dblclick'].forEach(function (n) { window.addEventListener(n, onQuiet, opt); });
  } catch (err) {}
})();
