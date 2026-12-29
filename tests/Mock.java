package io.github.planter50.aidbag;

import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Runs the real Api and Index on a computer, with a folder of sample articles in place of the Wikipedia file. usage: Mock <assets> <index.bin> <samples> <port> */
public final class Mock {
    public static void main(String[] a) throws Exception {
        final Path assets = Paths.get(a[0]), files = Paths.get(a[2], "f"); final Map<String, String[]> man = new HashMap<>();
        for (String l : Files.readAllLines(Paths.get(a[2], "man.tsv"))) { String[] f = l.split("\t"); man.put(f[0], f); }
        final Index index; try (InputStream in = new BufferedInputStream(new FileInputStream(a[1]))) { index = new Index(in); }
        final Wiki wiki = new Wiki() {
            public Page get(String p) { String[] f = man.get(p); if (f == null) return null; try { return new Page(Files.readAllBytes(files.resolve(f[1])), f[2], f[3]); } catch (IOException e) { return null; } }
            public List<Found> search(String w, int n) { List<Found> r = new ArrayList<>(); for (String[] f : man.values()) if (f[2].equals("text/html")) r.add(new Found(f[3], f[3], "Sample text about <b>" + w.replace("<", "") + "</b> in this article")); return r; }
        };
        final Api api = new Api(new Api.Source() { public Index index() { return index; } public Wiki wiki() { return wiki; } });
        HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", Integer.parseInt(a[3])), 0); s.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(8));
        s.createContext("/", x -> {
            String p = x.getRequestURI().getPath(); int status = 200; String type; byte[] body;
            if (p.startsWith("/app/")) { Path f = assets.resolve(p.substring(1)).normalize(); if (!f.startsWith(assets) || !Files.isRegularFile(f)) { status = 404; body = new byte[0]; type = "text/plain"; } else { body = Files.readAllBytes(f); type = p.endsWith(".js") ? "text/javascript" : p.endsWith(".css") ? "text/css" : p.endsWith(".json") ? "application/json" : p.endsWith(".html") ? "text/html" : "font/woff2"; } }
            else { Map<String, String> q = new HashMap<>(); String r = x.getRequestURI().getRawQuery(); if (r != null) for (String kv : r.split("&")) { int i = kv.indexOf('='); if (i > 0) q.put(URLDecoder.decode(kv.substring(0, i), "UTF-8"), URLDecoder.decode(kv.substring(i + 1), "UTF-8")); } Api.Reply y = api.answer(p, q); status = y.status; type = y.type; body = y.body; if (p.startsWith("/wiki/") && type.startsWith("text/html")) x.getResponseHeaders().set("Content-Security-Policy", Api.POLICY); }
            x.getResponseHeaders().set("Content-Type", type + (type.startsWith("text/") ? ";charset=utf-8" : "")); x.sendResponseHeaders(status, body.length == 0 ? -1 : body.length); if (body.length > 0) x.getResponseBody().write(body); x.close();
        });
        s.start(); System.out.println("ready on " + a[3]);
    }
}
