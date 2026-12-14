package app.mocvideo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Gộp các tập của cùng một bộ phim trong thư viện thành nhóm. Hai video cùng nhóm khi tên khớp chắc
 * ({@link SeriesMatch#STRONG}); các video nối với nhau qua chuỗi khớp chắc cũng cùng nhóm, nên kết quả
 * không phụ thuộc thứ tự đầu vào. Lớp thuần Java.
 */
final class LibraryGroups {
    /** Một video trong thư viện; part là số tập đọc từ tên (-1 nếu không có). */
    static final class Video {
        final String id;
        final String title;
        final int position;
        final int duration;
        final long updated;
        final int part;

        Video(String id, String title, int position, int duration, long updated) {
            this.id = id;
            this.title = title == null ? "" : title;
            this.position = position;
            this.duration = duration;
            this.updated = updated;
            this.part = FbExtractor.extractPartNumber(this.title);
        }

        boolean finished() {
            return LibraryFilter.isFinished(position, duration);
        }
    }

    /** Một nhóm: tập có số xếp tăng dần, tập không có số xuống cuối (mới xem trước). */
    static final class Group {
        final List<Video> episodes;
        /** Tập xem gần nhất (updated lớn nhất; bằng nhau thì tập đứng trước trong đầu vào). */
        final Video latest;
        /** Mã ổn định của nhóm: id nhỏ nhất trong nhóm. */
        final String key;

        Group(List<Video> episodes, Video latest, String key) {
            this.episodes = episodes;
            this.latest = latest;
            this.key = key;
        }

        int finishedCount() {
            int n = 0;
            for (Video v : episodes) {
                if (v.finished()) n++;
            }
            return n;
        }

        /** Nhóm thật sự (từ 2 tập); nhóm 1 tập là video lẻ. */
        boolean isSeries() {
            return episodes.size() >= 2;
        }
    }

    private LibraryGroups() {
    }

    /**
     * Chia danh sách thành nhóm. Thứ tự các nhóm theo video xuất hiện đầu tiên của nhóm trong đầu vào
     * (đầu vào xếp xem gần nhất trước thì nhóm cũng vậy).
     */
    static List<Group> build(List<Video> videos) {
        int n = videos.size();
        List<Set<String>> words = new ArrayList<Set<String>>(n);
        for (Video v : videos) words.add(SeriesMatch.keywords(v.title));
        int[] parent = new int[n];
        for (int i = 0; i < n; i++) parent[i] = i;
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                if (SeriesMatch.levelOfKeywords(words.get(i), words.get(j)) == SeriesMatch.STRONG) union(parent, i, j);
            }
        }
        // Gom theo gốc, giữ thứ tự xuất hiện đầu tiên
        List<List<Integer>> members = new ArrayList<List<Integer>>();
        int[] slot = new int[n];
        for (int i = 0; i < n; i++) slot[i] = -1;
        for (int i = 0; i < n; i++) {
            int root = find(parent, i);
            if (slot[root] < 0) {
                slot[root] = members.size();
                members.add(new ArrayList<Integer>());
            }
            members.get(slot[root]).add(i);
        }
        List<Group> out = new ArrayList<Group>();
        for (List<Integer> idx : members) {
            final List<Video> eps = new ArrayList<Video>();
            Video latest = null;
            String key = null;
            for (int i : idx) {
                Video v = videos.get(i);
                eps.add(v);
                if (latest == null || v.updated > latest.updated) latest = v;
                if (key == null || v.id.compareTo(key) < 0) key = v.id;
            }
            Collections.sort(eps, new Comparator<Video>() {
                @Override
                public int compare(Video a, Video b) {
                    boolean an = a.part > 0, bn = b.part > 0;
                    if (an != bn) return an ? -1 : 1; // có số tập trước
                    if (an && a.part != b.part) return a.part < b.part ? -1 : 1;
                    return a.updated == b.updated ? 0 : (a.updated > b.updated ? -1 : 1); // mới xem trước
                }
            });
            out.add(new Group(eps, latest, key));
        }
        return out;
    }

    private static int find(int[] parent, int i) {
        while (parent[i] != i) {
            parent[i] = parent[parent[i]];
            i = parent[i];
        }
        return i;
    }

    private static void union(int[] parent, int a, int b) {
        int ra = find(parent, a), rb = find(parent, b);
        if (ra == rb) return;
        // gốc là phần tử có chỉ số nhỏ hơn để thứ tự nhóm theo video xuất hiện đầu tiên
        if (ra < rb) parent[rb] = ra;
        else parent[ra] = rb;
    }
}
