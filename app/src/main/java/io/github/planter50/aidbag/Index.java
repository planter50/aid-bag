package io.github.planter50.aidbag;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Every article title and every other name that leads to it, held in memory for instant search. */
final class Index {
    static final class Hit {
        final int article; final String name; final int score;
        Hit(int article, String name, int score) { this.article = article; this.name = name; this.score = score; }
    }
    private static final class Blob {
        final int[] off; final byte[] b;
        Blob(DataInputStream in, int n) throws IOException { off = ints(in, n + 1); b = new byte[in.readInt()]; in.readFully(b); }
        String get(int i) { return new String(b, off[i], off[i + 1] - off[i], StandardCharsets.UTF_8); }
    }
    private static int[] ints(DataInputStream in, int n) throws IOException {
        byte[] raw = new byte[n * 4]; in.readFully(raw); int[] r = new int[n]; java.nio.ByteBuffer.wrap(raw).asIntBuffer().get(r); return r;
    }

    final int articles, names;
    private final Blob paths, about, norm, shown;
    private final byte[] weight; private final long[] topics; private final int[] target;
    private final Map<String, Integer> byPath = new HashMap<>();
    private static final List<String> SMALL = Arrays.asList("a", "an", "and", "the", "of", "in", "on", "to", "for", "with", "from", "by", "at", "is", "are", "my", "how", "what", "when", "do", "does", "i", "you", "treat", "treating", "treatment", "about", "after", "or");

    Index(InputStream raw) throws IOException {
        DataInputStream in = new DataInputStream(raw);
        if (in.readInt() != 0x41424147) throw new IOException("Not an index");
        articles = in.readInt(); names = in.readInt(); in.readInt();
        paths = new Blob(in, articles); about = new Blob(in, articles);
        weight = new byte[articles]; in.readFully(weight); byte[] raw8 = new byte[articles * 8]; in.readFully(raw8); topics = new long[articles]; java.nio.ByteBuffer.wrap(raw8).asLongBuffer().get(topics);
        norm = new Blob(in, names); shown = new Blob(in, names); target = ints(in, names);
        for (int i = 0; i < articles; i++) byPath.put(paths.get(i), i);
    }

    String path(int a) { return paths.get(a); }
    String title(int a) { return shown.get(a); }
    String about(int a) { return about.get(a); }
    int weight(int a) { return weight[a]; }
    int find(String path) { Integer i = byPath.get(path); return i == null ? -1 : i; }

    static String norm(String s) {
        String d = Normalizer.normalize(s, Normalizer.Form.NFKD).toLowerCase(java.util.Locale.ROOT); StringBuilder o = new StringBuilder();
        for (int i = 0; i < d.length(); ) {
            int c = d.codePointAt(i); i += Character.charCount(c); int t = Character.getType(c);
            if (t == Character.NON_SPACING_MARK || t == Character.ENCLOSING_MARK || t == Character.COMBINING_SPACING_MARK || c == '\'' || c == 0x2019) continue;
            if (Character.isLetterOrDigit(c)) o.appendCodePoint(c); else if (o.length() > 0 && o.charAt(o.length() - 1) != ' ') o.append(' ');
        }
        return o.toString().trim();
    }
    private static byte[][] words(String q, boolean drop) {
        List<byte[]> w = new ArrayList<>(); for (String x : q.split(" ")) if (!x.isEmpty() && !(drop && SMALL.contains(x))) w.add(x.getBytes(StandardCharsets.UTF_8)); return w.toArray(new byte[0][]);
    }
    /** Where the word starts in a name, or -1. 'whole' also asks that it ends there. */
    private static int word(byte[] b, int from, int to, byte[] w, boolean whole) {
        outer:
        for (int i = from; i + w.length <= to; i++) {
            if (b[i] != w[0] || (i > from && b[i - 1] != ' ')) continue;
            for (int k = 1; k < w.length; k++) if (b[i + k] != w[k]) continue outer;
            if (!whole || i + w.length == to || b[i + w.length] == ' ') return i - from;
        }
        return -1;
    }

    /** The best articles by name. Each article comes once, with the name that matched best. */
    List<Hit> suggest(String query, int limit) {
        String q = norm(query); if (q.isEmpty()) return Collections.emptyList();
        byte[] all = q.getBytes(StandardCharsets.UTF_8); byte[][] w = words(q, true); if (w.length == 0) w = words(q, false);
        String joined = q.replace(" ", ""); byte[] tight = joined.getBytes(StandardCharsets.UTF_8);
        int[] best = new int[articles], name = new int[articles]; List<Integer> found = new ArrayList<>(); byte[] b = norm.b;
        for (int i = 0; i < names; i++) {
            int f = norm.off[i], t = norm.off[i + 1], len = t - f, s = 0;
            if (starts(b, f, t, all)) s = len == all.length ? 1000 : b[f + all.length] == ' ' ? 640 - Math.min(90, (len - all.length) * 2) : 560 - Math.min(90, (len - all.length) * 3);
            else if (same(b, f, t, tight)) s = 900;
            else {
                int ok = 0, first = 999;
                for (byte[] x : w) { int p = word(b, f, t, x, false); if (p < 0) break; ok++; first = Math.min(first, p); }
                if (ok == w.length) { int used = 0; for (byte[] x : w) used += x.length + 1; s = 430 - Math.min(140, Math.max(0, len - used) * 3) - (first == 0 ? 0 : 30); }
            }
            if (s == 0) continue;
            int a = target[i]; s += weight[a] * 2; if (i >= articles) s -= 12;
            if (best[a] == 0) found.add(a);
            if (s > best[a]) { best[a] = s; name[a] = i; }
        }
        Collections.sort(found, (x, y) -> best[y] != best[x] ? best[y] - best[x] : shown.get(x).compareTo(shown.get(y)));
        List<Hit> out = new ArrayList<>(); for (int a : found) { if (out.size() == limit) break; out.add(new Hit(a, shown.get(name[a]), best[a])); }
        return out;
    }
    private static boolean starts(byte[] b, int f, int t, byte[] w) { if (t - f < w.length) return false; for (int k = 0; k < w.length; k++) if (b[f + k] != w[k]) return false; return true; }
    private static boolean same(byte[] b, int f, int t, byte[] w) { int k = 0; for (int i = f; i < t; i++) { if (b[i] == ' ') continue; if (k == w.length || b[i] != w[k++]) return false; } return k == w.length; }

    /** Names that are only one or two letters away, for typing mistakes. */
    List<Hit> close(String query, int limit) {
        byte[] q = norm(query).getBytes(StandardCharsets.UTF_8); if (q.length < 4) return Collections.emptyList();
        int max = q.length > 7 ? 2 : 1; int[] best = new int[articles], name = new int[articles]; List<Integer> found = new ArrayList<>();
        int[][] row = new int[3][q.length + 1];
        for (int i = 0; i < names; i++) {
            int f = norm.off[i], len = norm.off[i + 1] - f; if (Math.abs(len - q.length) > max) continue;
            int d = distance(norm.b, f, len, q, max, row); if (d > max) continue;
            int a = target[i], s = 500 - d * 150 + weight[a] * 2 + (norm.b[f] == q[0] ? 60 : 0);
            if (best[a] == 0) found.add(a);
            if (s > best[a]) { best[a] = s; name[a] = i; }
        }
        Collections.sort(found, (x, y) -> best[y] - best[x]);
        List<Hit> out = new ArrayList<>(); for (int a : found) { if (out.size() == limit) break; out.add(new Hit(a, shown.get(name[a]), best[a])); }
        return out;
    }
    private static int distance(byte[] b, int f, int len, byte[] q, int max, int[][] r) {
        int[] two = r[0], prev = r[1], cur = r[2]; for (int j = 0; j <= q.length; j++) prev[j] = j;
        for (int i = 1; i <= len; i++) {
            cur[0] = i; int low = i;
            for (int j = 1; j <= q.length; j++) {
                int c = b[f + i - 1] == q[j - 1] ? 0 : 1, v = Math.min(Math.min(prev[j] + 1, cur[j - 1] + 1), prev[j - 1] + c);
                if (i > 1 && j > 1 && b[f + i - 1] == q[j - 2] && b[f + i - 2] == q[j - 1]) v = Math.min(v, two[j - 2] + 1);
                cur[j] = v; low = Math.min(low, v);
            }
            if (low > max) return max + 1;
            int[] t = two; two = prev; prev = cur; cur = t;
        }
        return prev[q.length];
    }

    /** How well an article's name covers the words of a query, from 0 to 100. */
    int cover(int a, String query) {
        byte[][] w = words(norm(query), true); if (w.length == 0) return 0; int ok = 0;
        for (byte[] x : w) if (word(norm.b, norm.off[a], norm.off[a + 1], x, false) >= 0) ok++;
        return 100 * ok / w.length;
    }

    private int rank(int a, int t) { return (int) (topics[a] >> 3 * t & 7); }
    /** A question without its small words: 'how to treat a snake bite' becomes 'snake bite'. */
    static String core(String q) { StringBuilder o = new StringBuilder(); for (String w : norm(q).split(" ")) if (!SMALL.contains(w)) o.append(o.length() > 0 ? " " : "").append(w); return o.length() == 0 ? q : o.toString(); }

    List<Integer> topic(int t) {
        List<Integer> r = new ArrayList<>(); for (int a = 0; a < articles; a++) if (rank(a, t) > 0) r.add(a);
        Collections.sort(r, (x, y) -> rank(x, t) != rank(y, t) ? rank(y, t) - rank(x, t) : weight[y] != weight[x] ? weight[y] - weight[x] : shown.get(x).compareToIgnoreCase(shown.get(y))); return r;
    }
    /** Something worth reading: one of the more important articles. */
    int random(java.util.Random r) { int a = 0; for (int i = 0; i < 400; i++) { a = r.nextInt(articles); if (weight[a] >= 58) break; } return a; }
}
