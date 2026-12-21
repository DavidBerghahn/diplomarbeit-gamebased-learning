package at.htlleonding.gamebasedlearning.ai;

import java.time.Duration;
import java.util.*;

final class PdfSourceCache {
    private static final int CAPACITY = 64;
    private static final long TTL = Duration.ofMinutes(30).toNanos();

    record Source(String filename, String sha256, Map<Integer,String> pages, List<Integer> skipped, int pageCount) {
        Source(String filename, String sha256, Map<Integer,String> pages, List<Integer> skipped) {
            this(filename, sha256, pages, skipped, pages.size() + skipped.size());
        }
        Source {
            pages = Collections.unmodifiableMap(new LinkedHashMap<>(pages));
            skipped = List.copyOf(skipped);
        }
    }

    private record Entry(UUID owner, Source source, long lastUsed) { }

    private final Map<String,Entry> entries = new LinkedHashMap<>();

    synchronized String put(UUID owner, Source source) {
        purge();
        if (entries.size() == CAPACITY) entries.remove(entries.keySet().iterator().next());
        String id = UUID.randomUUID().toString();
        entries.put(id, new Entry(owner, source, System.nanoTime()));
        return id;
    }

    synchronized String retain(String id, UUID owner, Source source) {
        purge();
        Entry previous = entries.get(id);
        if (previous == null || !previous.owner().equals(owner)) return put(owner, source);
        get(id, owner);
        return id;
    }

    synchronized Source get(String id, UUID owner) {
        Entry entry = lookup(id, owner);
        entries.remove(id);
        entries.put(id, new Entry(owner, entry.source(), System.nanoTime()));
        return entry.source();
    }

    synchronized void delete(String id, UUID owner) {
        lookup(id, owner);
        entries.remove(id);
    }

    private Entry lookup(String id, UUID owner) {
        purge();
        Entry entry = entries.get(id);
        if (entry == null || !entry.owner().equals(owner))
            throw PdfSmart10Service.fail(410, "Die PDF-Quelle ist nicht mehr verfügbar. Bitte das PDF erneut auswählen.");
        return entry;
    }

    synchronized void purge() {
        long now = System.nanoTime();
        entries.values().removeIf(entry -> now - entry.lastUsed() >= TTL);
    }

    synchronized void clear() { entries.clear(); }
}
