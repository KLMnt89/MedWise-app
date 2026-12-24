package com.healthos.healthos.service;

import com.healthos.healthos.config.HealthosProperties;
import com.healthos.healthos.entity.AppUser;
import com.healthos.healthos.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * There is no login. The app creates a random key on first launch and sends it with every request,
 * so each device sees only its own records. Requests without a key use the default user,
 * unless healthos.require-device-key is on (the Docker image turns it on).
 */
@Service
public class CurrentUserService {

    public static final String DEVICE_HEADER = "X-Device-Key";
    private static final String USER_ID_ATTRIBUTE = CurrentUserService.class.getName() + ".userId";
    private static final Long NOBODY = -1L;
    private static final Pattern VALID_KEY = Pattern.compile("[0-9a-f]{64}");

    private final UserRepository userRepository;
    private final HealthosProperties properties;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;

    public CurrentUserService(UserRepository userRepository, HealthosProperties properties,
                              JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this.userRepository = userRepository;
        this.properties = properties;
        this.jdbc = jdbc;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /**
     * Resolves the user before any service transaction starts, creating the row on first contact. On a shared server a
     * request that only reads creates nothing: a new device has no records to show, and keys are free to make up.
     */
    public void bind(RequestAttributes request, String deviceKey, boolean readsOnly) {
        request.setAttribute(USER_ID_ATTRIBUTE, resolve(deviceKey, readsOnly && properties.requireDeviceKey()), RequestAttributes.SCOPE_REQUEST);
    }

    public Long id() {
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        Object bound = request == null ? null
                : request.getAttribute(USER_ID_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
        return bound == null ? defaultUserId() : (Long) bound;
    }

    public Long defaultUserId() {
        return findDefaultUserId()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "No default user"));
    }

    /** The configured user, or else the first one that is not a device. Imported databases may have neither. */
    public Optional<Long> findDefaultUserId() {
        Long configured = properties.defaultUserId();
        return Optional.ofNullable(configured).flatMap(userRepository::findById)
                .or(() -> userRepository.findFirstByDeviceKeyHashIsNullOrderById()).map(AppUser::getId);
    }

    private Long resolve(String deviceKey, boolean dontCreate) {
        if (deviceKey == null) {
            if (properties.requireDeviceKey()) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "This version of the app is too old. Update it to continue.");
            }
            return defaultUserId();
        }
        if (!VALID_KEY.matcher(deviceKey).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, DEVICE_HEADER + " must be 64 hex characters");
        }
        String hash = sha256(deviceKey);
        return userRepository.findByDeviceKeyHash(hash).map(AppUser::getId).orElseGet(() -> dontCreate ? NOBODY : create(hash));
    }

    private Long create(String hash) {
        AppUser user = new AppUser();
        user.setDisplayName("Device user");
        user.setDeviceKeyHash(hash);
        user.setCreatedAt(Instant.now());
        try {
            return transaction.execute(status -> {
                Long id = userRepository.saveAndFlush(user).getId();
                if (!properties.requireDeviceKey()) {
                    takeOverOldRecords(id);
                }
                return id;
            });
        } catch (DataIntegrityViolationException raced) {
            // the app opens with several requests at once; another one created the row first
            return userRepository.findByDeviceKeyHash(hash).map(AppUser::getId).orElseThrow(() -> raced);
        }
    }

    /**
     * Records from before device keys belong to the default user, where the app can no longer reach them. The first
     * device gets them, once. Never on a shared server: there they came from everyone who used it.
     */
    private void takeOverOldRecords(Long userId) {
        Long old = findDefaultUserId().orElse(null);
        if (old == null || jdbc.update("UPDATE users SET has_old_records = FALSE WHERE id = ? AND has_old_records = TRUE", old) == 0) {
            return;
        }
        // old chats may quote sample results, so they only move when there were none
        jdbc.update("UPDATE chat_messages SET user_id = ? WHERE user_id = ? AND NOT EXISTS "
                + "(SELECT 1 FROM blood_reports b WHERE b.user_id = ? AND b.source = 'DEMO') AND NOT EXISTS "
                + "(SELECT 1 FROM medicines m WHERE m.user_id = ? AND m.source = 'DEMO')", userId, old, old, old);
        for (String table : List.of("medicines", "blood_reports", "water_checks")) {
            jdbc.update("UPDATE " + table + " SET user_id = ? WHERE user_id = ? AND source <> 'DEMO'", userId, old);
        }
        jdbc.update("UPDATE medicine_doses SET user_id = ? WHERE medicine_id IN (SELECT id FROM medicines WHERE user_id = ?)", userId, userId);
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
