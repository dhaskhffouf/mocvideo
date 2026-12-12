// Mốc Video, tab Web: chế độ "chạm vào quảng cáo để ẩn". __NONCE__ được thay bằng mã ngẫu nhiên mỗi lần bật.
(function () {
  if (window.__mocPick) return;
  window.__mocPick = 1;
  var N = '__NONCE__';
  var EVENTS = ['click', 'mousedown', 'mouseup', 'pointerdown', 'pointerup', 'touchstart', 'touchend'];

  function say(obj) { console.log('__moc__' + N + '|' + JSON.stringify(obj)); }
  function esc(s) { return (window.CSS && CSS.escape) ? CSS.escape(s) : String(s).replace(/[^\w-]/g, '\\$&'); }
  function unique(css, el) {
    try { return document.querySelectorAll(css).length === 1 && document.querySelector(css) === el; } catch (e) { return false; }
  }

  function selectorOf(el) {
    if (el.id && unique('#' + esc(el.id), el)) return '#' + esc(el.id);
    var parts = [], cur = el, depth = 0;
    while (cur && cur.nodeType === 1 && cur !== document.body && cur !== document.documentElement && depth < 7) {
      if (cur.id && unique('#' + esc(cur.id), cur)) { parts.unshift('#' + esc(cur.id)); break; }
      var part = cur.tagName.toLowerCase();
      var cls = (typeof cur.className === 'string' ? cur.className.trim().split(/\s+/) : [])
        .filter(function (c) { return c && c.length < 40 && !/^\d/.test(c); }).slice(0, 2);
      for (var i = 0; i < cls.length; i++) part += '.' + esc(cls[i]);
      var par = cur.parentElement;
      if (par) {
        var same = Array.prototype.filter.call(par.children, function (x) { return x.tagName === cur.tagName; });
        if (same.length > 1) part += ':nth-of-type(' + (Array.prototype.indexOf.call(par.children, cur) >= 0 ? (same.indexOf(cur) + 1) : 1) + ')';
      }
      parts.unshift(part);
      var css = parts.join(' > ');
      if (unique(css, el)) return css;
      cur = par;
      depth++;
    }
    var all = parts.join(' > ');
    return unique(all, el) ? all : null;
  }

  // Chọn phần tử cần ẩn: phần tử nổi ngoài cùng chứa chỗ vừa chạm, nếu không có thì chính chỗ chạm
  function choose(t) {
    var best = null, cur = t, d = 0;
    while (cur && cur.nodeType === 1 && cur !== document.body && cur !== document.documentElement && d < 12) {
      var pos = getComputedStyle(cur).position;
      if (pos === 'fixed' || pos === 'sticky') best = cur;
      cur = cur.parentElement;
      d++;
    }
    return best || t;
  }

  function stop() {
    EVENTS.forEach(function (n) { document.removeEventListener(n, onEvent, true); });
    window.__mocPick = 0;
    window.__mocPickStop = null;
  }

  function onEvent(e) {
    e.stopPropagation();
    e.stopImmediatePropagation();
    if (e.type !== 'click') return;      // chỉ xử lý ở sự kiện click; các sự kiện chạm vẫn được đi tiếp để click xuất hiện
    e.preventDefault();
    var el = choose(e.target);
    if (!el || el === document.body || el === document.documentElement) { stop(); say({ ok: false, err: 'none' }); return; }
    var r = el.getBoundingClientRect();
    var big = (r.width * r.height) / ((window.innerWidth || 1) * (window.innerHeight || 1));
    var pos = getComputedStyle(el).position;
    if (big > 0.6 && pos !== 'fixed' && pos !== 'sticky') { stop(); say({ ok: false, err: 'big' }); return; }
    var sel = selectorOf(el);
    el.style.setProperty('display', 'none', 'important');
    el.setAttribute('data-moc-hidden', 'pick');
    stop();
    say({ ok: true, sel: sel });
  }

  window.__mocPickStop = stop;
  EVENTS.forEach(function (n) { document.addEventListener(n, onEvent, { capture: true, passive: false }); });
})();
