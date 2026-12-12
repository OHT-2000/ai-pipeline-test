package com.marketplace.selling.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

/**
 * A presigned URL is handed to the browser, so it must be signed for a host the browser can
 * resolve. Signing with the container host is what produced a 301 to real AWS S3.
 */
class S3ObjectStorageTest {

    @Test
    void presignedUrlsUseThePublicHost() {
        S3ObjectStorage storage = new S3ObjectStorage("http://minio:9000", "http://localhost:9000",
                "eu-central-1", "listing-images", "minio", "minio12345");

        String url = storage.presignPut("listings/abc/one.jpg", "image/jpeg", Duration.ofMinutes(10));

        assertThat(url).startsWith("http://localhost:9000/listing-images/listings/abc/one.jpg");
        assertThat(url).contains("X-Amz-Signature=");
    }

    @Test
    void fallsBackToTheInternalHostWhenNoPublicHostIsGiven() {
        S3ObjectStorage storage = new S3ObjectStorage("http://localhost:9000", "",
                "eu-central-1", "listing-images", "minio", "minio12345");

        String url = storage.presignGet("listings/abc/one.jpg", Duration.ofMinutes(10));

        assertThat(url).startsWith("http://localhost:9000/listing-images/listings/abc/one.jpg");
    }

    @Test
    void refusesToStartWithoutAnEndpoint() {
        assertThatThrownBy(() -> new S3ObjectStorage("", "", "eu-central-1", "bucket", "key", "secret"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("STORAGE_ENDPOINT");
    }
}
