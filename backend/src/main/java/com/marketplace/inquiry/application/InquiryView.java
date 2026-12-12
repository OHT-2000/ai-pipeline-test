package com.marketplace.inquiry.application;

import com.marketplace.inquiry.domain.InquiryMessage;
import com.marketplace.inquiry.domain.InquiryThread;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** AC-105: parties are named and placed, never addressed. */
public record InquiryView(UUID id, String status, UUID listingId, String listingTitle, Party buyer,
                          Party seller, Instant createdAt, Instant updatedAt, Instant closedAt,
                          List<Message> messages) {

    public record Party(UUID id, String displayName, String city) {
    }

    public record Message(UUID id, UUID senderId, String senderName, String body, Instant createdAt) {
    }

    public static InquiryView from(InquiryThread thread) {
        List<Message> messages = thread.messages().stream()
                .map(InquiryView::message)
                .toList();
        return new InquiryView(thread.id(), thread.status().name(), thread.listingId(), thread.listingTitle(),
                new Party(thread.buyerId(), thread.buyerName(), thread.buyerCity()),
                new Party(thread.sellerId(), thread.sellerName(), thread.sellerCity()),
                thread.createdAt(), thread.updatedAt(), thread.closedAt(), messages);
    }

    public static Message message(InquiryMessage message) {
        return new Message(message.id(), message.senderId(), message.senderName(), message.body(),
                message.createdAt());
    }
}
