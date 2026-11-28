package com.holidayroster.account.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Supplier;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Database-backed, cross-instance login throttling. Identifiers are HMACed before persistence.
 */
@Service
public class LoginThrottleService {
    private static final String ACCOUNT = "ACCOUNT";
    private static final String IP = "IP";
    private static final int MAX_LOCK_RETRIES = 8;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final Environment environment;
    private final Duration window;
    private final Duration baseDelay;
    private final Duration maxDelay;
    private final Duration accountLock;
    private final Duration ipBlock;
    private final Duration passwordResetWindow;
    private final int accountMaxAttempts;
    private final int ipMaxAttempts;
    private final int accountFailureThreshold;
    private final int passwordResetEmailMaxAttempts;
    private final int passwordResetIpMaxAttempts;

    public LoginThrottleService(JdbcTemplate jdbc, PlatformTransactionManager transactionManager,
            Clock clock, Environment environment) {
        this.jdbc = jdbc;
        this.transactions = new TransactionTemplate(transactionManager);
        this.clock = clock;
        this.environment = environment;
        this.window = Duration.ofSeconds(environment.getProperty(
                "security.login-throttle.window-seconds", Integer.class, 300));
        this.baseDelay = Duration.ofMillis(environment.getProperty(
                "security.login-throttle.base-delay-ms", Integer.class, 250));
        this.maxDelay = Duration.ofMillis(environment.getProperty(
                "security.login-throttle.max-delay-ms", Integer.class, 30_000));
        this.accountLock = Duration.ofSeconds(environment.getProperty(
                "security.login-throttle.account-lock-seconds", Integer.class, 900));
        this.ipBlock = Duration.ofSeconds(environment.getProperty(
                "security.login-throttle.ip-block-seconds", Integer.class, 60));
        this.passwordResetWindow = Duration.ofSeconds(environment.getProperty(
                "security.password-reset-throttle.window-seconds", Integer.class, 900));
        this.accountMaxAttempts = environment.getProperty(
                "security.login-throttle.account-max-attempts", Integer.class, 30);
        this.ipMaxAttempts = environment.getProperty(
                "security.login-throttle.ip-max-attempts", Integer.class, 120);
        this.accountFailureThreshold = environment.getProperty(
                "security.login-throttle.account-failure-threshold", Integer.class, 10);
        this.passwordResetEmailMaxAttempts = environment.getProperty(
                "security.password-reset-throttle.email-max-attempts", Integer.class, 3);
        this.passwordResetIpMaxAttempts = environment.getProperty(
                "security.password-reset-throttle.ip-max-attempts", Integer.class, 20);
        if (window.isNegative() || window.isZero() || baseDelay.isNegative() || maxDelay.isNegative()
                || accountLock.isNegative() || accountLock.isZero() || ipBlock.isNegative()
                || ipBlock.isZero() || accountMaxAttempts < 1 || ipMaxAttempts < 1
                || accountFailureThreshold < 1 || maxDelay.compareTo(baseDelay) < 0
                || passwordResetWindow.isNegative() || passwordResetWindow.isZero()
                || passwordResetEmailMaxAttempts < 1 || passwordResetIpMaxAttempts < 1) {
            throw new IllegalArgumentException("Invalid login-throttle configuration.");
        }
    }

    public PasswordResetDecision passwordResetAttempt(String email, String remoteAddress) {
        return passwordResetAttempt(email, remoteAddress, clock.instant());
    }

    public PasswordResetDecision passwordResetAttempt(String email, String remoteAddress, Instant now) {
        String normalizedEmail = email == null ? "" : email.trim().toLowerCase(java.util.Locale.ROOT);
        String emailKey = keyedHash("password-reset-email:" + normalizedEmail);
        String ipKey = keyedHash("password-reset-ip:" + normalizedIp(remoteAddress));
        return executeWithLockRetry(() -> transactions.execute(status -> {
            Bucket emailBucket = lockBucket("PWDMAIL", emailKey, now, passwordResetWindow);
            Bucket ipBucket = lockBucket("PWDIP", ipKey, now, passwordResetWindow);
            if (ipBucket.attempts() >= passwordResetIpMaxAttempts) {
                return PasswordResetDecision.IP_LIMITED;
            }
            incrementAttempts("PWDIP", ipKey, ipBucket, now);
            if (emailBucket.attempts() >= passwordResetEmailMaxAttempts) {
                return PasswordResetDecision.EMAIL_SUPPRESSED;
            }
            incrementAttempts("PWDMAIL", emailKey, emailBucket, now);
            return PasswordResetDecision.ALLOWED;
        }));
    }

    public void passwordResetCompleted(String email) {
        passwordResetCompleted(email, clock.instant());
    }

    public void passwordResetCompleted(String email, Instant now) {
        String normalizedEmail = email == null ? "" : email.trim().toLowerCase(java.util.Locale.ROOT);
        String emailKey = keyedHash("password-reset-email:" + normalizedEmail);
        executeWithLockRetry(() -> {
            transactions.executeWithoutResult(status -> {
                lockBucket("PWDMAIL", emailKey, now, passwordResetWindow);
                LocalDateTime resetWindowStart = utc(now.minus(passwordResetWindow));
                jdbc.update("""
                        update login_throttle_bucket
                        set window_started_at_utc = ?, attempt_count = 0, failure_count = 0,
                            blocked_until_utc = null, last_failure_at_utc = null, updated_at_utc = ?
                        where bucket_type = 'PWDMAIL' and bucket_key_hash = ?
                        """, resetWindowStart, utc(now), HexFormat.of().parseHex(emailKey));
            });
            return null;
        });
    }

    public void acquire(String identity, String remoteAddress) {
        acquire(identity, remoteAddress, clock.instant());
    }

    public void acquire(String identity, String remoteAddress, Instant now) {
        String accountKey = accountKey(identity);
        String ipKey = keyedHash("ip:" + normalizedIp(remoteAddress));
        Boolean acquired = executeWithLockRetry(() -> transactions.execute(status -> {
            Bucket account = lockBucket(ACCOUNT, accountKey, now);
            Bucket ip = lockBucket(IP, ipKey, now);
            if (isBlocked(account, now) || isBlocked(ip, now)) return false;
            if (account.attempts() >= accountMaxAttempts) {
                block(ACCOUNT, accountKey, now.plus(ipBlock), now);
                return false;
            }
            if (ip.attempts() >= ipMaxAttempts) {
                block(IP, ipKey, now.plus(ipBlock), now);
                return false;
            }
            incrementAttempts(ACCOUNT, accountKey, account, now);
            incrementAttempts(IP, ipKey, ip, now);
            return true;
        }));
        if (!Boolean.TRUE.equals(acquired)) throw new LoginThrottledException();
    }

    public void failed(String identity, String remoteAddress) {
        failed(identity, remoteAddress, clock.instant());
    }

    public void failed(String identity, String remoteAddress, Instant now) {
        String accountKey = accountKey(identity);
        String ipKey = keyedHash("ip:" + normalizedIp(remoteAddress));
        executeWithLockRetry(() -> {
            transactions.executeWithoutResult(status -> {
                Bucket account = lockBucket(ACCOUNT, accountKey, now);
                Bucket ip = lockBucket(IP, ipKey, now);
                int accountFailures = account.failures() + 1;
                int ipFailures = ip.failures() + 1;
                Instant accountBlocked = later(account.blockedUntil(), now.plus(delay(accountFailures)));
                if (accountFailures >= accountFailureThreshold) {
                    accountBlocked = later(accountBlocked, now.plus(accountLock));
                }
                Instant ipBlocked = later(ip.blockedUntil(), now.plus(delay(ipFailures)));
                updateFailure(ACCOUNT, accountKey, accountFailures, accountBlocked, now);
                updateFailure(IP, ipKey, ipFailures, ipBlocked, now);
            });
            return null;
        });
    }

    public void succeeded(String identity, String remoteAddress) {
        succeeded(identity, remoteAddress, clock.instant());
    }

    public void succeeded(String identity, String remoteAddress, Instant now) {
        String accountKey = accountKey(identity);
        executeWithLockRetry(() -> {
            transactions.executeWithoutResult(status -> {
                lockBucket(ACCOUNT, accountKey, now);
                jdbc.update("""
                        update login_throttle_bucket
                        set failure_count = 0, blocked_until_utc = null, last_failure_at_utc = null,
                            updated_at_utc = ?
                        where bucket_type = ? and bucket_key_hash = ?
                        """, utc(now), ACCOUNT, HexFormat.of().parseHex(accountKey));
            });
            return null;
        });
    }

    public void recovered(String identity) {
        recovered(identity, clock.instant());
    }

    public void recovered(String identity, Instant now) {
        String accountKey = accountKey(identity);
        executeWithLockRetry(() -> {
            transactions.executeWithoutResult(status -> {
                lockBucket(ACCOUNT, accountKey, now);
                jdbc.update("""
                        update login_throttle_bucket
                        set failure_count = 0, blocked_until_utc = null, last_failure_at_utc = null,
                            updated_at_utc = ?
                        where bucket_type = ? and bucket_key_hash = ?
                        """, utc(now), ACCOUNT, HexFormat.of().parseHex(accountKey));
            });
            return null;
        });
    }

    private <T> T executeWithLockRetry(Supplier<T> operation) {
        for (int attempt = 0; ; attempt++) {
            try {
                return operation.get();
            } catch (PessimisticLockingFailureException exception) {
                if (attempt >= MAX_LOCK_RETRIES) throw exception;
                long backoffMillis = 5L << attempt;
                long jitterMillis = ThreadLocalRandom.current().nextLong(backoffMillis + 1);
                LockSupport.parkNanos(Duration.ofMillis(backoffMillis + jitterMillis).toNanos());
                if (Thread.currentThread().isInterrupted()) {
                    throw new IllegalStateException("Interrupted while retrying login-throttle persistence.", exception);
                }
            }
        }
    }

    private Bucket lockBucket(String type, String key, Instant now) {
        return lockBucket(type, key, now, window);
    }

    private Bucket lockBucket(String type, String key, Instant now, Duration bucketWindow) {
        byte[] hash = HexFormat.of().parseHex(key);
        LocalDateTime timestamp = utc(now);
        jdbc.update("""
                insert ignore into login_throttle_bucket
                    (bucket_type, bucket_key_hash, window_started_at_utc, attempt_count,
                     failure_count, blocked_until_utc, last_failure_at_utc, updated_at_utc)
                values (?, ?, ?, 0, 0, null, null, ?)
                """, type, hash, timestamp, timestamp);
        Bucket current = jdbc.queryForObject("""
                select window_started_at_utc, attempt_count, failure_count,
                       blocked_until_utc, last_failure_at_utc
                from login_throttle_bucket
                where bucket_type = ? and bucket_key_hash = ?
                for update
                """, (rs, row) -> new Bucket(rs.getTimestamp(1).toLocalDateTime(),
                        rs.getInt(2), rs.getInt(3),
                        rs.getObject(4, LocalDateTime.class) == null ? null
                                : rs.getObject(4, LocalDateTime.class).toInstant(ZoneOffset.UTC),
                        rs.getObject(5, LocalDateTime.class) == null ? null
                                : rs.getObject(5, LocalDateTime.class).toInstant(ZoneOffset.UTC)),
                type, hash);
        if (current == null) throw new IllegalStateException("Login throttle bucket could not be loaded.");
        if (!current.windowStarted().plus(bucketWindow).isAfter(utc(now))) {
            LocalDateTime timestampNow = utc(now);
            jdbc.update("""
                    update login_throttle_bucket
                    set window_started_at_utc = ?, attempt_count = 0, failure_count = 0,
                        blocked_until_utc = null, last_failure_at_utc = null, updated_at_utc = ?
                    where bucket_type = ? and bucket_key_hash = ?
                    """, timestampNow, timestampNow, type, hash);
            return new Bucket(timestampNow, 0, 0, null, null);
        }
        return current;
    }

    private static boolean isBlocked(Bucket bucket, Instant now) {
        return bucket.blockedUntil() != null && bucket.blockedUntil().isAfter(now);
    }

    private void incrementAttempts(String type, String key, Bucket bucket, Instant now) {
        jdbc.update("""
                update login_throttle_bucket
                set attempt_count = ?, updated_at_utc = ?
                where bucket_type = ? and bucket_key_hash = ?
                """, bucket.attempts() + 1, utc(now), type, HexFormat.of().parseHex(key));
    }

    private void updateFailure(String type, String key, int failures, Instant blockedUntil, Instant now) {
        jdbc.update("""
                update login_throttle_bucket
                set failure_count = ?, blocked_until_utc = ?, last_failure_at_utc = ?, updated_at_utc = ?
                where bucket_type = ? and bucket_key_hash = ?
                """, failures, utc(blockedUntil), utc(now), utc(now), type,
                HexFormat.of().parseHex(key));
    }

    private void block(String type, String key, Instant blockedUntil, Instant now) {
        jdbc.update("""
                update login_throttle_bucket set blocked_until_utc = ?, updated_at_utc = ?
                where bucket_type = ? and bucket_key_hash = ?
                """, utc(blockedUntil), utc(now), type, HexFormat.of().parseHex(key));
    }

    private Duration delay(int failures) {
        int exponent = Math.min(failures - 1, 30);
        long multiplier = 1L << exponent;
        long delay;
        try {
            delay = Math.multiplyExact(baseDelay.toMillis(), multiplier);
        } catch (ArithmeticException exception) {
            delay = Long.MAX_VALUE;
        }
        return Duration.ofMillis(Math.min(delay, maxDelay.toMillis()));
    }

    private String accountKey(String identity) {
        if (identity == null || identity.isBlank()) return keyedHash("account:unknown");
        String normalized = identity.trim().toLowerCase(java.util.Locale.ROOT);
        Long accountId = jdbc.query("""
                select id from user_account
                where lower(username) = ? or lower(email) = ?
                order by id limit 1
                """, rs -> rs.next() ? rs.getLong(1) : null, normalized, normalized);
        return keyedHash(accountId == null ? "identity:" + normalized : "account-id:" + accountId);
    }

    private String keyedHash(String value) {
        String secret = environment.getProperty("security.login-throttle.hmac-secret");
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("LOGIN_THROTTLE_HMAC_SECRET must contain at least 32 bytes.");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HMAC-SHA-256 is unavailable.", exception);
        }
    }

    private static String normalizedIp(String address) {
        if (address == null || address.isBlank()) return "unknown";
        return address.trim().toLowerCase(java.util.Locale.ROOT);
    }

    private static Instant later(Instant left, Instant right) {
        return left == null || right.isAfter(left) ? right : left;
    }

    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private record Bucket(LocalDateTime windowStarted, int attempts, int failures,
            Instant blockedUntil, Instant lastFailureAt) { }

    public enum PasswordResetDecision { ALLOWED, EMAIL_SUPPRESSED, IP_LIMITED }

    public static final class PasswordResetRateLimitedException extends RuntimeException {
        private static final long serialVersionUID = 1L;
        public PasswordResetRateLimitedException() {
            super("Too many password reset requests from this network.");
        }
    }

    public static final class LoginThrottledException extends org.springframework.security.core.AuthenticationException {
        private static final long serialVersionUID = 1L;
        public LoginThrottledException() { super("Invalid credentials."); }
    }

    public static final class LoginFailedException extends org.springframework.security.core.AuthenticationException {
        private static final long serialVersionUID = 1L;
        public LoginFailedException() { super("Invalid credentials."); }
    }
}
