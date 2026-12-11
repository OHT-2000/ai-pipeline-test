package com.marketplace.inquiry.application;

import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.inquiry.domain.InquiryMessage;
import com.marketplace.inquiry.domain.InquiryThread;
import com.marketplace.inquiry.domain.MessagePolicy;
import com.marketplace.inquiry.domain.ThreadStatus;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-903 and RULE-904: only participants write, and only while the thread is open. */
@Service
public class SendMessage {

    private final InquiryRepository threads;
    private final MessageRateLimiter limiter;

    public SendMessage(InquiryRepository threads, MessageRateLimiter limiter) {
        this.threads = threads;
        this.limiter = limiter;
    }

    @Transactional
    public Result<InquiryMessage> handle(UUID threadId, AuthenticatedUser sender, String body) {
        Optional<InquiryThread> found = threads.findById(threadId);
        if (found.isEmpty() || !found.get().involves(sender.id())) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The thread does not exist"));
        }
        InquiryThread thread = found.get();
        if (thread.status() == ThreadStatus.CLOSED) {
            return Result.err(DomainError.of(ErrorCodes.THREAD_CLOSED, "This thread is closed"));
        }
        Optional<String> invalid = MessagePolicy.validate(body);
        if (invalid.isPresent()) {
            return Result.err(DomainError.of(ErrorCodes.INVALID_MESSAGE, invalid.get()));
        }
        if (!limiter.tryAcquire(threadId, sender.id())) {
            return Result.err(DomainError.of(ErrorCodes.RATE_LIMITED, "Too many messages. Try again later"));
        }
        UUID messageId = threads.insertMessage(threadId, sender.id(), body.trim());
        return Result.ok(thread.messages().stream().filter(message -> message.id().equals(messageId))
                .findFirst()
                .orElseGet(() -> threads.findById(threadId).orElseThrow().messages().getLast()));
    }
}
