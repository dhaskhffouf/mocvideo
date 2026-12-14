package app.mocvideo;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Đọc số tập, mùa, khoảng tập và "tập cuối" từ tiêu đề video. Lớp thuần Java, không phụ thuộc Android.
 *
 * <p>Nhận ra: "Tập 5", "Tập 05", "Ep5", "EP.05", "Episode 5", "E05", "P5", "Pt.5", "Part 5", "Phần 5", "Chương 5",
 * "Chap 5", "Hồi 5", "#5", "(5)", "[5/30]", "Tập 5/30"; khoảng tập "《Tập 1 - 30》"; mùa "Mùa 2 Tập 5",
 * "Season 2 Ep 5", "S2E5", "Phần 2 Tập 5"; tập cuối "Tập cuối", "Phần cuối", "Final Episode", "(End)", "30/30".
 *
 * <p>Số không phải số tập ("19 GIỜ", "9 Nữ Đế", "Top 10", "2024", "4K", "1080p") bị bỏ qua vì không đứng sau từ
 * "tập/ep/phần…" hay trong ngoặc. "cuối tuần", "cuối năm" không bị hiểu là tập cuối.
 *
 * <p>Số mùa chỉ dùng để so sánh khi cả hai tiêu đề đều ghi mùa; một bên không ghi thì chỉ so số tập.
 */
final class EpisodeTitle {

    /** Tiêu đề không có thông tin tập nào. */
    static final EpisodeTitle EMPTY = new EpisodeTitle(0, -1, -1, 0, false, "", "", "");

    static final int MAX_BASE = 45;

    /** Số mùa, 0 nếu tiêu đề không ghi mùa. */
    final int season;
    /** Số tập (đầu khoảng nếu là khoảng tập), -1 nếu tiêu đề không có số tập. */
    final int episode;
    /** Số tập cuối của khoảng "Tập 1 - 30" (= episode nếu chỉ một tập), -1 nếu không có số tập. */
    final int episodeEnd;
    /** Tổng số tập nếu tiêu đề ghi "5/30", 0 nếu không ghi. */
    final int total;
    /** Tiêu đề báo đây là tập cuối ("Tập cuối", "Final", "(End)", "30/30"). */
    final boolean finalEp;
    /** Tên series bỏ số tập, hashtag và phần thừa, tối đa {@link #MAX_BASE} ký tự. */
    final String base;
    /**
     * Tên series dùng làm câu tìm kiếm: như {@link #base} nhưng bỏ từ cuối nếu có thể đã bị cắt dở (tiêu đề kết thúc
     * bằng "…" hoặc tên dài hơn {@link #MAX_BASE} ký tự).
     */
    final String queryBase;
    /** Tiêu đề đã chuẩn hóa, các chỗ ghi số tập/mùa thay bằng dấu cách (giữ nguyên độ dài). */
    final String withoutMarkers;

    private EpisodeTitle(int season, int episode, int episodeEnd, int total, boolean finalEp, String base,
                         String queryBase, String withoutMarkers) {
        this.season = season;
        this.episode = episode;
        this.episodeEnd = episodeEnd;
        this.total = total;
        this.finalEp = finalEp;
        this.base = base;
        this.queryBase = queryBase;
        this.withoutMarkers = withoutMarkers;
    }

    boolean hasEpisode() {
        return episode > 0;
    }

    /** Tiêu đề ghi một khoảng tập ("Tập 1 - 30"). */
    boolean isRange() {
        return episode > 0 && episodeEnd > episode;
    }

    // ==================== SO SÁNH ====================

    /** Hai tiêu đề có thể so số tập thẳng: ít nhất một bên không ghi mùa, hoặc hai bên cùng mùa. */
    boolean sameSeasonAs(EpisodeTitle other) {
        return season <= 0 || other.season <= 0 || season == other.season;
    }

    /**
     * Tiêu đề này đứng SAU tập đang xem {@code cur}. Cả hai ghi mùa khác nhau thì so mùa; ngoài ra so số tập
     * (khoảng tập tính theo tập cuối của khoảng). Tập đang xem không có số thì mọi tập có số đều coi là sau.
     */
    boolean isLaterThan(EpisodeTitle cur) {
        if (episode <= 0) return false;
        if (cur == null || cur.episode <= 0) return true;
        if (!sameSeasonAs(cur)) return season > cur.season;
        return episode > cur.episodeEnd;
    }

    /**
     * Tiêu đề này đúng là tập kế tiếp ngay sau {@code cur} (số tập = tập cuối của cur + 1; hoặc tập 1 của mùa sau
     * khi cur là tập cuối).
     */
    boolean isExactNextOf(EpisodeTitle cur) {
        if (episode <= 0 || cur == null || cur.episode <= 0) return false;
        if (sameSeasonAs(cur)) return episode == cur.episodeEnd + 1;
        return cur.finalEp && season == cur.season + 1 && episode == 1;
    }

    /**
     * Số tập bị thiếu nằm giữa {@code cur} và tiêu đề này (ví dụ cur là tập 5, tiêu đề này là tập 7 thì thiếu 1: tập 6).
     * 0 nếu liền kề hoặc không so được (khác mùa, thiếu số tập).
     */
    int missingAfter(EpisodeTitle cur) {
        if (episode <= 0 || cur == null || cur.episode <= 0 || !sameSeasonAs(cur)) return 0;
        int gap = episode - (cur.episodeEnd + 1);
        return gap > 0 ? gap : 0;
    }

    /** Khóa xếp thứ tự (mùa trước, tập sau). Tiêu đề không có số tập xếp cuối. */
    long orderKey(int defaultSeason) {
        if (episode <= 0) return Long.MAX_VALUE;
        return (season > 0 ? season : Math.max(defaultSeason, 0)) * 100000L + episode;
    }

    // ==================== ĐỌC TIÊU ĐỀ ====================

    private static final int CACHE_MAX = 400;
    private static final Map<String, EpisodeTitle> CACHE = new LinkedHashMap<String, EpisodeTitle>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, EpisodeTitle> eldest) {
            return size() > CACHE_MAX;
        }
    };

    /** Đọc tiêu đề (có nhớ tạm kết quả vì danh sách được so sánh nhiều lần khi sắp xếp). */
    static EpisodeTitle parse(String title) {
        if (title == null || title.length() == 0) return EMPTY;
        synchronized (CACHE) {
            EpisodeTitle hit = CACHE.get(title);
            if (hit != null) return hit;
        }
        EpisodeTitle made = compute(title);
        synchronized (CACHE) {
            CACHE.put(title, made);
        }
        return made;
    }

    /** Số tập của tiêu đề (đầu khoảng tập), -1 nếu không có. */
    static int partOf(String title) {
        return parse(title).episode;
    }

    /** Tên series của tiêu đề, bỏ số tập. */
    static String baseOf(String title) {
        return parse(title).base;
    }

    /** Tiêu đề với các chỗ ghi số tập/mùa thay bằng dấu cách; dùng để lấy từ khóa tên phim. */
    static String removeMarkers(String title) {
        return parse(title).withoutMarkers;
    }

    private static final String LB = "(?<![\\p{L}\\p{N}])";
    private static final String LA = "(?![\\p{L}\\p{N}])";
    /** Dấu mở/đóng ngoặc: dạng viết trong biểu thức chính quy và dạng ký tự thường để tra. */
    private static final String OPEN = "(\\[【《「";
    private static final String CLOSE = ")\\]】》」";
    private static final String OPEN_CHARS = "([【《「";
    private static final String CLOSE_CHARS = ")]】》」";

    private static final Pattern SXE = Pattern.compile(
            LB + "s0*(\\d{1,2})\\s*[-_.]?\\s*e(?:ps|p|pisode)?\\.?\\s*0*(\\d{1,4})" + LA);
    private static final Pattern SEASON = Pattern.compile(
            LB + "(?:mùa|mua|season|quyển|quyen)\\s*[:#.]?\\s*0*(\\d{1,2})(?!\\d)");
    private static final String EP_WORDS = "tập|tap|episode|eps|ep|part|pt|chương|chuong|chapter|chap";
    private static final Pattern EP_WORD = Pattern.compile(
            LB + "(?:" + EP_WORDS + "|hồi|p)\\.?\\s*[:#]?\\s*0*(\\d{1,4})(?!\\d)");
    /** Như {@link #EP_WORD} nhưng thêm "hoi" không dấu: chỉ dùng khi cả tiêu đề không có dấu (tránh nhầm "hỏi 5 câu"). */
    private static final Pattern EP_WORD_PLAIN = Pattern.compile(
            LB + "(?:" + EP_WORDS + "|hồi|hoi|p)\\.?\\s*[:#]?\\s*0*(\\d{1,4})(?!\\d)");
    private static final Pattern EP_TIGHT = Pattern.compile(LB + "e0*(\\d{1,3})" + LA);
    private static final Pattern PHAN = Pattern.compile(LB + "(?:phần|phan)\\s*[:#]?\\s*0*(\\d{1,4})(?!\\d)");
    private static final Pattern SEASON_TIGHT = Pattern.compile(LB + "s0*(\\d{1,2})" + LA);
    private static final Pattern FRAC_BRACKET = Pattern.compile(
            "[" + OPEN + "]\\s*0*(\\d{1,3})\\s*/\\s*0*(\\d{1,3})\\s*[" + CLOSE + "]");
    private static final Pattern FRAC_START = Pattern.compile(
            "^[^\\p{L}\\p{N}]*0*(\\d{1,3})\\s*/\\s*0*(\\d{1,3})" + LA);
    private static final Pattern FRAC_END = Pattern.compile(
            LB + "0*(\\d{1,3})\\s*/\\s*0*(\\d{1,3})[^\\p{L}\\p{N}]*$");
    private static final Pattern HASH_NUM = Pattern.compile("(?<![\\p{L}\\p{N}])#0*(\\d{1,4})" + LA);
    private static final Pattern BRACKET_NUM = Pattern.compile("[" + OPEN + "]\\s*0*(\\d{1,3})\\s*[" + CLOSE + "]");
    private static final Pattern HASH_EP = Pattern.compile(
            "#(?:tập|tap|episode|ep|part|phần|phan|p)0*(\\d{1,4})(?!\\d)");

    private static final Pattern TOTAL = Pattern.compile("\\s*/\\s*0*(\\d{1,4})(?!\\d)");
    private static final Pattern RANGE_TO = Pattern.compile("\\s+(?:đến|den|to)\\s+0*(\\d{1,4})(?!\\d)");
    private static final Pattern RANGE_DASH = Pattern.compile("(\\s*)[-–—~](\\s*)0*(\\d{1,4})(?![\\p{L}\\p{N}])");

    private static final Pattern FINAL_VN = Pattern.compile(
            LB + "(?:tập|phần|chương|hồi)\\s*(?:cuối|chót)" + LA
                    + "(?!\\s+(?:tuần|tháng|năm|kỳ|kì)" + LA + ")");
    /** Không dấu: "tap cuoi" có thể là "tập cười", nên chỉ tin khi cả tiêu đề không có dấu. */
    private static final Pattern FINAL_PLAIN = Pattern.compile(
            LB + "(?:tap|phan|chuong|hoi)\\s*(?:cuoi|chot)" + LA
                    + "(?!\\s+(?:tuan|thang|nam|ky|ki)" + LA + ")");
    private static final Pattern FINAL_EN = Pattern.compile(
            LB + "(?:(?:final|last)\\s*(?:ep|episode|part|chapter|season|tập|tap)"
                    + "|(?:ep|episode|part|chapter|tập|tap)\\s*(?:final|end|last)"
                    + "|(?:series|season)\\s*finale|finale)" + LA);
    private static final Pattern FINAL_BRACKET = Pattern.compile(
            "[" + OPEN + "]\\s*(?:end|the end|hết|hoàn|full end|final|tập cuối)\\s*[" + CLOSE + "]");
    private static final Pattern FINAL_TAIL = Pattern.compile(
            "\\d\\s*[-–—|:]*\\s*(end|hết)\\s*[^\\p{L}\\p{N}]*$");
    private static final Pattern FINAL_TAG = Pattern.compile("#(?:tập|tap)cu[oố]i");

    private static final Pattern HASHTAG = Pattern.compile("#\\S+");
    /** Biểu tượng cảm xúc và ký hiệu hình: bỏ khỏi tên gốc để tên dùng để tìm kiếm sạch. */
    private static final Pattern EMOJI = Pattern.compile("[\\p{So}\\p{Sk}\\u200d\\ufe0f]+");
    private static final Pattern STRIP_TAIL = Pattern.compile(
            "(?i)\\b(full|trọn bộ|thuyết minh|vietsub|lồng tiếng|hd|1080p|720p)\\b.*");

    /** Chỗ ghi một số tập: [start, end) là cả cụm ("Tập 1 - 30"), num là tập đầu, last là tập cuối khoảng. */
    private static final class Hit {
        int start, end, num, last, total;
    }

    private static EpisodeTitle compute(String raw) {
        String s = Normalizer.normalize(FbExtractor.cleanTitle(raw), Normalizer.Form.NFC);
        String lower = lowerEach(s);
        String plain = blankHashtags(lower);
        boolean accents = hasAccents(lower);

        List<int[]> spans = new ArrayList<int[]>();
        int season = 0;
        int total = 0;
        Hit ep = null;

        // 1. S2E5 / S02 E05
        Matcher m = SXE.matcher(plain);
        if (m.find()) {
            int sn = toInt(m.group(1));
            int en = toInt(m.group(2));
            if (sn > 0 && en > 0) {
                season = sn;
                ep = extend(plain, m.start(), m.end(), en);
                spans.add(new int[]{ep.start, ep.end});
            }
        }

        // 2. Mùa/Season N
        if (season <= 0) {
            Matcher ms = SEASON.matcher(plain);
            while (ms.find()) {
                int sn = toInt(ms.group(1));
                if (sn > 0) {
                    season = sn;
                    spans.add(new int[]{ms.start(), ms.end()});
                    break;
                }
            }
        }

        // 3. Tập/Ep/Part/P/Chương/Hồi N (cả "Tập 5/30" và "Tập 1 - 30")
        if (ep == null) {
            Matcher me = (accents ? EP_WORD : EP_WORD_PLAIN).matcher(plain);
            while (me.find()) {
                if (overlaps(spans, me.start(), me.end())) continue;
                int en = toInt(me.group(1));
                if (en <= 0) continue;
                ep = extend(plain, me.start(), me.end(), en);
                spans.add(new int[]{ep.start, ep.end});
                break;
            }
        }
        if (ep == null) {
            Matcher mt = EP_TIGHT.matcher(plain);
            while (mt.find()) {
                if (overlaps(spans, mt.start(), mt.end())) continue;
                int en = toInt(mt.group(1));
                if (en <= 0) continue;
                ep = extend(plain, mt.start(), mt.end(), en);
                spans.add(new int[]{ep.start, ep.end});
                break;
            }
        }

        // 4. "Phần N": đứng trước "Tập M" thì là mùa; không có từ tập nào khác thì là số tập (cách cũ)
        Matcher mp = PHAN.matcher(plain);
        while (mp.find()) {
            if (overlaps(spans, mp.start(), mp.end())) continue;
            int pn = toInt(mp.group(1));
            if (pn <= 0) continue;
            if (ep != null) {
                if (season <= 0 && mp.start() < ep.start) {
                    season = pn;
                    spans.add(new int[]{mp.start(), mp.end()});
                }
            } else {
                ep = extend(plain, mp.start(), mp.end(), pn);
                spans.add(new int[]{ep.start, ep.end});
            }
            break;
        }

        // 5. Không có từ "tập": thử [5/30], 5/30 ở đầu hoặc cuối, #5, (5), #tap5
        if (ep == null) {
            Matcher mf = FRAC_BRACKET.matcher(plain);
            while (mf.find()) {
                int a = toInt(mf.group(1));
                int b = toInt(mf.group(2));
                if (a > 0 && b >= 3 && a <= b) {
                    ep = new Hit();
                    ep.start = mf.start();
                    ep.end = mf.end();
                    ep.num = a;
                    ep.last = a;
                    ep.total = b;
                    spans.add(new int[]{ep.start, ep.end});
                    break;
                }
            }
        }
        if (ep == null) ep = bareFraction(FRAC_START, plain, spans);
        if (ep == null) ep = bareFraction(FRAC_END, plain, spans);
        if (ep == null) {
            Matcher mh = HASH_NUM.matcher(lower);
            if (mh.find()) {
                int en = toInt(mh.group(1));
                if (en > 0) {
                    ep = new Hit();
                    ep.start = mh.start();
                    ep.end = mh.end();
                    ep.num = en;
                    ep.last = en;
                    spans.add(new int[]{ep.start, ep.end});
                }
            }
        }
        if (ep == null) {
            Matcher mb = BRACKET_NUM.matcher(plain);
            if (mb.find()) {
                int en = toInt(mb.group(1));
                if (en > 0) {
                    ep = new Hit();
                    ep.start = mb.start();
                    ep.end = mb.end();
                    ep.num = en;
                    ep.last = en;
                    spans.add(new int[]{ep.start, ep.end});
                }
            }
        }
        if (ep == null) {
            Matcher mg = HASH_EP.matcher(lower);
            if (mg.find()) {
                int en = toInt(mg.group(1));
                if (en > 0) {
                    ep = new Hit();
                    ep.num = en;
                    ep.last = en;
                    ep.start = -1; // hashtag đã bị bỏ khi lấy tên gốc nên không cần cắt
                }
            }
        }

        // 6. "S2" đứng riêng cạnh số tập
        if (ep != null && season <= 0) {
            Matcher mt = SEASON_TIGHT.matcher(plain);
            while (mt.find()) {
                if (overlaps(spans, mt.start(), mt.end())) continue;
                int sn = toInt(mt.group(1));
                if (sn > 0) {
                    season = sn;
                    spans.add(new int[]{mt.start(), mt.end()});
                    break;
                }
            }
        }

        // 7. Tập cuối
        boolean fin = finalMarker(lower, plain, accents, spans);
        int episode = ep == null ? -1 : ep.num;
        int episodeEnd = ep == null ? -1 : Math.max(ep.num, ep.last);
        if (ep != null) total = ep.total;
        if (ep != null && total >= 2 && episodeEnd == total) fin = true;

        String blanked = blankSpans(s, spans);
        String[] bases = buildBase(s, spans);
        return new EpisodeTitle(season, episode, episodeEnd, total, fin, bases[0], bases[1], blanked);
    }

    /** Sau số tập: "/30" (tổng số tập) hoặc "- 30" (khoảng tập). */
    private static Hit extend(String text, int start, int numEnd, int num) {
        Hit h = new Hit();
        h.start = start;
        h.end = numEnd;
        h.num = num;
        h.last = num;
        int len = text.length();

        Matcher t = TOTAL.matcher(text);
        t.region(numEnd, len);
        if (t.lookingAt()) {
            int tot = toInt(t.group(1));
            if (tot >= 2 && tot >= num) {
                h.total = tot;
                h.end = t.end();
            }
            return h;
        }

        Matcher to = RANGE_TO.matcher(text);
        to.region(numEnd, len);
        if (to.lookingAt()) {
            int last = toInt(to.group(1));
            if (last > num) {
                h.last = last;
                h.end = to.end();
            }
            return h;
        }

        Matcher d = RANGE_DASH.matcher(text);
        d.region(numEnd, len);
        if (d.lookingAt()) {
            int last = toInt(d.group(3));
            if (last > num) {
                boolean tight = d.group(1).length() == 0 && d.group(2).length() == 0;
                int k = d.end();
                while (k < len && Character.isWhitespace(text.charAt(k))) k++;
                boolean clean = k >= len || !Character.isLetterOrDigit(text.charAt(k));
                boolean dateTail = k < len && "-/.".indexOf(text.charAt(k)) >= 0 && k + 1 < len
                        && Character.isDigit(text.charAt(k + 1));
                // "Tập 5 - 9 Nữ Đế…": số sau gạch là chữ của tiêu đề chứ không phải khoảng tập. Chỉ nhận khoảng khi
                // viết liền ("1-30"), hoặc sau số cuối là dấu ngoặc/dấu câu/hết tiêu đề ("《Tập 1 - 30》")
                if ((tight || clean) && !dateTail) {
                    h.last = last;
                    h.end = d.end();
                }
            }
        }
        return h;
    }

    /** "5/30" đứng đầu hoặc cuối tiêu đề; tổng phải lớn hơn 12 để không nhầm với ngày/tháng ("14/12"). */
    private static Hit bareFraction(Pattern p, String plain, List<int[]> spans) {
        Matcher m = p.matcher(plain);
        if (!m.find()) return null;
        int a = toInt(m.group(1));
        int b = toInt(m.group(2));
        if (a <= 0 || b <= 12 || a > b) return null;
        Hit h = new Hit();
        h.start = m.start(1);
        h.end = m.end(2);
        h.num = a;
        h.last = a;
        h.total = b;
        spans.add(new int[]{h.start, h.end});
        return h;
    }

    private static boolean finalMarker(String lower, String plain, boolean accents, List<int[]> spans) {
        boolean fin = false;
        Matcher m = FINAL_VN.matcher(plain);
        if (m.find()) {
            spans.add(new int[]{m.start(), m.end()});
            fin = true;
        }
        if (!accents) {
            m = FINAL_PLAIN.matcher(plain);
            if (m.find()) {
                spans.add(new int[]{m.start(), m.end()});
                fin = true;
            }
        }
        m = FINAL_EN.matcher(plain);
        if (m.find()) {
            spans.add(new int[]{m.start(), m.end()});
            fin = true;
        }
        m = FINAL_BRACKET.matcher(plain);
        if (m.find()) {
            spans.add(new int[]{m.start(), m.end()});
            fin = true;
        }
        m = FINAL_TAIL.matcher(plain);
        if (m.find()) {
            spans.add(new int[]{m.start(1), m.end(1)});
            fin = true;
        }
        if (FINAL_TAG.matcher(lower).find()) fin = true;
        return fin;
    }

    // ==================== TÊN GỐC ====================

    /** {tên gốc cắt tối đa MAX_BASE ký tự, tên dùng để tìm kiếm (không có từ cuối bị cắt dở)}. */
    private static String[] buildBase(String s, List<int[]> rawSpans) {
        List<int[]> spans = new ArrayList<int[]>();
        for (int[] sp : rawSpans) {
            if (sp[0] < 0) continue;
            spans.add(expandBrackets(s, sp[0], sp[1]));
        }
        Collections.sort(spans, new Comparator<int[]>() {
            @Override
            public int compare(int[] a, int[] b) {
                return a[0] < b[0] ? -1 : (a[0] > b[0] ? 1 : 0);
            }
        });
        // gộp các cụm sát nhau ("Mùa 2 - Tập 5", "《Tập 1 - 30》 [Full]")
        List<int[]> merged = new ArrayList<int[]>();
        for (int[] sp : spans) {
            int[] last = merged.isEmpty() ? null : merged.get(merged.size() - 1);
            if (last != null && sp[0] <= last[1] + separatorGap(s, last[1], sp[0])) {
                last[1] = Math.max(last[1], sp[1]);
            } else {
                merged.add(new int[]{sp[0], sp[1]});
            }
        }
        String kept = blankHashtags(blankSpans(s, merged));
        String rest;
        if (merged.isEmpty()) {
            rest = kept;
        } else {
            int[] first = merged.get(0);
            String before = kept.substring(0, first[0]);
            if (MediaKind.flat(before).trim().length() < 4) {
                // số tập đứng đầu tiêu đề: tên phim là phần sau số tập
                rest = kept.substring(first[1]).replaceFirst("^[\\s:.,\\-–—|)\\]》】»/]+", "");
            } else {
                rest = before;
            }
        }
        rest = STRIP_TAIL.matcher(rest).replaceAll(" ");
        rest = EMOJI.matcher(rest).replaceAll(" ");
        rest = rest.replaceAll("[\\[\\]()【】《》「」|_-]+", " ").replaceAll("\\s+", " ").trim();
        rest = rest.replaceAll("[….]+$", "").trim();
        String capped = rest.length() > MAX_BASE ? rest.substring(0, MAX_BASE).trim() : rest;

        // Tên dùng để tìm: bỏ từ cuối nếu có thể đã bị cắt dở ("…" ở cuối tiêu đề, hoặc tên dài bị cắt ở MAX_BASE)
        String query = capped;
        boolean cutByLength = rest.length() > MAX_BASE && !Character.isWhitespace(rest.charAt(MAX_BASE));
        String trimmed = s.trim();
        boolean cutBySource = (trimmed.endsWith("…") || trimmed.endsWith("...")) && !lastTokenIsHashtag(trimmed);
        if (cutByLength || cutBySource) {
            int sp = query.lastIndexOf(' ');
            if (sp >= 8 && query.substring(0, sp).split("\\s+").length >= 3) query = query.substring(0, sp).trim();
        }
        return new String[]{capped, query};
    }

    private static boolean lastTokenIsHashtag(String trimmed) {
        int sp = trimmed.lastIndexOf(' ');
        return trimmed.substring(sp + 1).startsWith("#");
    }

    /** Dấu cách/dấu câu giữa hai cụm đủ ngắn thì coi như liền nhau (trả độ dài khoảng cách được phép nếu đúng). */
    private static int separatorGap(String s, int from, int to) {
        if (to < from || to - from > 4) return -1;
        for (int i = from; i < to; i++) {
            char c = s.charAt(i);
            if (!(Character.isWhitespace(c) || ":.,-–—|/·•~".indexOf(c) >= 0)) return -1;
        }
        return to - from;
    }

    private static int[] expandBrackets(String s, int start, int end) {
        int a = start;
        while (a > 0 && Character.isWhitespace(s.charAt(a - 1))) a--;
        int b = end;
        while (b < s.length() && Character.isWhitespace(s.charAt(b))) b++;
        if (a > 0 && b < s.length() && OPEN_CHARS.indexOf(s.charAt(a - 1)) >= 0 && CLOSE_CHARS.indexOf(s.charAt(b)) >= 0) {
            return new int[]{a - 1, b + 1};
        }
        return new int[]{start, end};
    }

    // ==================== TIỆN ÍCH ====================

    private static boolean overlaps(List<int[]> spans, int start, int end) {
        for (int[] sp : spans) {
            if (start < sp[1] && sp[0] < end) return true;
        }
        return false;
    }

    private static String lowerEach(String s) {
        char[] c = s.toCharArray();
        for (int i = 0; i < c.length; i++) c[i] = Character.toLowerCase(c[i]);
        return new String(c);
    }

    private static String blankHashtags(String s) {
        Matcher m = HASHTAG.matcher(s);
        char[] c = null;
        while (m.find()) {
            if (c == null) c = s.toCharArray();
            for (int i = m.start(); i < m.end(); i++) c[i] = ' ';
        }
        return c == null ? s : new String(c);
    }

    private static String blankSpans(String s, List<int[]> spans) {
        char[] c = s.toCharArray();
        for (int[] sp : spans) {
            if (sp[0] < 0) continue;
            for (int i = Math.max(sp[0], 0); i < Math.min(sp[1], c.length); i++) c[i] = ' ';
        }
        return new String(c);
    }

    /** Tiêu đề có chữ mang dấu tiếng Việt (ă â ê ô ơ ư đ và dấu thanh). */
    private static boolean hasAccents(String lower) {
        if (lower.indexOf('đ') >= 0) return true;
        return Normalizer.normalize(lower, Normalizer.Form.NFD).replaceAll("[^\\p{M}]", "").length() > 0;
    }

    private static int toInt(String digits) {
        try {
            return Integer.parseInt(digits);
        } catch (Exception e) {
            return -1;
        }
    }
}
