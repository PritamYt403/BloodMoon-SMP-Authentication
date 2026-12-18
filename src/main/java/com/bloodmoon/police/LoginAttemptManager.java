
package com.bloodmoon.police;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;
import java.util.function.Supplier;

public final class LoginAttemptManager {

    public enum LockoutStatus {
        NOT_LOCKED,
        LOCKED,
        UNAVAILABLE
    }

    public enum FailureStatus {
        ATTEMPT_RECORDED,
        LOCKED,
        UNAVAILABLE
    }

    public record FailureResult(
            FailureStatus status,
            int attemptsRemaining,
            int lockoutSeconds
    ) {
    }

    private final BloodMoonPolice plugin;
    private final DatabaseManager database;

    private static final long ATTEMPT_STATE_TTL_MILLIS =
            24L * 60L * 60L * 1000L;

    private final Map<UUID, Integer> attempts =
            new ConcurrentHashMap<>();

    private final Map<UUID, Long> lastFailureAt =
            new ConcurrentHashMap<>();

    private BukkitTask cleanupTask;

    // Invalidates delayed password results after a successful authentication.
    private final Map<UUID, Long> attemptStateVersions =
            new ConcurrentHashMap<>();

    // Keep state versions only while password checks are in flight.
    private final Map<UUID, Integer> pendingPasswordChecks =
            new ConcurrentHashMap<>();

    private final Map<UUID, Long> lockouts =
            new ConcurrentHashMap<>();

    private final Map<UUID, UUID> activeRequests =
            new ConcurrentHashMap<>();

    private final Map<UUID, Long> connectionGenerations =
            new ConcurrentHashMap<>();

    private final Map<UUID, CompletableFuture<Void>> lockoutQueues =
            new ConcurrentHashMap<>();

    private final AtomicLong generationSequence =
            new AtomicLong();

    private final Object stateLock = new Object();
    private final Object queueLock = new Object();
    private boolean shuttingDown;

    public LoginAttemptManager(
            BloodMoonPolice plugin,
            DatabaseManager database
    ) {
        this.plugin = plugin;
        this.database = database;
    }

    public synchronized void startCleanup() {
        if (cleanupTask != null) {
            return;
        }

        cleanupTask = Bukkit.getScheduler().runTaskTimerAsynchronously(
                plugin,
                this::cleanupExpiredState,
                1200L,
                72000L
        );
    }

    private void cleanupExpiredState() {
        long now = System.currentTimeMillis();
        long cutoff = now - ATTEMPT_STATE_TTL_MILLIS;

        synchronized (stateLock) {
            for (Map.Entry<UUID, Long> entry : lastFailureAt.entrySet()) {
                UUID uuid = entry.getKey();
                long lastFailure = entry.getValue();

                if (lastFailure < cutoff
                        && pendingPasswordChecks.getOrDefault(uuid, 0) == 0
                        && !lockouts.containsKey(uuid)) {

                    lastFailureAt.remove(uuid, lastFailure);
                    attempts.remove(uuid);
                    attemptStateVersions.remove(uuid);
                }
            }

            for (Map.Entry<UUID, Long> entry : lockouts.entrySet()) {
                UUID uuid = entry.getKey();
                long expiry = entry.getValue();

                if (expiry <= now) {
                    lockouts.remove(uuid, expiry);
                    attempts.remove(uuid);
                    lastFailureAt.remove(uuid);

                    if (pendingPasswordChecks.getOrDefault(uuid, 0) == 0) {
                        attemptStateVersions.remove(uuid);
                    }
                }
            }
        }

        try {
            database.deleteExpiredLockouts(now);
        } catch (SQLException exception) {
            plugin.getLogger().warning(
                    "Could not clean expired database lockouts: "
                            + exception.getMessage()
            );
        }
    }

    public long startConnection(UUID uuid) {
        synchronized (stateLock) {
            long generation = generationSequence.incrementAndGet();
            connectionGenerations.put(uuid, generation);
            return generation;
        }
    }

    public void invalidateConnection(UUID uuid) {
        synchronized (stateLock) {
            connectionGenerations.remove(uuid);
        }
    }

    public long getConnectionGeneration(UUID uuid) {
        return connectionGenerations.getOrDefault(uuid, 0L);
    }

    public boolean isCurrentConnection(
            UUID uuid,
            long generation
    ) {
        Long current = connectionGenerations.get(uuid);

        return current != null
                && current.longValue() == generation;
    }

    public long beginPasswordCheck(UUID uuid) {
        synchronized (stateLock) {
            pendingPasswordChecks.merge(uuid, 1, Integer::sum);
            return attemptStateVersions.getOrDefault(uuid, 0L);
        }
    }

    public void finishPasswordCheck(UUID uuid) {
        synchronized (stateLock) {
            Integer pending = pendingPasswordChecks.get(uuid);

            if (pending == null || pending <= 1) {
                pendingPasswordChecks.remove(uuid);
                attemptStateVersions.remove(uuid);
                return;
            }

            pendingPasswordChecks.put(uuid, pending - 1);
        }
    }

    public int getMaximumAttempts() {
        return Math.max(
                1,
                plugin.getConfig().getInt(
                        "auth.max-login-attempts",
                        3
                )
        );
    }

    public int getLockoutSeconds() {
        return Math.max(
                1,
                plugin.getConfig().getInt(
                        "auth.lockout-seconds",
                        120
                )
        );
    }

    public UUID beginAttempt(UUID uuid) {
        UUID requestToken = UUID.randomUUID();

        UUID existing = activeRequests.putIfAbsent(
                uuid,
                requestToken
        );

        return existing == null ? requestToken : null;
    }

    public void endAttempt(
            UUID uuid,
            UUID requestToken
    ) {
        if (requestToken != null) {
            activeRequests.remove(uuid, requestToken);
        }
    }

    private <T> CompletableFuture<T> enqueueLockoutOperation(
            UUID uuid,
            Supplier<T> operation
    ) {
        synchronized (queueLock) {

            if (shuttingDown) {
                return CompletableFuture.failedFuture(
                        new IllegalStateException(
                                "Login attempt manager is shutting down."
                        )
                );
            }

            CompletableFuture<Void> previous =
                    lockoutQueues.getOrDefault(
                            uuid,
                            CompletableFuture.completedFuture(null)
                    );

            CompletableFuture<T> result = previous
                    .handle((ignored, previousError) -> null)
                    .thenApplyAsync(ignored -> {

                        synchronized (stateLock) {
                            return operation.get();
                        }
                    });

            CompletableFuture<Void> tail =
                    result.handle((ignored, error) -> null);

            lockoutQueues.put(uuid, tail);

            tail.whenComplete((ignored, error) -> {
                synchronized (queueLock) {
                    if (lockoutQueues.get(uuid) == tail) {
                        lockoutQueues.remove(uuid);
                    }
                }
            });

            return result;
        }
    }

    public CompletableFuture<LockoutStatus> checkLockoutAsync(
            UUID uuid
    ) {
        return enqueueLockoutOperation(uuid, () -> {

            Long cachedExpiry = lockouts.get(uuid);

            if (cachedExpiry != null) {
                return checkCachedExpiry(uuid, cachedExpiry);
            }

            try {
                var savedExpiry = database.getLockoutExpiry(uuid);

                if (savedExpiry.isEmpty()) {
                    return LockoutStatus.NOT_LOCKED;
                }

                long expiry = savedExpiry.getAsLong();

                if (System.currentTimeMillis() >= expiry) {

                    try {
                        database.deleteLockout(uuid);
                    } catch (SQLException exception) {
                        plugin.getLogger().warning(
                                "Could not delete expired lockout for "
                                        + uuid + ": "
                                        + exception.getMessage()
                        );
                    }

                    attempts.remove(uuid);
                    lastFailureAt.remove(uuid);

                    return LockoutStatus.NOT_LOCKED;
                }

                lockouts.put(uuid, expiry);

                return LockoutStatus.LOCKED;

            } catch (SQLException exception) {

                // Do not permanently cache a transient database failure.
                lockouts.remove(uuid);

                plugin.getLogger().severe(
                        "Could not read authentication lockout for "
                                + uuid + ": "
                                + exception.getMessage()
                );

                return LockoutStatus.UNAVAILABLE;
            }
        });
    }

    private LockoutStatus checkCachedExpiry(
            UUID uuid,
            long expiry
    ) {
        if (expiry == Long.MAX_VALUE) {
            return LockoutStatus.UNAVAILABLE;
        }

        if (System.currentTimeMillis() < expiry) {
            return LockoutStatus.LOCKED;
        }

        try {
            database.deleteLockout(uuid);

        } catch (SQLException exception) {

            plugin.getLogger().warning(
                    "Could not delete expired lockout for "
                            + uuid + ": "
                            + exception.getMessage()
            );
        }

        lockouts.remove(uuid, expiry);
        attempts.remove(uuid);
        lastFailureAt.remove(uuid);

        return LockoutStatus.NOT_LOCKED;
    }

    public CompletableFuture<FailureResult> recordFailureAsync(
            UUID uuid,
            long stateVersion
    ) {
        final int maximum = getMaximumAttempts();
        final int lockoutSeconds = getLockoutSeconds();

        return enqueueLockoutOperation(uuid, () -> {

            // A wrong-password result remains countable after disconnect, but
            // must not override a newer successful login or registration.
            if (attemptStateVersions.getOrDefault(uuid, 0L) != stateVersion) {
                return null;
            }

            int current = attempts.compute(
                    uuid,
                    (key, previous) -> Math.min(
                            maximum,
                            (previous == null ? 0 : previous) + 1
                    )
            );

            lastFailureAt.put(uuid, System.currentTimeMillis());

            if (current < maximum) {
                return new FailureResult(
                        FailureStatus.ATTEMPT_RECORDED,
                        maximum - current,
                        lockoutSeconds
                );
            }

            long expiry = System.currentTimeMillis()
                    + (lockoutSeconds * 1000L);

            try {
                database.saveLockout(uuid, expiry);
                lockouts.put(uuid, expiry);

                return new FailureResult(
                        FailureStatus.LOCKED,
                        0,
                        lockoutSeconds
                );

            } catch (SQLException exception) {

                // Allow a later authentication request to retry the database.
                lockouts.remove(uuid);

                plugin.getLogger().severe(
                        "Could not save authentication lockout for "
                                + uuid + ": "
                                + exception.getMessage()
                );

                return new FailureResult(
                        FailureStatus.UNAVAILABLE,
                        0,
                        lockoutSeconds
                );
            }
        });
    }

    public CompletableFuture<Boolean> resetAsync(
            UUID uuid,
            long generation
    ) {
        synchronized (queueLock) {

            synchronized (stateLock) {

                if (!isCurrentConnection(uuid, generation)) {
                    return CompletableFuture.completedFuture(true);
                }

                // Invalidate only checks that are still in flight.
                // With no pending checks, keeping a version entry would leak
                // one UUID for every successful registration or login.
                if (pendingPasswordChecks.getOrDefault(uuid, 0) > 0) {
                    attemptStateVersions.merge(uuid, 1L, Long::sum);
                } else {
                    attemptStateVersions.remove(uuid);
                }

                attempts.remove(uuid);
                lastFailureAt.remove(uuid);
                lockouts.remove(uuid);
            }

            // Queue database deletion after earlier operations.
            return enqueueLockoutOperation(uuid, () -> {

                try {
                    database.deleteLockout(uuid);
                    return true;

                } catch (SQLException exception) {

                    plugin.getLogger().severe(
                            "Could not clear login lockout from database for "
                                    + uuid + ": "
                                    + exception.getMessage()
                    );

                    return false;
                }
            });
        }
    }

    public void notifyLockedOut(Player player) {

        if (player == null || !player.isOnline()) {
            return;
        }

        UUID uuid = player.getUniqueId();

        long expiry = lockouts.getOrDefault(
                uuid,
                Long.MAX_VALUE
        );

        if (expiry == Long.MAX_VALUE) {
            player.sendMessage(
                    ChatColor.RED
                            + "Authentication is temporarily unavailable."
            );

            player.sendMessage(
                    ChatColor.YELLOW
                            + "Please contact an administrator."
            );

            return;
        }

        long remainingMillis =
                expiry - System.currentTimeMillis();

        long remainingSeconds = Math.max(
                1,
                (remainingMillis + 999) / 1000
        );

        player.sendMessage(
                ChatColor.RED
                        + "Authentication is temporarily locked!"
        );

        player.sendMessage(
                ChatColor.YELLOW
                        + "Try again in "
                        + remainingSeconds
                        + " seconds."
        );
    }

    public void shutdownAndAwait() {
        CompletableFuture<?>[] pending;

        synchronized (queueLock) {
            shuttingDown = true;
            pending = lockoutQueues.values().toArray(
                    CompletableFuture[]::new
            );
        }

        // Do not close the shared SQLite connection until all queued
        // lockout operations have completed.
        CompletableFuture.allOf(pending).join();
        clearAll();
    }

    public void clearAll() {
        synchronized (stateLock) {
            if (cleanupTask != null) {
                cleanupTask.cancel();
                cleanupTask = null;
            }

            attempts.clear();
            lastFailureAt.clear();
            attemptStateVersions.clear();
            pendingPasswordChecks.clear();
            lockouts.clear();
            activeRequests.clear();
            connectionGenerations.clear();
        }
    }
}
