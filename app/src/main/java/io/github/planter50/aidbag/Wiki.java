package io.github.planter50.aidbag;

import java.util.List;

/** The Wikipedia file. The app reads it with libzim, and the tests use a small stand-in. */
interface Wiki {
    final class Page { final byte[] data; final String type, path; Page(byte[] data, String type, String path) { this.data = data; this.type = type; this.path = path; } }
    final class Found { final String path, title, snippet; Found(String path, String title, String snippet) { this.path = path; this.title = title; this.snippet = snippet; } }
    /** Follows redirects. Returns null when there is nothing at this path. */
    Page get(String path);
    /** Returns null when the search took too long. */
    List<Found> search(String words, int limit) throws Exception;
}
