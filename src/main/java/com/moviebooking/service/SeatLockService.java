package com.moviebooking.service;

import com.moviebooking.exception.ErrorCode;
import com.moviebooking.exception.SeatNotAvailableException;
import com.moviebooking.model.enums.SeatStatus;
import com.moviebooking.repository.SeatRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Seat locking across two layers:
 *
 * 1. Redis (distributed fast guard) — Lua scripts for atomicity, TTL for auto-expiry
 * 2. DB (durable ACID guard) — atomic UPDATE ... WHERE status = 'AVAILABLE'
 *
 * Callers just call {@link #acquireLocks} / {@link #releaseLocks} without
 * knowing about the dual-layer implementation.
 *
 * <h3>Lock key format</h3>  {@code seat_lock:{eventId}_{seatId}}
 * <h3>Lock value format</h3> {@code userId:bookingId}
 *
 * <h3>Why Lua scripts?</h3>
 * Without Lua, a GET + SET/DELETE has a TOCTOU race. Redis executes Lua atomically.
 *
 * <h3>Crash recovery guarantees</h3>
 * <ul>
 *   <li><b>Redis expired, DB still LOCKED:</b> Handled by lazy cleanup in
 *       {@code BookingService.checkSeatAvailability()} — Redis TTL is the source of truth.</li>
 *   <li><b>Redis locked, DB not locked (crash between step 1 and step 2 of acquireLocks):</b>
 *       Self-healing — Redis TTL auto-expires the orphaned lock. The INITIATED booking record
 *       is cleaned up by the scheduled orphan sweep in {@code BookingService.expireBookings()}.</li>
 * </ul>
 */
@Service
@Slf4j
public class SeatLockService implements ISeatLockService {

    private final StringRedisTemplate redisTemplate;
    private final SeatRepository seatRepository;
    private final DefaultRedisScript<Long> lockScript;
    private final DefaultRedisScript<Long> releaseScript;

    private static final String LOCK_KEY_PREFIX = "seat_lock:";
    private static final String VALUE_SEPARATOR = ":";

    // ── Lua: Atomic lock acquisition ──
    private static final String LOCK_LUA = """
            local key = KEYS[1]
            local newValue = ARGV[1]
            local userId = ARGV[2]
            local ttl = tonumber(ARGV[3])
            
            local existing = redis.call('GET', key)
            if not existing then
                redis.call('SET', key, newValue, 'EX', ttl)
                return 1
            end
            
            local sep = string.find(existing, ':', 1, true)
            local existingUserId = sep and string.sub(existing, 1, sep - 1) or nil
            
            if existingUserId == userId then
                redis.call('SET', key, newValue, 'EX', ttl)
                return 1
            end
            
            return 0
            """;

    // ── Lua: Atomic lock release ──
    private static final String RELEASE_LUA = """
            local key = KEYS[1]
            local bookingId = ARGV[1]
            
            local existing = redis.call('GET', key)
            if not existing then
                return 0
            end
            
            local sep = string.find(existing, ':', 1, true)
            local existingBookingId = sep and string.sub(existing, sep + 1) or existing
            
            if existingBookingId == bookingId then
                redis.call('DEL', key)
                return 1
            end
            
            return 0
            """;

    public SeatLockService(StringRedisTemplate redisTemplate, SeatRepository seatRepository) {
        this.redisTemplate = redisTemplate;
        this.seatRepository = seatRepository;
        this.lockScript = new DefaultRedisScript<>(LOCK_LUA, Long.class);
        this.releaseScript = new DefaultRedisScript<>(RELEASE_LUA, Long.class);
    }

    // =========================================================================
    // PUBLIC API
    // =========================================================================

    @Override
    public int acquireLocks(String eventId, List<String> seatIds, String bookingId,
                            String userId, int lockDurationSec) {
        // Step 1: Redis lock (atomic Lua — overwrites if same user)
        boolean redisLocked = redisLockSeats(eventId, seatIds, bookingId, userId, lockDurationSec);
        if (!redisLocked) {
            throw new SeatNotAvailableException(ErrorCode.SEAT_HELD_BY_OTHER_USER);
        }

        // Step 2: DB lock (atomic WHERE status = AVAILABLE)
        int lockedCount = seatRepository.lockSeats(seatIds, SeatStatus.LOCKED, bookingId);
        if (lockedCount != seatIds.size()) {
            // Redis succeeded but DB failed — rollback Redis
            redisReleaseSeats(eventId, seatIds, bookingId);
            seatRepository.releaseLockedSeats(bookingId);
            throw new SeatNotAvailableException(ErrorCode.SEAT_LOCK_PARTIAL);
        }

        log.info("Acquired locks (Redis+DB) for {} seats, booking={}, event={}",
                seatIds.size(), bookingId, eventId);
        return lockedCount;
    }

    @Override
    public int releaseLocks(String eventId, List<String> seatIds, String bookingId) {
        redisReleaseSeats(eventId, seatIds, bookingId);
        int released = seatRepository.releaseLockedSeats(bookingId);
        log.info("Released locks (Redis+DB) for {} seats, booking={}", released, bookingId);
        return released;
    }

    @Override
    public int releaseReservedLocks(String eventId, List<String> seatIds, String bookingId) {
        redisReleaseSeats(eventId, seatIds, bookingId);
        int released = seatRepository.releaseReservedSeats(bookingId);
        log.info("Released reserved locks (Redis+DB) for {} seats, booking={}", released, bookingId);
        return released;
    }

    @Override
    public boolean isSeatLocked(String eventId, String seatId) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(buildLockKey(eventId, seatId)));
    }

    @Override
    public Optional<SeatLockInfo> getLockInfo(String eventId, String seatId) {
        String value = redisTemplate.opsForValue().get(buildLockKey(eventId, seatId));
        if (value == null) {
            return Optional.empty();
        }
        int sep = value.indexOf(VALUE_SEPARATOR);
        if (sep < 0) {
            return Optional.empty();
        }
        return Optional.of(new SeatLockInfo(
                value.substring(0, sep),
                value.substring(sep + 1)
        ));
    }

    // =========================================================================
    // REDIS INTERNALS
    // =========================================================================

    private boolean redisLockSeats(String eventId, List<String> seatIds, String bookingId,
                                   String userId, int lockDurationSec) {
        List<String> acquiredKeys = new ArrayList<>();
        String lockValue = buildLockValue(userId, bookingId);
        String ttlStr = String.valueOf(lockDurationSec);

        try {
            for (String seatId : seatIds) {
                String lockKey = buildLockKey(eventId, seatId);

                Long result = redisTemplate.execute(
                        lockScript,
                        Collections.singletonList(lockKey),
                        lockValue, userId, ttlStr
                );

                if (Long.valueOf(1L).equals(result)) {
                    acquiredKeys.add(lockKey);
                } else {
                    log.warn("Seat {} in event {} is locked by a different user", seatId, eventId);
                    rollbackRedisLocks(acquiredKeys, bookingId);
                    return false;
                }
            }
            return true;
        } catch (Exception e) {
            log.error("Redis lock error for booking {}: {}", bookingId, e.getMessage());
            rollbackRedisLocks(acquiredKeys, bookingId);
            return false;
        }
    }

    private void redisReleaseSeats(String eventId, List<String> seatIds, String bookingId) {
        for (String seatId : seatIds) {
            String lockKey = buildLockKey(eventId, seatId);
            try {
                redisTemplate.execute(releaseScript, Collections.singletonList(lockKey), bookingId);
            } catch (Exception e) {
                log.error("Failed to release Redis lock for seat {} in event {}: {}",
                        seatId, eventId, e.getMessage());
            }
        }
    }

    /**
     * Rollback Redis locks using the ownership-checking Lua release script.
     * MUST use the Lua script (not bare DELETE) to avoid deleting locks
     * that were re-acquired by a different user between our lock and rollback.
     */
    private void rollbackRedisLocks(List<String> acquiredKeys, String bookingId) {
        for (String key : acquiredKeys) {
            try {
                redisTemplate.execute(releaseScript, Collections.singletonList(key), bookingId);
            } catch (Exception ex) {
                log.error("Failed to rollback Redis lock {}: {}", key, ex.getMessage());
            }
        }
    }

    private String buildLockKey(String eventId, String seatId) {
        return LOCK_KEY_PREFIX + eventId + "_" + seatId;
    }

    private String buildLockValue(String userId, String bookingId) {
        return userId + VALUE_SEPARATOR + bookingId;
    }
}
