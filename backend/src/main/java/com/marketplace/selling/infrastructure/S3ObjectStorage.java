package com.marketplace.selling.infrastructure;

import com.marketplace.selling.application.ObjectStorage;
import jakarta.annotation.PostConstruct;
import java.net.URI;
import java.time.Duration;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.CORSRule;
import software.amazon.awssdk.services.s3.model.CORSConfiguration;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

/**
 * S3-compatible storage (A-11). Path-style access and an explicit endpoint keep it working against
 * MinIO or s3mock as well as real S3.
 */
@Component
public class S3ObjectStorage implements ObjectStorage {

    private static final Logger log = LoggerFactory.getLogger(S3ObjectStorage.class);
    private static final int PREPARE_ATTEMPTS = 10;
    private static final Duration PREPARE_RETRY_DELAY = Duration.ofSeconds(2);

    private final S3Client client;
    private final S3Presigner presigner;
    private final String bucket;

    /**
     * The browser signs against a public host while the server talks to the container host; both
     * must be explicit or a presigned URL points somewhere the browser cannot reach.
     */
    public S3ObjectStorage(@Value("${app.storage.endpoint:}") String endpoint,
                           @Value("${app.storage.public-endpoint:${app.storage.endpoint:}}") String publicEndpoint,
                           @Value("${app.storage.region:eu-central-1}") String region,
                           @Value("${app.storage.bucket:marketplace-media}") String bucket,
                           @Value("${app.storage.access-key:local}") String accessKey,
                           @Value("${app.storage.secret-key:localsecret}") String secretKey) {
        if (endpoint == null || endpoint.isBlank()) {
            throw new IllegalStateException(
                    "app.storage.endpoint is required. Set STORAGE_ENDPOINT (for example "
                            + "http://localhost:9000 for MinIO) so uploads do not fall back to AWS S3.");
        }
        this.bucket = bucket;
        StaticCredentialsProvider credentials = StaticCredentialsProvider.create(
                AwsBasicCredentials.create(accessKey, secretKey));
        var clientBuilder = S3Client.builder()
                .region(Region.of(region))
                .credentialsProvider(credentials)
                .forcePathStyle(true);
        var presignerBuilder = S3Presigner.builder()
                .region(Region.of(region))
                .credentialsProvider(credentials)
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build());
        clientBuilder.endpointOverride(URI.create(endpoint));
        String signingHost = publicEndpoint == null || publicEndpoint.isBlank() ? endpoint : publicEndpoint;
        presignerBuilder.endpointOverride(URI.create(signingHost));
        this.client = clientBuilder.build();
        this.presigner = presignerBuilder.build();
    }

    @Override
    public String presignPut(String objectKey, String contentType, Duration ttl) {
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .contentType(contentType)
                .build();
        return presigner.presignPutObject(PutObjectPresignRequest.builder()
                .signatureDuration(ttl)
                .putObjectRequest(request)
                .build()).url().toString();
    }

    @Override
    public String presignGet(String objectKey, Duration ttl) {
        GetObjectRequest request = GetObjectRequest.builder().bucket(bucket).key(objectKey).build();
        return presigner.presignGetObject(GetObjectPresignRequest.builder()
                .signatureDuration(ttl)
                .getObjectRequest(request)
                .build()).url().toString();
    }

    @Override
    public Optional<byte[]> read(String objectKey) {
        try {
            return Optional.of(client.getObjectAsBytes(
                    GetObjectRequest.builder().bucket(bucket).key(objectKey).build()).asByteArray());
        } catch (RuntimeException notFound) {
            return Optional.empty();
        }
    }

    @Override
    public void delete(String objectKey) {
        client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(objectKey).build());
    }

    /** Used by the bootstrap and integration tests to create the bucket idempotently. */
    public void ensureBucket() {
        boolean exists = client.listBuckets().buckets().stream().anyMatch(b -> b.name().equals(bucket));
        if (!exists) {
            client.createBucket(builder -> builder.bucket(bucket));
        }
    }

    /**
     * A browser PUT to a presigned URL is a cross-origin request. Without a CORS policy the
     * request is blocked before a single byte is sent, which looks like a storage outage.
     */
    @PostConstruct
    void prepareBucket() {
        for (int attempt = 1; attempt <= PREPARE_ATTEMPTS; attempt += 1) {
            try {
                ensureBucket();
                client.putBucketCors(builder -> builder.bucket(bucket).corsConfiguration(
                        CORSConfiguration.builder().corsRules(CORSRule.builder()
                                .allowedMethods("GET", "PUT", "HEAD")
                                .allowedOrigins("*")
                                .allowedHeaders("*")
                                .exposeHeaders("ETag")
                                .maxAgeSeconds(3000)
                                .build()).build()));
                log.info("Object storage bucket {} is ready and accepts browser uploads", bucket);
                return;
            } catch (RuntimeException failure) {
                if (attempt == PREPARE_ATTEMPTS) {
                    log.warn("Could not prepare object storage bucket {} after {} attempts: {}. "
                            + "Browser uploads will fail until it is reachable.",
                            bucket, PREPARE_ATTEMPTS, failure.getMessage());
                    return;
                }
                log.info("Object storage not ready yet (attempt {}), retrying", attempt);
                sleep();
            }
        }
    }

    private static void sleep() {
        try {
            Thread.sleep(PREPARE_RETRY_DELAY.toMillis());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void put(String objectKey, byte[] bytes, String contentType) {
        putObject(objectKey, bytes, contentType);
    }

    /** Direct write used by tests and the seeding tools; application code only presigns. */
    public void putObject(String objectKey, byte[] bytes, String contentType) {
        client.putObject(PutObjectRequest.builder().bucket(bucket).key(objectKey).contentType(contentType).build(),
                RequestBody.fromBytes(bytes));
    }
}
