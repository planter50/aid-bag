package io.github.planter50.aidbag;

import android.content.res.AssetFileDescriptor;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.kiwix.libzim.Archive;
import org.kiwix.libzim.Entry;
import org.kiwix.libzim.EntryNotFoundException;
import org.kiwix.libzim.Item;
import org.kiwix.libzim.Query;
import org.kiwix.libzim.Search;
import org.kiwix.libzim.SearchIterator;
import org.kiwix.libzim.Searcher;

/** Reads the Wikipedia file where it lies inside the APK, so that it takes up its space only once. */
final class Zim implements Wiki {
    static { System.loadLibrary("c++_shared"); System.loadLibrary("zim"); System.loadLibrary("zim_wrapper"); }
    private final AssetFileDescriptor file; private final Archive archive; private Searcher searcher; private ExecutorService worker = Executors.newSingleThreadExecutor();

    Zim(AssetFileDescriptor file) throws Exception {
        this.file = file; archive = new Archive(file.getParcelFileDescriptor().getFileDescriptor(), file.getStartOffset(), file.getLength()); searcher = new Searcher(archive);
    }
    @Override public Page get(String path) {
        try {
            if (!archive.hasEntryByPath(path)) return null;
            Entry e = archive.getEntryByPath(path); Item i = e.getItem(true); return new Page(i.getData().getData(), i.getMimetype(), i.getPath());
        } catch (EntryNotFoundException e) { return null; }
    }
    /** Searches one after another. A search that gets stuck is left behind, and the next one starts fresh. Then this returns null. */
    @Override public synchronized List<Found> search(String words, int limit) throws Exception {
        final Searcher use = searcher;
        try { return worker.submit(() -> run(use, words, limit)).get(15, TimeUnit.SECONDS); }
        catch (TimeoutException e) { worker.shutdown(); worker = Executors.newSingleThreadExecutor(); searcher = new Searcher(archive); return null; }
    }
    private static List<Found> run(Searcher searcher, String words, int limit) {
        List<Found> out = new ArrayList<>(); Query q = new Query(words); Search s = searcher.search(q); SearchIterator r = s.getResults(0, limit);
        while (r.hasNext()) {
            // The snippet belongs to the current result, so read it before moving on
            String path = r.getPath(), title = r.getTitle(), text = out.size() < 40 ? r.getSnippet() : ""; out.add(new Found(path, title, text)); r.next();
        }
        r.dispose(); s.dispose(); q.dispose(); return out;
    }
}
