package com.dhruvi.upimesh.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * First line of defence against double settlement when several bridges upload the same packet.
 *
 * <p>{@link ConcurrentHashMap#putIfAbsent} is atomic: if three threads race on the same hash,
 * exactly one gets {@code null} back (and wins); the others see the existing entry.
 *
 * <p>Single-instance only. With several servers this moves to Redis {@code SET key NX EX}
 * (see README roadmap). The DB unique constraint on packetHash remains the final backstop.
 */
@Service
public class IdempotencyService {

    private final ConcurrentHashMap<String, Instant> seen = new ConcurrentHashMap<>();
    private final Duration retention;

    public IdempotencyService(@Value("${upimesh.packet.max-age-hours:24}") long maxAgeHours) {
        // Keep hashes a bit longer than packets stay valid, so a stale replay is never "new".
        this.retention = Duration.ofHours(maxAgeHours + 1);
    }

    /** @return true if this caller is the first to claim the hash */
    public boolean claim(String packetHash) {
        return seen.putIfAbsent(packetHash, Instant.now()) == null;
    }

    /** Undo a claim when processing failed for a transient reason, so a later retry can succeed. */
    public void release(String packetHash) {
        seen.remove(packetHash);
    }

    public int size() {
        return seen.size();
    }

    public void clear() {
        seen.clear();
    }

    @Scheduled(fixedRate = 10 * 60 * 1000)
    public void evictExpired() {
        Instant cutoff = Instant.now().minus(retention);
        seen.entrySet().removeIf(e -> e.getValue().isBefore(cutoff));
    }
}
