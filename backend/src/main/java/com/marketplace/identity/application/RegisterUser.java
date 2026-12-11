package com.marketplace.identity.application;

import com.marketplace.identity.domain.Account;
import com.marketplace.identity.domain.ConsentType;
import com.marketplace.identity.domain.PasswordPolicy;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.FieldViolation;
import com.marketplace.platform.error.Result;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** FR-301/FR-302/FR-311: create an account with consent evidence and a first session. */
@Service
public class RegisterUser {

    private final AccountRepository accounts;
    private final ConsentRepository consents;
    private final PasswordHasher passwordHasher;
    private final SessionIssuer sessions;

    public RegisterUser(AccountRepository accounts, ConsentRepository consents, PasswordHasher passwordHasher,
                        SessionIssuer sessions) {
        this.accounts = accounts;
        this.consents = consents;
        this.passwordHasher = passwordHasher;
        this.sessions = sessions;
    }

    public Result<AuthResult> handle(RegisterCommand command, RequestContext context) {
        String email = EmailNormalizer.normalize(command.email());
        if (email.isEmpty() || !email.contains("@")) {
            return Result.err(DomainError.validation("The registration details are invalid",
                    List.of(new FieldViolation("email", "must be a valid email address"))));
        }
        if (!command.acceptedTerms() || !command.acceptedPrivacy()) {
            return Result.err(DomainError.of(ErrorCodes.CONSENT_REQUIRED,
                    "Terms and privacy policy must be accepted"));
        }
        if (isBlank(command.termsVersion()) || isBlank(command.privacyVersion())) {
            return Result.err(DomainError.validation("The registration details are invalid",
                    List.of(new FieldViolation("termsVersion", "must identify the accepted document version"))));
        }
        Optional<DomainError> weakPassword = PasswordPolicy.validate(command.password(), email);
        if (weakPassword.isPresent()) {
            return Result.err(weakPassword.get());
        }
        if (accounts.findByEmail(email).isPresent()) {
            return Result.err(DomainError.of(ErrorCodes.EMAIL_TAKEN, "This email is already registered"));
        }

        Account account;
        try {
            account = accounts.insert(new AccountRepository.NewAccount(email,
                    passwordHasher.hash(command.password()), command.displayName().trim(), command.phone(),
                    command.city()));
        } catch (DuplicateEmailException race) {
            return Result.err(DomainError.of(ErrorCodes.EMAIL_TAKEN, "This email is already registered"));
        }

        consents.grant(account.id(), ConsentType.TERMS, command.termsVersion(), "WEB");
        consents.grant(account.id(), ConsentType.PRIVACY, command.privacyVersion(), "WEB");
        if (command.marketingOptIn()) {
            consents.grant(account.id(), ConsentType.MARKETING, command.termsVersion(), "WEB");
        }
        return Result.ok(sessions.issueNewFamily(account, context));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
