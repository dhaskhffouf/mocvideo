package app.mocvideo;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Bản thử: chỉ ĐỌC dữ liệu video mà trang YouTube đã có sẵn (player response) để xem trang có cho biết trước mốc ngắt
 * quảng cáo không, rồi tóm thành một dòng nhật ký. Không đổi gì trên trang, không đọc cookie, không ghi đường dẫn hay mã:
 * chỉ tên khóa, số mục, tên loại (chữ in hoa kiểu AD_PLACEMENT_KIND_START) và số mili giây.
 */
final class AdProbe {
    private AdProbe() {
    }

    /**
     * Đoạn JavaScript chỉ đọc. Trả về chuỗi JSON: ok (1 có dữ liệu, 0 chưa có, -1 lỗi), src, k, pl, sl, pa, fk, ck, st,
     * cut (số mục đã bị đoạn cắt mốc quảng cáo xóa, -1 nếu đoạn cắt chưa nạp), ps (playabilityStatus.status),
     * cues (các mốc bắt đầu quảng cáo đã bị cắt của đúng video này, tính bằng mili giây; chỉ là số).
     */
    static final String JS = "(function(){"
            + "try {"
            + "  var cut = (typeof window.__mocCut === 'number') ? window.__mocCut : -1;"
            + "  var p = document.getElementById('movie_player');"
            + "  var pr = null, src = '';"
            + "  if (p && typeof p.getPlayerResponse === 'function') { try { pr = p.getPlayerResponse(); src = 'trình phát'; } catch (e) {} }"
            + "  if (!pr && window.ytInitialPlayerResponse) { pr = window.ytInitialPlayerResponse; src = 'trang'; }"
            + "  if (!pr || typeof pr !== 'object') return JSON.stringify({ok:0, cut:cut});"
            + "  function enumOf(v) { return (typeof v === 'string' && /^[A-Z][A-Z0-9_]{0,60}$/.test(v)) ? v : ''; }"
            + "  function numOf(v) { var t = String(v); return /^\\d{1,9}$/.test(t) ? parseInt(t, 10) : -1; }"
            + "  function nameOf(v) { return (typeof v === 'string' && /^[A-Za-z0-9_]{1,50}$/.test(v)) ? v : ''; }"
            + "  function dig(o, path) { for (var i = 0; i < path.length; i++) { if (!o || typeof o !== 'object') return null; o = o[path[i]]; } return o; }"
            + "  function keysOf(o, max) { var r = []; if (o && typeof o === 'object') { for (var z in o) { var n = nameOf(z); if (n) r.push(n); if (r.length >= max) break; } } return r; }"
            + "  var keys = [];"
            + "  for (var k in pr) {"
            + "    if (!/^(ad[A-Z]|ads)|Ads$/.test(k) || !nameOf(k)) continue;"
            + "    var v = pr[k];"
            + "    keys.push([k, Array.isArray(v) ? 'a' + v.length : (typeof v === 'string' ? 's' + v.length : ((v && typeof v === 'object') ? 'o' : typeof v))]);"
            + "  }"
            + "  var pl = [], arr = pr.adPlacements;"
            + "  if (Array.isArray(arr)) { for (var i = 0; i < arr.length && i < 8; i++) {"
            + "    var c = dig(arr[i], ['adPlacementRenderer', 'config', 'adPlacementConfig']);"
            + "    pl.push([enumOf(dig(c, ['kind'])), numOf(dig(c, ['adTimeOffset', 'offsetStartMilliseconds'])), numOf(dig(c, ['adTimeOffset', 'offsetEndMilliseconds']))]);"
            + "  } }"
            + "  var sl = [], slots = pr.adSlots;"
            + "  if (Array.isArray(slots)) { for (var j = 0; j < slots.length && j < 8; j++) {"
            + "    var m = dig(slots[j], ['adSlotRenderer', 'adSlotMetadata']);"
            + "    sl.push([enumOf(dig(m, ['slotType'])), enumOf(dig(m, ['slotPhysicalPosition']))]);"
            + "  } }"
            + "  var pa = [];"
            + "  if (Array.isArray(pr.playerAds)) { for (var q = 0; q < pr.playerAds.length && q < 4; q++) pa.push(keysOf(pr.playerAds[q], 4).join('+')); }"
            + "  var fk = [], ck = [];"
            + "  if (Array.isArray(arr) && arr.length) { fk = keysOf(arr[0], 5); if (fk.length) ck = keysOf(arr[0][fk[0]], 8); }"
            + "  var st = '';"
            + "  try { if (p && typeof p.getAdState === 'function') { var a = String(p.getAdState()); if (/^-?\\d{1,3}$/.test(a)) st = a; } } catch (e) {}"
            + "  var ps = enumOf(dig(pr, ['playabilityStatus', 'status']));"
            + "  var cues = [];"
            + "  try {"
            + "    var vid = dig(pr, ['videoDetails', 'videoId']);"
            + "    var mp = window.__mocCues;"
            + "    var ls = (typeof vid === 'string' && mp) ? mp[vid] : null;"
            + "    if (Array.isArray(ls)) { for (var u = 0; u < ls.length && u < 100; u++) { if (typeof ls[u] === 'number' && ls[u] > 0) cues.push(ls[u]); } }"
            + "  } catch (e) {}"
            + "  return JSON.stringify({ok:1, src:src, k:keys, pl:pl, sl:sl, pa:pa, fk:fk, ck:ck, st:st, cut:cut, ps:ps, cues:cues});"
            + "} catch (e) { return JSON.stringify({ok:-1, e:String(e).replace(/[^A-Za-z0-9 :_.-]/g, '').slice(0, 60)}); }"
            + "})();";

    /** Dòng tối đa bao nhiêu ký tự (cắt bớt phần đuôi nếu dài hơn). */
    static final int MAX_LINE = 900;

    /**
     * Tóm kết quả của {@link #JS} (đúng như WebView trả về, tức là một chuỗi JSON đã được bọc thêm một lớp nháy kép)
     * thành một dòng nhật ký. when là lúc đọc, ví dụ "sau khi trang tải" hay "lúc quảng cáo xuất hiện".
     */
    static String describe(String when, String webViewResult) {
        String head = "Dữ liệu quảng cáo của trang (" + when;
        JSONObject o;
        try {
            if (webViewResult == null || webViewResult.equals("null") || webViewResult.length() < 3) {
                return head + "): không đọc được";
            }
            String raw = new JSONArray("[" + webViewResult + "]").getString(0);
            o = new JSONObject(raw);
        } catch (Exception e) {
            return head + "): không đọc được kết quả";
        }
        int ok = o.optInt("ok", -1);
        if (ok == 0) return head + "): trang chưa có dữ liệu video để đọc" + cutText(o.optInt("cut", -1));
        if (ok != 1) return head + "): lỗi khi đọc " + o.optString("e", "");

        StringBuilder sb = new StringBuilder(head);
        String src = o.optString("src", "");
        if (!src.isEmpty()) sb.append(", nguồn ").append(src);
        sb.append("): ");

        JSONArray keys = o.optJSONArray("k");
        if (keys == null || keys.length() == 0) {
            sb.append("không có khóa nào liên quan quảng cáo");
        } else {
            for (int i = 0; i < keys.length(); i++) {
                JSONArray kv = keys.optJSONArray(i);
                if (kv == null) continue;
                if (i > 0) sb.append(", ");
                sb.append(kv.optString(0)).append(' ').append(kindText(kv.optString(1)));
            }
        }

        sb.append(cutText(o.optInt("cut", -1)));
        sb.append(cuesText(o.optJSONArray("cues")));

        String ps = o.optString("ps", "");
        if (!ps.isEmpty()) sb.append(" | trang báo trạng thái phát: ").append(ps);

        String st = o.optString("st", "");
        if (!st.isEmpty()) sb.append(" | trạng thái quảng cáo của trình phát: ").append(st);

        JSONArray pl = o.optJSONArray("pl");
        if (pl != null && pl.length() > 0) {
            sb.append(" | adPlacements:");
            for (int i = 0; i < pl.length(); i++) {
                JSONArray e = pl.optJSONArray(i);
                if (e == null) continue;
                sb.append(' ');
                String kind = strip(e.optString(0), "AD_PLACEMENT_KIND_");
                sb.append(kind.isEmpty() ? "?" : kind);
                long start = e.optLong(1, -1);
                long end = e.optLong(2, -1);
                if (start >= 0 && end >= 0) sb.append(' ').append(plain(start)).append('–').append(OpenTimer.seconds(end));
                else if (start >= 0) sb.append(" từ ").append(OpenTimer.seconds(start));
                if (i < pl.length() - 1) sb.append(';');
            }
        }

        JSONArray sl = o.optJSONArray("sl");
        if (sl != null && sl.length() > 0) {
            sb.append(" | adSlots:");
            for (int i = 0; i < sl.length(); i++) {
                JSONArray e = sl.optJSONArray(i);
                if (e == null) continue;
                String type = strip(e.optString(0), "SLOT_TYPE_");
                String pos = strip(e.optString(1), "SLOT_PHYSICAL_POSITION_");
                sb.append(' ').append(type.isEmpty() ? "?" : type);
                if (!pos.isEmpty()) sb.append(" (").append(pos).append(')');
                if (i < sl.length() - 1) sb.append(';');
            }
        }

        JSONArray pa = o.optJSONArray("pa");
        if (pa != null && pa.length() > 0) {
            sb.append(" | playerAds:");
            for (int i = 0; i < pa.length(); i++) {
                String names = pa.optString(i);
                sb.append(' ').append(names.isEmpty() ? "?" : names);
                if (i < pa.length() - 1) sb.append(';');
            }
        }

        String fk = join(o.optJSONArray("fk"));
        if (!fk.isEmpty()) {
            sb.append(" | cấu trúc adPlacements[0]: ").append(fk);
            String ck = join(o.optJSONArray("ck"));
            if (!ck.isEmpty()) sb.append(" → ").append(ck);
        }

        if (sb.length() > MAX_LINE) {
            sb.setLength(MAX_LINE);
            sb.append('…');
        }
        return sb.toString();
    }

    private static String cutText(int cut) {
        return cut >= 0 ? " | đoạn cắt mốc quảng cáo: đã bỏ " + cut + " mục" : " | đoạn cắt mốc quảng cáo: chưa nạp";
    }

    /** Tối đa bấy nhiêu mốc được liệt kê (các mốc sau đó chỉ tính vào tổng). */
    static final int MAX_CUES_LISTED = 12;

    /** " | mốc quảng cáo đã cắt: 5:32, 9:28, … (tổng 28)" hoặc rỗng nếu không có mốc nào. */
    private static String cuesText(JSONArray cues) {
        if (cues == null || cues.length() == 0) return "";
        long[] ms = new long[cues.length()];
        int n = 0;
        for (int i = 0; i < ms.length; i++) {
            long v = cues.optLong(i, -1);
            if (v > 0) ms[n++] = v;
        }
        if (n == 0) return "";
        java.util.Arrays.sort(ms, 0, n);
        StringBuilder sb = new StringBuilder(" | mốc quảng cáo đã cắt: ");
        for (int i = 0; i < n && i < MAX_CUES_LISTED; i++) {
            if (i > 0) sb.append(", ");
            sb.append(PlaybackWatch.clock(ms[i]));
        }
        if (n > MAX_CUES_LISTED) sb.append(", …");
        sb.append(" (tổng ").append(n).append(')');
        return sb.toString();
    }

    /** Số giây không kèm chữ "s" (để ghép thành khoảng 332,1–568,1 s). */
    private static String plain(long ms) {
        String t = OpenTimer.seconds(ms);
        return t.endsWith(" s") ? t.substring(0, t.length() - 2) : t;
    }

    private static String kindText(String code) {
        if (code.length() >= 2 && code.charAt(0) == 'a') return code.substring(1) + " mục";
        if (code.length() >= 2 && code.charAt(0) == 's') return "chuỗi " + code.substring(1) + " ký tự";
        if (code.equals("o")) return "đối tượng";
        return code;
    }

    private static String strip(String s, String prefix) {
        return s.startsWith(prefix) ? s.substring(prefix.length()) : s;
    }

    private static String join(JSONArray a) {
        if (a == null || a.length() == 0) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < a.length(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(a.optString(i));
        }
        return sb.toString();
    }
}
