package com.marketplace.platform.health;

/** Boundary used by the health endpoint so the "database down" path is testable without a real outage. */
public interface DatabaseProbe {

    boolean isAvailable();
}
