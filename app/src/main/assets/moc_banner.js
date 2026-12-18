// Mốc Video, trình duyệt: ẩn banner và khung quảng cáo nổi của các trang cá độ/cờ bạc theo ĐÍCH ĐẾN của chúng
// (đường dẫn của link, tên file ảnh, chữ alt, khung nhúng), không phụ thuộc tên miền nơi banner được đặt.
// Đây là một biểu thức hàm nhận danh sách tên thương hiệu; app gọi:  (<nội dung file này>)(["ok9","fly88",...]);
// Gọi nhiều lần (mỗi lần tải trang) vẫn chỉ gài một bộ quan sát, lần sau chỉ cập nhật danh sách rồi quét lại.
function (BRANDS) {
  try {
    if (window.__mocBanner) {
      window.__mocBanner.brands = BRANDS;
      window.__mocBanner.scan();
      return;
    }
    var state = { brands: BRANDS, timer: 0, scan: null };
    window.__mocBanner = state;

    // "Từ" (a-z0-9) thuộc thương hiệu t: bằng t, t + số, hoặc t + "vn". Phải khớp Java: BannerBrands.partMatches.
    function partMatches(part, t) {
      if (part === t) return true;
      if (part.length <= t.length || part.indexOf(t) !== 0) return false;
      var rest = part.substring(t.length);
      return rest === 'vn' || /^[0-9]+$/.test(rest);
    }
    function anyMatch(part) {
      var b = state.brands;
      for (var i = 0; i < b.length; i++) if (partMatches(part, b[i])) return true;
      return false;
    }
    // Đoạn chữ tự do (đường dẫn, tên file, alt). Khớp Java: BannerBrands.textMatches.
    function textHit(text) {
      var parts = String(text || '').toLowerCase().split(/[^a-z0-9]+/);
      for (var i = 0; i < parts.length; i++) if (parts[i] && anyMatch(parts[i])) return true;
      return false;
    }
    // Tên miền: tách nhãn rồi tách theo gạch ngang, bỏ "www." đầu. Khớp Java: BannerBrands.hostMatches.
    function hostHit(host) {
      var h = String(host || '').toLowerCase();
      if (h.indexOf('www.') === 0) h = h.substring(4);
      var labels = h.split('.');
      for (var i = 0; i < labels.length; i++) {
        var parts = labels[i].split('-');
        for (var j = 0; j < parts.length; j++) if (parts[j] && anyMatch(parts[j])) return true;
      }
      return false;
    }
    function urlHit(raw) {
      if (!raw) return false;
      try {
        var u = new URL(raw, location.href);
        if (u.protocol !== 'http:' && u.protocol !== 'https:') return false;
        return hostHit(u.hostname) || textHit(u.pathname + ' ' + u.search);
      } catch (e) {
        return textHit(raw);
      }
    }

    function hasMedia(a) {
      if (a.querySelector('img,picture,video,canvas,svg,iframe')) return true;
      try {
        var bg = getComputedStyle(a).backgroundImage;
        if (bg && bg !== 'none') return true;
        var kids = a.querySelectorAll('*');
        for (var i = 0; i < kids.length && i < 12; i++) {
          bg = getComputedStyle(kids[i]).backgroundImage;
          if (bg && bg !== 'none') return true;
        }
      } catch (e) {}
      return false;
    }
    function isHidden(el) {
      return el.getAttribute('data-moc-banner') === '1';
    }
    function hide(el) {
      el.setAttribute('data-moc-banner', '1');
      el.style.setProperty('display', 'none', 'important');
    }
    function visibleKids(p) {
      var n = 0;
      for (var i = 0; i < p.children.length; i++) {
        var c = p.children[i];
        if (!isHidden(c) && c.tagName !== 'SCRIPT' && c.tagName !== 'STYLE') n++;
      }
      return n;
    }
    function ownText(p) {
      var t = '';
      for (var i = 0; i < p.childNodes.length; i++) if (p.childNodes[i].nodeType === 3) t += p.childNodes[i].nodeValue;
      return t.replace(/\s+/g, '');
    }
    // Khung nổi (fixed/sticky) chỉ chứa banner và nút đóng: ẩn cả khung, không chỉ ảnh bên trong
    function floatingShell(el) {
      var p = el.parentElement;
      var depth = 0;
      while (p && p !== document.body && p !== document.documentElement && depth < 8) {
        var pos = '';
        try { pos = getComputedStyle(p).position; } catch (e) {}
        if (pos === 'fixed' || pos === 'sticky') {
          var others = 0;
          var links = p.querySelectorAll('a[href]');
          for (var i = 0; i < links.length; i++) if (!isHidden(links[i]) && !urlHit(links[i].getAttribute('href'))) others++;
          var text = (p.innerText !== undefined ? p.innerText : p.textContent || '').replace(/\s+/g, '');
          if (others === 0 && text.length <= 30) return p;
          return null;
        }
        p = p.parentElement;
        depth++;
      }
      return null;
    }
    function hideBanner(el) {
      var shell = floatingShell(el);
      var target = shell || el;
      if (!shell) {
        // Leo lên tối đa 3 cấp nếu cấp trên chỉ còn lại mỗi banner này, để không chừa khung trống
        for (var up = 0; up < 3; up++) {
          var p = target.parentElement;
          if (!p || p === document.body || p === document.documentElement) break;
          if (visibleKids(p) !== 1 || ownText(p) !== '') break;
          target = p;
        }
      }
      hide(target);
    }

    function scan() {
      var i, el, list;
      if (!state.brands || !state.brands.length) return;
      list = document.querySelectorAll('a[href]');
      for (i = 0; i < list.length && i < 1500; i++) {
        el = list[i];
        if (isHidden(el) || el.closest('[data-moc-banner="1"]')) continue;
        if (urlHit(el.getAttribute('href')) && hasMedia(el)) hideBanner(el);
      }
      list = document.querySelectorAll('img,video,source');
      for (i = 0; i < list.length && i < 1500; i++) {
        el = list[i];
        if (isHidden(el) || el.closest('[data-moc-banner="1"]')) continue;
        var src = el.currentSrc || el.getAttribute('src') || '';
        var alt = (el.getAttribute('alt') || '') + ' ' + (el.getAttribute('title') || '');
        // Với ảnh: chỉ xét tên file và alt, không xét tên miền nơi ảnh được lưu (CDN dùng chung)
        var file = src.split('?')[0].split('/').pop();
        if (textHit(file) || textHit(alt)) {
          var anchor = el.closest('a');
          hideBanner(anchor && ownText(anchor) === '' ? anchor : el);
        }
      }
      list = document.querySelectorAll('iframe[src]');
      for (i = 0; i < list.length && i < 200; i++) {
        el = list[i];
        if (isHidden(el) || el.closest('[data-moc-banner="1"]')) continue;
        if (urlHit(el.getAttribute('src'))) hideBanner(el);
      }
    }
    state.scan = function () {
      try { scan(); } catch (e) {}
    };
    // Quảng cáo thường hiện muộn hoặc được chèn lại: quét lại khi trang đổi, nhưng không quá dày
    function later() {
      if (state.timer) return;
      state.timer = setTimeout(function () {
        state.timer = 0;
        state.scan();
      }, 500);
    }
    if (window.MutationObserver) {
      new MutationObserver(later).observe(document.documentElement, { childList: true, subtree: true });
    }
    state.scan();
    setTimeout(state.scan, 1500);
    setTimeout(state.scan, 4000);
  } catch (e) {}
}
