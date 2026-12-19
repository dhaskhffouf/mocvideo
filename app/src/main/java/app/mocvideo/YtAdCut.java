package app.mocvideo;

/**
 * Bản thử: cắt các mốc quảng cáo khỏi dữ liệu video của trang YouTube TRƯỚC khi trình phát của trang đọc chúng.
 *
 * Log bản 18 cho thấy trang đưa sẵn mọi mốc ngắt quảng cáo trong dữ liệu video (khóa adPlacements, playerAds, adSlots) và
 * quảng cáo luôn hiện đúng đầu mỗi mốc. Bỏ ba khóa này thì trình phát không còn mốc nào để chèn quảng cáo. Đây cũng là
 * cách các bộ chặn quảng cáo phổ biến (kiểu json-prune) đang dùng. Chỉ xóa đúng ba khóa đó, không đụng khóa nào khác.
 *
 * Đoạn JavaScript phải chạy từ đầu trang (addDocumentStartJavaScript), trước khi trang gán ytInitialPlayerResponse. Nó cắt ở
 * ba chỗ: lúc trang gán ytInitialPlayerResponse (qua setter), mọi kết quả JSON.parse và mọi Response.json() (dữ liệu video
 * nạp sau). Số mục đã cắt cộng dồn vào window.__mocCut để log kiểm chứng. Chạy lại nhiều lần cũng chỉ cài một lần.
 *
 * Trước khi xóa, đoạn cắt ghi lại thời điểm bắt đầu của từng mốc (chỉ là số mili giây, theo id video) vào window.__mocCues để
 * log cho biết video có đi qua mốc nào không (xem {@link CueTracker}). Việc ghi này bọc try/catch riêng và đặt trước việc
 * xóa, nên có lỗi cũng không cản việc xóa.
 */
final class YtAdCut {
    private YtAdCut() {
    }

    /** Ba khóa bị cắt. */
    static final String[] KEYS = {"adPlacements", "playerAds", "adSlots"};

    static final String JS = "(function(){"
            + "try {"
            + "  if (window.__mocCutOn) return;"
            + "  window.__mocCutOn = 1;"
            + "  window.__mocCut = 0;"
            + "  window.__mocCues = {};"
            + "  var KEYS = ['adPlacements', 'playerAds', 'adSlots'];"
            + "  function note(o) {"
            + "    try {"
            + "      var vid = o.videoDetails && o.videoDetails.videoId;"
            + "      var ap = o.adPlacements;"
            + "      if (typeof vid !== 'string' || !/^[A-Za-z0-9_-]{6,20}$/.test(vid) || !Array.isArray(ap)) return;"
            + "      var map = window.__mocCues;"
            + "      var n = 0; for (var q in map) n++;"
            + "      if (!map[vid] && n >= 20) return;"
            + "      var list = map[vid] || (map[vid] = []);"
            + "      for (var i = 0; i < ap.length && i < 100; i++) {"
            + "        var c = ap[i] && ap[i].adPlacementRenderer && ap[i].adPlacementRenderer.config && ap[i].adPlacementRenderer.config.adPlacementConfig;"
            + "        var t = c && c.adTimeOffset && c.adTimeOffset.offsetStartMilliseconds;"
            + "        var ms = /^\\d{1,9}$/.test(String(t)) ? parseInt(t, 10) : -1;"
            + "        if (ms > 0 && list.indexOf(ms) < 0 && list.length < 100) list.push(ms);"
            + "      }"
            + "    } catch (e) {}"
            + "  }"
            + "  function prune(o) {"
            + "    if (!o || typeof o !== 'object' || Array.isArray(o)) return o;"
            + "    note(o);"
            + "    for (var i = 0; i < KEYS.length; i++) {"
            + "      var k = KEYS[i];"
            + "      if (Object.prototype.hasOwnProperty.call(o, k)) {"
            + "        var v = o[k];"
            + "        window.__mocCut += Array.isArray(v) ? v.length : 1;"
            + "        try { delete o[k]; } catch (e) { try { o[k] = Array.isArray(v) ? [] : null; } catch (e2) {} }"
            + "      }"
            + "    }"
            + "    return o;"
            + "  }"
            + "  function fix(r) {"
            + "    try {"
            + "      if (r && typeof r === 'object') {"
            + "        if (Array.isArray(r)) {"
            + "          for (var j = 0; j < r.length && j < 20; j++) { prune(r[j]); if (r[j] && typeof r[j] === 'object') prune(r[j].playerResponse); }"
            + "        } else {"
            + "          prune(r);"
            + "          prune(r.playerResponse);"
            + "        }"
            + "      }"
            + "    } catch (e) {}"
            + "    return r;"
            + "  }"
            + "  try {"
            + "    var had = Object.getOwnPropertyDescriptor(window, 'ytInitialPlayerResponse');"
            + "    var holder = (had && 'value' in had) ? had.value : undefined;"
            + "    Object.defineProperty(window, 'ytInitialPlayerResponse', {"
            + "      configurable: true, enumerable: true,"
            + "      get: function () { return holder; },"
            + "      set: function (v) { holder = fix(v); }"
            + "    });"
            + "    if (holder) fix(holder);"
            + "  } catch (e) {}"
            + "  try {"
            + "    var nativeParse = JSON.parse;"
            + "    JSON.parse = function () { return fix(nativeParse.apply(this, arguments)); };"
            + "  } catch (e) {}"
            + "  try {"
            + "    if (window.Response && Response.prototype && typeof Response.prototype.json === 'function') {"
            + "      var nativeJson = Response.prototype.json;"
            + "      Response.prototype.json = function () { return nativeJson.apply(this, arguments).then(fix); };"
            + "    }"
            + "  } catch (e) {}"
            + "} catch (e) {}"
            + "})();";
}
