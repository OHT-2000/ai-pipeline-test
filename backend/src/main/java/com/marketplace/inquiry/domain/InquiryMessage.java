package com.marketplace.inquiry.domain;

import java.time.Instant;
import java.util.UUID;

public record InquiryMessage(UUID id, UUID senderId, String senderName, String body, Instant createdAt) {
}
