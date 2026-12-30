package app.mocvideo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class NewEpisodesTest {
    private static final long NOW = 1_800_000_000_000L;
    private static final long DAY = 24L * 60 * 60 * 1000;
    private static final String S = "Phim Tình Yêu Và Hận Thù";

    private static NewEpisodes.Watched w(String title, long ageDays) {
        return new NewEpisodes.Watched("yt", "id" + title.hashCode(), "https://youtu.be/x", title, NOW - ageDays * DAY);
    }

    private static FbExtractor.RelatedItem item(String id, String title) {
        return new FbExtractor.RelatedItem(id, "https://youtu.be/" + id, title, null, 0, false);
    }

    private static final class Mem implements SeriesMemory.Storage {
        String data;

        public String load() {
            return data;
        }

        public void save(String json) {
            data = json;
        }
    }

    // ---------- lúc nào kiểm tra ----------

    @Test
    public void dueRespectsInterval() {
        assertTrue(NewEpisodes.due(0, NOW));
        assertFalse(NewEpisodes.due(NOW - 3 * 60 * 60 * 1000L, NOW));
        assertTrue(NewEpisodes.due(NOW - 7 * 60 * 60 * 1000L, NOW));
        assertTrue(NewEpisodes.due(NOW + 1000, NOW)); // đồng hồ bị lùi
    }

    // ---------- chọn bộ đang xem dở ----------

    @Test
    public void followedTakesFurthestEpisodePerSeries() {
        List<NewEpisodes.Watched> h = new ArrayList<NewEpisodes.Watched>();
        h.add(w(S + " Tập 3", 1));
        h.add(w(S + " Tập 5", 2));
        h.add(w(S + " Tập 4", 0));
        List<NewEpisodes.Followed> f = NewEpisodes.followed(h, NOW, 5);
        assertEquals(1, f.size());
        assertEquals(5, f.get(0).ep.episode);
        assertEquals(NOW - 0 * DAY, f.get(0).lastWatched); // lần xem gần nhất, không phải của tập xa nhất
    }

    @Test
    public void followedSkipsOldFinalAndUnnumbered() {
        List<NewEpisodes.Watched> h = new ArrayList<NewEpisodes.Watched>();
        h.add(w("Phim Cũ Rích Đã Lâu Tập 3", 45)); // quá 30 ngày
        h.add(w("Phim Đã Hết Rồi Tập Cuối", 1));
        h.add(w("Một video không có số tập gì cả", 1));
        h.add(w(S + " Tập 2", 1));
        List<NewEpisodes.Followed> f = NewEpisodes.followed(h, NOW, 5);
        assertEquals(1, f.size());
        assertEquals(2, f.get(0).ep.episode);
    }

    @Test
    public void followedOrderedByRecencyAndCapped() {
        List<NewEpisodes.Watched> h = new ArrayList<NewEpisodes.Watched>();
        String[] names = {"Alpha Bravo Charlie", "Delta Echo Foxtrot", "Golf Hotel India", "Juliet Kilo Lima",
                "Mike November Oscar", "Papa Quebec Romeo", "Sierra Tango Uniform"};
        for (int i = 0; i < names.length; i++) h.add(w(names[i] + " Tập 2", i + 1));
        List<NewEpisodes.Followed> f = NewEpisodes.followed(h, NOW, 5);
        assertEquals(5, f.size());
        assertTrue(f.get(0).title.startsWith("Alpha")); // xem gần nhất (1 ngày trước) lên đầu
        assertTrue(f.get(4).title.startsWith("Mike"));
    }

    // ---------- có tập mới không ----------

    @Test
    public void evaluateFindsNextEpisodeAndCount() {
        NewEpisodes.Followed f = NewEpisodes.followed(java.util.Collections.singletonList(w(S + " Tập 5", 1)), NOW, 5).get(0);
        List<FbExtractor.RelatedItem> found = new ArrayList<FbExtractor.RelatedItem>();
        found.add(item("a", S + " Tập 7"));
        found.add(item("b", S + " Tập 6"));
        found.add(item("c", S + " Tập 4")); // cũ hơn: bỏ
        found.add(item("d", "Phim Khác Hoàn Toàn Tập 6")); // khác phim: bỏ
        NewEpisodes.Alert a = NewEpisodes.evaluate(f, found, NOW);
        assertNotNull(a);
        assertEquals("b", a.nextId);
        assertEquals(6, a.nextEpisode);
        assertEquals(7, a.latestEpisode);
        assertEquals(2, a.count);
        assertTrue(a.message(), a.message().contains("2 tập mới"));
    }

    @Test
    public void evaluateSingleEpisodeMessage() {
        NewEpisodes.Followed f = NewEpisodes.followed(java.util.Collections.singletonList(w(S + " Tập 5", 1)), NOW, 5).get(0);
        NewEpisodes.Alert a = NewEpisodes.evaluate(f, java.util.Collections.singletonList(item("b", S + " Tập 6")), NOW);
        assertNotNull(a);
        assertTrue(a.message(), a.message().endsWith("có tập 6 mới"));
    }

    @Test
    public void evaluateNullWhenNothingNew() {
        NewEpisodes.Followed f = NewEpisodes.followed(java.util.Collections.singletonList(w(S + " Tập 5", 1)), NOW, 5).get(0);
        List<FbExtractor.RelatedItem> found = new ArrayList<FbExtractor.RelatedItem>();
        found.add(item("c", S + " Tập 5 bản khác"));
        found.add(item("d", S + " Tập 3"));
        assertNull(NewEpisodes.evaluate(f, found, NOW));
        assertNull(NewEpisodes.evaluate(f, new ArrayList<FbExtractor.RelatedItem>(), NOW));
        assertNull(NewEpisodes.evaluate(f, null, NOW));
    }

    // ---------- nhớ thẻ báo ----------

    private NewEpisodes.Followed followed5() {
        return NewEpisodes.followed(java.util.Collections.singletonList(w(S + " Tập 5", 1)), NOW, 5).get(0);
    }

    private NewEpisodes.Alert alert6() {
        return NewEpisodes.evaluate(followed5(), java.util.Collections.singletonList(item("b", S + " Tập 6")), NOW);
    }

    @Test
    public void storeKeepsAlertAcrossInstances() {
        Mem mem = new Mem();
        NewEpisodes.AlertStore s1 = new NewEpisodes.AlertStore(mem);
        NewEpisodes.Followed f = followed5();
        s1.record(f.key, alert6());
        NewEpisodes.AlertStore s2 = new NewEpisodes.AlertStore(mem);
        List<NewEpisodes.Alert> v = s2.visible(java.util.Collections.singletonList(f));
        assertEquals(1, v.size());
        assertEquals("b", v.get(0).nextId);
        assertEquals(6, v.get(0).nextEpisode);
    }

    @Test
    public void alertDisappearsOnceWatched() {
        Mem mem = new Mem();
        NewEpisodes.AlertStore s = new NewEpisodes.AlertStore(mem);
        NewEpisodes.Followed f = followed5();
        s.record(f.key, alert6());
        List<NewEpisodes.Watched> h = new ArrayList<NewEpisodes.Watched>();
        h.add(w(S + " Tập 6", 0));
        NewEpisodes.Followed now = NewEpisodes.followed(h, NOW, 5).get(0);
        assertTrue(s.visible(java.util.Collections.singletonList(now)).isEmpty());
        // và đã bị xóa hẳn, không hiện lại
        assertTrue(new NewEpisodes.AlertStore(mem).visible(java.util.Collections.singletonList(f)).isEmpty());
    }

    @Test
    public void dismissHidesUntilNewerEpisode() {
        Mem mem = new Mem();
        NewEpisodes.AlertStore s = new NewEpisodes.AlertStore(mem);
        NewEpisodes.Followed f = followed5();
        s.record(f.key, alert6());
        s.dismiss(f.key);
        assertTrue(s.visible(java.util.Collections.singletonList(f)).isEmpty());
        // kiểm tra lại, vẫn chỉ tới tập 6: vẫn ẩn
        s.record(f.key, alert6());
        assertTrue(s.visible(java.util.Collections.singletonList(f)).isEmpty());
        // có tập 7: báo lại
        List<FbExtractor.RelatedItem> more = new ArrayList<FbExtractor.RelatedItem>();
        more.add(item("b", S + " Tập 6"));
        more.add(item("c", S + " Tập 7"));
        s.record(f.key, NewEpisodes.evaluate(f, more, NOW));
        assertEquals(1, s.visible(java.util.Collections.singletonList(f)).size());
    }

    @Test
    public void alertDroppedWhenSeriesNotFollowedAnymore() {
        NewEpisodes.AlertStore s = new NewEpisodes.AlertStore(new Mem());
        NewEpisodes.Followed f = followed5();
        s.record(f.key, alert6());
        assertTrue(s.visible(new ArrayList<NewEpisodes.Followed>()).isEmpty());
    }

    @Test
    public void recordNullClearsOldAlert() {
        NewEpisodes.AlertStore s = new NewEpisodes.AlertStore(new Mem());
        NewEpisodes.Followed f = followed5();
        s.record(f.key, alert6());
        s.record(f.key, null);
        assertTrue(s.visible(java.util.Collections.singletonList(f)).isEmpty());
    }

    @Test
    public void corruptStorageIsIgnored() {
        Mem mem = new Mem();
        mem.data = "{không phải json";
        assertTrue(new NewEpisodes.AlertStore(mem).visible(new ArrayList<NewEpisodes.Followed>()).isEmpty());
    }
}
