package com.hms.auth;
import org.springframework.stereotype.Component; import java.time.*; import java.util.concurrent.*;
@Component public class LoginRateLimiter {
    private static final int LIMIT = 5; private static final Duration WINDOW = Duration.ofMinutes(15); private final ConcurrentMap<String, Window> windows = new ConcurrentHashMap<>();
    public boolean allow(String key) { Instant now = Instant.now(); Window window = windows.compute(key, (ignored, existing) -> existing == null || now.isAfter(existing.until) ? new Window(1, now.plus(WINDOW)) : new Window(existing.count + 1, existing.until)); return window.count <= LIMIT; }
    private record Window(int count, Instant until) {}
}
