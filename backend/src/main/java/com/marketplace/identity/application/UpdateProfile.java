package com.marketplace.identity.application;

import com.marketplace.identity.domain.Account;
import com.marketplace.identity.domain.ConsentType;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.FieldViolation;
import com.marketplace.platform.error.Result;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/** FR-307/FR-312 + RULE-906: profile edits and the audited contact-sharing consent. */
@Service
public class UpdateProfile {

    private static final Pattern PHONE = Pattern.compile("^\\+[1-9]\\d{6,14}$");
    private static final String CONSENT_VERSION = "1";

    private final AccountRepository accounts;
    private final ConsentRepository consents;
    private final AuditLog auditLog;
    private final Clock clock;

    public UpdateProfile(AccountRepository accounts, ConsentRepository consents, AuditLog auditLog, Clock clock) {
        this.accounts = accounts;
        this.consents = consents;
        this.auditLog = auditLog;
        this.clock = clock;
    }

    public Result<Profile> handle(UUID userId, ProfileUpdate update, String correlationId) {
        Optional<Account> found = accounts.findById(userId);
        if (found.isEmpty()) {
            return Result.err(DomainError.of(ErrorCodes.UNAUTHENTICATED, "The session is no longer valid"));
        }
        Account account = found.get();
        Instant now = clock.instant();

        String displayName = account.displayName();
        if (update.displayName() != null) {
            displayName = update.displayName().trim();
            if (displayName.isEmpty() || displayName.length() > 80) {
                return Result.err(DomainError.validation("The profile is invalid",
                        List.of(new FieldViolation("displayName", "must be between 1 and 80 characters"))));
            }
        }
        String phone = update.phone() == null ? account.phone() : blankToNull(update.phone());
        if (phone != null && !PHONE.matcher(phone).matches()) {
            return Result.err(DomainError.validation("The profile is invalid",
                    List.of(new FieldViolation("phone", "must be in E.164 format, for example +4915112345678"))));
        }
        String city = update.city() == null ? account.city() : blankToNull(update.city());
        boolean sharing = update.contactSharingEnabled() == null
                ? account.contactSharingEnabled() : update.contactSharingEnabled();

        accounts.updateProfile(userId, displayName, phone, city, sharing, now);
        if (sharing != account.contactSharingEnabled()) {
            recordSharingChange(userId, sharing, now, correlationId);
        }
        return ProfileQueries.load(accounts, consents, userId);
    }

    private void recordSharingChange(UUID userId, boolean enabled, Instant now, String correlationId) {
        if (enabled) {
            consents.grant(userId, ConsentType.CONTACT_SHARING, CONSENT_VERSION, "PROFILE");
        } else {
            consents.revoke(userId, ConsentType.CONTACT_SHARING, now);
        }
        auditLog.record(new AuditLog.Event(userId, enabled ? "CONTACT_SHARING_ENABLED" : "CONTACT_SHARING_DISABLED",
                "app_user", userId, Map.of("enabled", enabled), correlationId));
    }

    private static String blankToNull(String value) {
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
