package com.marketplace.inquiry.application;

import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import com.marketplace.inquiry.domain.InquiryThread;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-901: opening an inquiry returns the existing thread instead of creating a second one. */
@Service
public class OpenInquiry {

    private final InquiryRepository threads;

    public OpenInquiry(InquiryRepository threads) {
        this.threads = threads;
    }

    @Transactional
    public Result<InquiryThread> handle(UUID listingId, AuthenticatedUser caller) {
        Optional<InquiryRepository.ThreadTarget> found = threads.lockListing(listingId);
        if (found.isEmpty() || !"ACTIVE".equals(found.get().status())) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The listing does not exist"));
        }
        InquiryRepository.ThreadTarget listing = found.get();
        if (listing.sellerId().equals(caller.id())) {
            return Result.err(DomainError.of(ErrorCodes.SELF_PURCHASE,
                    "You cannot open an inquiry on your own listing"));
        }
        Optional<UUID> existing = threads.findThreadId(listingId, caller.id());
        UUID threadId = existing.orElseGet(() -> threads.insertThread(listingId, caller.id(), listing.sellerId()));
        return Result.ok(threads.findById(threadId).orElseThrow());
    }
}
