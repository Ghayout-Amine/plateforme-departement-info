package ma.ump.deptinfo.backend.services.ai;

import ma.ump.deptinfo.backend.exceptions.AiRateLimitException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * PGDI2026-105 : limite le nombre d'appels IA par utilisateur (fenêtre glissante, en mémoire),
 * pour protéger le quota gratuit Groq partagé par tout le département.
 */
@Component
public class AiRateLimiter {

    private final int maxRequests;
    private final Duration window;
    private final Clock clock;
    private final Map<String, Deque<Instant>> calls = new ConcurrentHashMap<>();

    @Autowired
    public AiRateLimiter(@Value("${app.ai.advisor.max-requests:20}") int maxRequests,
                         @Value("${app.ai.advisor.window-minutes:10}") long windowMinutes) {
        this(maxRequests, Duration.ofMinutes(Math.max(1, windowMinutes)), Clock.systemUTC());
    }

    AiRateLimiter(int maxRequests, Duration window, Clock clock) {
        this.maxRequests = Math.max(1, maxRequests);
        this.window = window;
        this.clock = clock;
    }

    public int getMaxRequests() {
        return maxRequests;
    }

    public int getWindowMinutes() {
        return (int) window.toMinutes();
    }

    /** Enregistre un appel pour cet utilisateur ou lève AiRateLimitException si le quota est atteint. */
    public void acquire(String userKey) {
        String key = userKey == null ? "anonyme" : userKey.toLowerCase();
        Instant now = clock.instant();
        Deque<Instant> history = calls.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (history) {
            while (!history.isEmpty() && !history.peekFirst().isAfter(now.minus(window))) {
                history.pollFirst();
            }
            if (history.size() >= maxRequests) {
                long seconds = Math.max(1, Duration.between(now, history.peekFirst().plus(window)).getSeconds());
                long minutes = (seconds + 59) / 60;
                throw new AiRateLimitException("Limite de " + maxRequests + " demandes IA atteinte. Réessayez dans "
                        + minutes + " minute" + (minutes > 1 ? "s" : "") + ".");
            }
            history.addLast(now);
        }
    }
}
