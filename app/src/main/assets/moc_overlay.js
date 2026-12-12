// Mốc Video, tab Web: ẩn quảng cáo nổi và lớp phủ bắt cú chạm. Chạy nhiều lần vẫn chỉ cài một lần cho mỗi trang.
(function () {
  if (window.__mocOv) return;
  window.__mocOv = 1;
  try {
    var SAFE_FRAME = /recaptcha|hcaptcha|challenges\.cloudflare|turnstile|accounts\.google|facebook\.com\/(plugins|login|dialog)|disqus|youtube(-nocookie)?\.com|vimeo\.com|stripe|paypal|maps\.google|google\.com\/maps/i;
    var SLD = { com: 1, net: 1, org: 1, gov: 1, edu: 1, co: 1, ac: 1, or: 1, ne: 1 };

    function site(h) {
      h = (h || '').toLowerCase();
      var p = h.split('.');
      if (p.length <= 2 || /^[\d.]+$/.test(h)) return h;
      var n = (p[p.length - 1].length === 2 && SLD[p[p.length - 2]]) ? 3 : 2;
      return p.slice(-n).join('.');
    }
    var mine = site(location.hostname);

    function third(url) {
      try {
        var u = new URL(url, location.href);
        if (u.protocol !== 'http:' && u.protocol !== 'https:') return false;
        return site(u.hostname) !== mine;
      } catch (e) { return false; }
    }
    function vw() { return window.innerWidth || document.documentElement.clientWidth || 1; }
    function vh() { return window.innerHeight || document.documentElement.clientHeight || 1; }
    function zOf(cs) { var z = parseInt(cs.zIndex, 10); return isNaN(z) ? 0 : z; }
    function floating(cs) { return cs.position === 'fixed' || cs.position === 'sticky' || cs.position === 'absolute'; }
    function textLen(el) { return (el.textContent || '').replace(/\s+/g, '').length; }

    // Phần tử không có chữ, không ảnh, không nền: chỉ để hứng cú chạm
    function transparent(el, cs) {
      if (parseFloat(cs.opacity) < 0.08) return true;
      var bg = cs.backgroundColor;
      var noColor = bg === 'transparent' || /rgba\(.*,\s*0\)$/.test(bg);
      if (!noColor || (cs.backgroundImage && cs.backgroundImage !== 'none')) return false;
      if (textLen(el) > 0) return false;
      return !el.querySelector('img,svg,video,canvas,picture,input,button,iframe,select,textarea');
    }

    // Tên lớp/id kiểu giao diện trình phát (điều khiển, thanh tua, nút phát...), không bao giờ là quảng cáo
    var PLAYER_UI = /control|plyr|jw-|jwplayer|vjs-|video-js|artplayer|(^|[\s_-])art-|dplayer|mejs|flowplayer|(^|[\s_-])fp-|shaka|seek|progress|volume|quality|setting|(^|[\s_-])(play|pause)([\s_-]|btn|button|$)/i;
    function nameOf(el) {
      var c = el.className;
      if (c && typeof c !== 'string') c = c.baseVal || '';
      return (el.id || '') + ' ' + (c || '');
    }
    // Phần tử thuộc trình phát video của trang: tên kiểu giao diện trình phát, hoặc nằm trong khung chứa thẻ video
    // (cha, ông, cụ của video). Lớp chạm bật/tắt và thanh điều khiển của trình phát nằm ở đây.
    function inPlayer(el) {
      for (var a = el, i = 0; a && a.nodeType === 1 && i < 6; a = a.parentElement, i++) {
        if (PLAYER_UI.test(nameOf(a))) return true;
      }
      var vids = document.getElementsByTagName('video');
      for (var v = 0; v < vids.length && v < 6; v++) {
        var w = vids[v].parentElement;
        for (var d = 0; d < 3 && w && w !== document.body && w !== document.documentElement; d++, w = w.parentElement) {
          if (w.contains(el)) return true;
        }
      }
      return false;
    }
    // Không có phần tử con nào nhìn thấy được: lớp hứng cú chạm thật sự là phần tử rỗng, còn thanh điều khiển có nút bên trong
    function emptyTree(el) {
      var kids = el.querySelectorAll('*');
      for (var i = 0; i < kids.length && i < 30; i++) {
        var r = kids[i].getBoundingClientRect();
        if (r.width >= 2 && r.height >= 2) return false;
      }
      return true;
    }

    // Trả về lý do cần ẩn, hoặc false
    function judge(el, cs) {
      if (!el || el.nodeType !== 1 || el === document.body || el === document.documentElement) return false;
      if (el.hasAttribute('data-moc-hidden')) return false;
      cs = cs || getComputedStyle(el);
      if (cs.display === 'none' || cs.visibility === 'hidden') return false;
      if (!floating(cs)) return false;
      var r = el.getBoundingClientRect();
      if (r.width < 1 || r.height < 1) return false;
      var z = zOf(cs);
      var area = (r.width * r.height) / (vw() * vh());
      if (el.querySelector('video,audio')) return false;       // trình phát video của trang
      if (textLen(el) > 1500) return false;                    // vùng nội dung chính

      // Liên kết trong suốt phủ lên trang hay lên trình phát
      if (el.tagName === 'A' && third(el.href) && transparent(el, cs) && area >= 0.08) return 'catcher';
      // Lớp phủ trong suốt che gần cả màn hình để hứng cú chạm đầu tiên
      if (cs.pointerEvents !== 'none' && cs.position !== 'sticky' && area >= 0.35 && z >= 100 && transparent(el, cs)
          && emptyTree(el) && !inPlayer(el)) return 'catcher';

      if (cs.position === 'absolute' && z < 1000) return false;
      if (z < 100 && cs.position !== 'fixed') return false;

      // Khung quảng cáo của bên thứ ba nằm trong phần tử nổi
      var frames = el.querySelectorAll('iframe');
      for (var i = 0; i < frames.length; i++) {
        var s = frames[i].getAttribute('src') || '';
        if (s && third(s) && !SAFE_FRAME.test(s)) return 'iframe';
      }
      // Biểu ngữ nổi chỉ dẫn sang trang khác
      if (z >= 1000 && area < 0.9 && textLen(el) < 120 && el.querySelector('img,iframe,svg')) {
        var as = el.querySelectorAll('a[href]');
        var n3 = 0;
        for (var j = 0; j < as.length; j++) if (third(as[j].href)) n3++;
        if (n3 > 0 && n3 === as.length) return 'banner';
      }
      return false;
    }

    function hide(el, why) {
      try {
        el.style.setProperty('display', 'none', 'important');
        el.setAttribute('data-moc-hidden', why);
      } catch (e) {}
    }

    function scan(root) {
      var list = [];
      if (!root || root.nodeType !== 1) return;
      list.push(root);
      var kids = root.querySelectorAll('*');
      var cap = Math.min(kids.length, 1500);
      for (var i = 0; i < cap; i++) list.push(kids[i]);
      for (var k = 0; k < list.length; k++) {
        var why = judge(list[k]);
        if (why) hide(list[k], why);
      }
    }

    // Quét phần tử mới thêm vào trang (quảng cáo thường hiện trễ)
    var pending = [], timer = null;
    function flush() {
      timer = null;
      var batch = pending; pending = [];
      for (var i = 0; i < batch.length && i < 200; i++) {
        if (document.contains(batch[i])) scan(batch[i]);
      }
    }
    function queue(node) {
      if (!node || node.nodeType !== 1) return;
      pending.push(node);
      if (!timer) timer = setTimeout(flush, 350);
    }
    if (window.MutationObserver) {
      new MutationObserver(function (muts) {
        for (var i = 0; i < muts.length; i++) {
          var m = muts[i];
          if (m.type === 'childList') {
            for (var j = 0; j < m.addedNodes.length; j++) queue(m.addedNodes[j]);
          } else if (m.type === 'attributes') {
            queue(m.target);
          }
        }
      }).observe(document.documentElement, { childList: true, subtree: true, attributes: true, attributeFilter: ['style', 'class'] });
    }

    // Cú chạm đầu tiên vào lớp phủ thì ẩn lớp phủ và nuốt cú chạm, không để trang mở quảng cáo
    function trap(e) {
      try {
        var el = e.target, depth = 0;
        while (el && el.nodeType === 1 && el !== document.body && depth < 8) {
          var why = judge(el);
          if (why) {
            hide(el, why);
            e.preventDefault();
            e.stopPropagation();
            e.stopImmediatePropagation();
            return;
          }
          el = el.parentElement;
          depth++;
        }
      } catch (x) {}
    }
    ['click', 'mousedown', 'mouseup', 'pointerdown', 'pointerup', 'touchstart', 'touchend'].forEach(function (n) {
      document.addEventListener(n, trap, { capture: true, passive: false });
    });

    function first() { if (document.body) scan(document.body); }
    first();
    document.addEventListener('DOMContentLoaded', first);
    window.addEventListener('load', function () { first(); setTimeout(first, 1500); setTimeout(first, 4000); });
  } catch (err) {}
})();
