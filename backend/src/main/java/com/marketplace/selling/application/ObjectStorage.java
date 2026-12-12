package com.marketplace.selling.application;

import java.time.Duration;
import java.util.Optional;

/** ADR-005: object storage is behind a port so the listing code never sees a vendor SDK. */
public interface ObjectStorage {

    String presignPut(String objectKey, String contentType, Duration ttl);

    String presignGet(String objectKey, Duration ttl);

    Optional<byte[]> read(String objectKey);

    void put(String objectKey, byte[] bytes, String contentType);

    void delete(String objectKey);
}
