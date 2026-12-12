package com.marketplace.inquiry.application;

import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.inquiry.domain.InquiryThread;
import com.marketplace.inquiry.domain.ThreadStatus;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-904: the seller closes the thread; the history stays readable for both parties. */
@Service
public class CloseThread {

    private final InquiryRepository threads;
    private final Clock clock;

    public CloseThread(InquiryRepository threads, Clock clock) {
        this.threads = threads;
        this.clock = clock;
    }

    @Transactional
    public Result<InquiryThread> handle(UUID threadId, AuthenticatedUser caller) {
        Optional<InquiryThread> found = threads.findById(threadId);
        if (found.isEmpty() || !found.get().involves(caller.id())) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The thread does not exist"));
        }
        InquiryThread thread = found.get();
        if (!thread.sellerIs(caller.id())) {
            return Result.err(DomainError.of(ErrorCodes.FORBIDDEN, "Only the seller can close the thread"));
        }
        if (thread.status() == ThreadStatus.CLOSED) {
            return Result.err(DomainError.of(ErrorCodes.THREAD_CLOSED, "This thread is already closed"));
        }
        threads.closeThread(threadId, clock.instant());
        return Result.ok(threads.findById(threadId).orElseThrow());
    }
}
