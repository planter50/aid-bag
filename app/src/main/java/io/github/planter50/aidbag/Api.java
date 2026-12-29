package io.github.planter50.aidbag;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Answers every request that the screens make. Nothing here can reach a network. */
final class Api {
    static final class Reply { final int status; final String type; final byte[] body; Reply(int status, String type, byte[] body) { this.status = status; this.type = type; this.body = body; } }
    interface Source { Index index() throws Exception; Wiki wiki() throws Exception; }

    private final Source source; private final java.util.Random random = new java.util.Random();
    Api(Source source) { this.source = source; }

    static final String POLICY = "default-src 'none'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; font-src 'self' data:; media-src 'self'";
    private static final Pattern SCRIPT = Pattern.compile("<script\\b[^>]*>.*?</script\\s*>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    /** path is '/api/...' or '/wiki/...', decoded. */
    Reply answer(String path, Map<String, String> q) {
        try {
            if (path.startsWith("/wiki/")) return page(path.substring(6));
            switch (path) {
                case "/api/suggest": return json(suggest(or(q.get("q"), ""), 9));
                case "/api/search": return json(search(or(q.get("q"), "")));
                case "/api/topic": return json(topic(num(q.get("t"), 0), num(q.get("from"), 0)));
                case "/api/random": { Index x = source.index(); return json(card(x, x.random(random), null, null)); }
                case "/api/about": return json(about(or(q.get("path"), "")));
                case "/api/info": { Index x = source.index(); Map<String, Object> m = new LinkedHashMap<>(); m.put("articles", x.articles); m.put("names", x.names); return json(m); }
                default: return new Reply(404, "text/plain", new byte[0]);
            }
        } catch (Exception e) {
            Map<String, Object> m = new LinkedHashMap<>(); m.put("error", String.valueOf(e.getMessage())); Reply r = json(m); return new Reply(500, r.type, r.body);
        }
    }

    private Map<String, Object> card(Index x, int a, String name, String snippet) {
        Map<String, Object> m = new LinkedHashMap<>(); String t = x.title(a); m.put("path", x.path(a)); m.put("title", t); m.put("about", x.about(a));
        if (name != null && !Index.norm(name).equals(Index.norm(t))) m.put("also", name);
        if (snippet != null && !snippet.isEmpty()) m.put("snippet", snippet);
        return m;
    }
    private Map<String, Object> about(String path) throws Exception {
        Index x = source.index(); int a = x.find(path); if (a >= 0) return card(x, a, null, null);
        Wiki.Page p = source.wiki().get(path); a = p == null ? -1 : x.find(p.path); if (a >= 0) return card(x, a, null, null);
        Map<String, Object> m = new LinkedHashMap<>(); m.put("path", p == null ? path : p.path); m.put("title", (p == null ? path : p.path).replace('_', ' ')); m.put("missing", p == null); return m;
    }
    private List<Object> suggest(String q, int n) throws Exception {
        Index x = source.index(); List<Object> out = new ArrayList<>(); for (Index.Hit h : x.suggest(q, n)) out.add(card(x, h.article, h.name, null));
        if (out.isEmpty()) for (Index.Hit h : x.close(q, n)) out.add(card(x, h.article, h.name, null));
        return out;
    }

    /** Names first. Then the full text, with the articles that are about these words moved up. */
    private Map<String, Object> search(String q) throws Exception {
        final Index x = source.index(); List<Object> names = new ArrayList<>(), text = new ArrayList<>(); Set<Integer> used = new HashSet<>(); boolean guess = false;
        List<Index.Hit> hits = x.suggest(q, 6); if (hits.isEmpty()) { hits = x.close(q, 5); guess = !hits.isEmpty(); }
        for (Index.Hit h : hits) { names.add(card(x, h.article, h.name, null)); used.add(h.article); }
        String words = guess ? hits.get(0).name : q;
        final List<Wiki.Found> all = Index.norm(words).isEmpty() ? Collections.<Wiki.Found>emptyList() : source.wiki().search(Index.core(words), 80), found = all == null ? Collections.<Wiki.Found>emptyList() : all;
        final int[] art = new int[found.size()]; final double[] s = new double[found.size()]; List<Integer> order = new ArrayList<>();
        for (int i = 0; i < art.length; i++) { art[i] = x.find(found.get(i).path); if (art[i] < 0) continue; order.add(i); s[i] = 60.0 / (1 + i * .12) + x.weight(art[i]) * .55 + x.cover(art[i], words) * .3; }
        Collections.sort(order, (a, b) -> Double.compare(s[b], s[a]));
        for (int i : order) { if (text.size() == 40) break; if (used.add(art[i])) text.add(card(x, art[i], null, clean(found.get(i).snippet))); }
        Map<String, Object> m = new LinkedHashMap<>(); m.put("names", names); m.put("text", text); if (guess) m.put("guess", words); if (all == null) m.put("slow", true); return m;
    }
    private Map<String, Object> topic(int t, int from) throws Exception {
        Index x = source.index(); List<Integer> all = x.topic(t); List<Object> out = new ArrayList<>();
        for (int i = Math.max(0, from); i < Math.min(all.size(), from + 60); i++) out.add(card(x, all.get(i), null, null));
        Map<String, Object> m = new LinkedHashMap<>(); m.put("total", all.size()); m.put("items", out); return m;
    }
    private static String clean(String s) { return s == null ? "" : s.replaceAll("<(?!/?b>)[^>]*>", "").replaceAll("\\[[^\\]]{1,4}\\]", "").replaceAll("\\s+", " ").trim(); }

    private Reply page(String path) throws Exception {
        Wiki.Page p = source.wiki().get(path); if (p == null) return new Reply(404, "text/plain", new byte[0]);
        if (!p.type.startsWith("text/html")) return new Reply(200, p.type, p.data);
        String t = SCRIPT.matcher(new String(p.data, StandardCharsets.UTF_8)).replaceAll("");
        int i = t.indexOf("</head>"); if (i < 0) i = 0;
        // Pages below a folder ask for '../', so the address keeps the article's own path
        t = t.substring(0, i) + "<link rel=\"stylesheet\" href=\"/app/article.css\">" + t.substring(i);
        return new Reply(200, "text/html", t.getBytes(StandardCharsets.UTF_8));
    }

    private static String or(String s, String d) { return s == null ? d : s; }
    private static int num(String s, int d) { try { return Integer.parseInt(s); } catch (Exception e) { return d; } }
    private static Reply json(Object o) { StringBuilder b = new StringBuilder(); put(b, o); return new Reply(200, "application/json", b.toString().getBytes(StandardCharsets.UTF_8)); }
    private static void put(StringBuilder b, Object o) {
        if (o instanceof Map) { b.append('{'); boolean f = true; for (Map.Entry<?, ?> e : ((Map<?, ?>) o).entrySet()) { if (!f) b.append(','); f = false; put(b, e.getKey()); b.append(':'); put(b, e.getValue()); } b.append('}'); }
        else if (o instanceof List) { b.append('['); boolean f = true; for (Object e : (List<?>) o) { if (!f) b.append(','); f = false; put(b, e); } b.append(']'); }
        else if (o instanceof Number || o instanceof Boolean || o == null) b.append(o);
        else { b.append('"'); String s = o.toString(); for (int i = 0; i < s.length(); i++) { char c = s.charAt(i); if (c == '"' || c == '\\') b.append('\\').append(c); else if (c < 32 || c == 0x2028 || c == 0x2029) b.append(String.format("\\u%04x", (int) c)); else b.append(c); } b.append('"'); }
    }
}
