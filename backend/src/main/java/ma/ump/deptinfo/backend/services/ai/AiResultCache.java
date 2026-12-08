package ma.ump.deptinfo.backend.services.ai;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * PGDI2026-105 : petit cache mémoire (LRU + durée de vie) des réponses IA déjà calculées.
 * Un même article résumé par 30 étudiants ne coûte ainsi qu'un seul appel au modèle.
 */
public class AiResultCache<V> {

    private record CacheEntry<V>(V value, Instant expiresAt) {
    }

    private final int maxEntries;
    private final Duration ttl;
    private final Clock clock;
    private final LinkedHashMap<String, CacheEntry<V>> entries;

    public AiResultCache(int maxEntries, Duration ttl, Clock clock) {
        this.maxEntries = Math.max(1, maxEntries);
        this.ttl = ttl;
        this.clock = clock;
        this.entries = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, CacheEntry<V>> eldest) {
                return size() > AiResultCache.this.maxEntries;
            }
        };
    }

    public synchronized Optional<V> get(String key) {
        CacheEntry<V> entry = entries.get(key);
        if (entry == null) return Optional.empty();
        if (!entry.expiresAt().isAfter(clock.instant())) {
            entries.remove(key);
            return Optional.empty();
        }
        return Optional.of(entry.value());
    }

    public synchronized void put(String key, V value) {
        entries.put(key, new CacheEntry<>(value, clock.instant().plus(ttl)));
    }

    public synchronized int size() {
        return entries.size();
    }
}
