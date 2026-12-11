package com.marketplace.identity.infrastructure;

import com.marketplace.identity.application.Mailer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** A-10: the POC logs instead of sending; a real mail adapter replaces this bean. */
@Component
public class LoggingMailer implements Mailer {

    private static final Logger LOG = LoggerFactory.getLogger(LoggingMailer.class);

    @Override
    public void sendPasswordReset(String email, String rawToken) {
        LOG.info("Password reset requested for {} (token issued, delivery stubbed)", email);
        LOG.debug("Stub reset token for {}: {}", email, rawToken);
    }
}
