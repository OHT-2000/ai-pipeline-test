package com.marketplace.catalog.domain;

/** Only present when the seller consented to sharing (RULE-902, RULE-906). */
public record SellerContact(String email, String phone) {
}
