package com.marketplace.trading.application;

/** RULE-809: only the counterparty of a paid order sees these. */
public record ContactDetails(String email, String phone) {
}
