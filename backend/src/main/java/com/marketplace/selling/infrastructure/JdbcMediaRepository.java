package com.marketplace.selling.infrastructure;

import com.marketplace.selling.application.MediaRepository;
import com.marketplace.selling.domain.MediaUpload;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcMediaRepository implements MediaRepository {

    private final JdbcTemplate jdbc;

    public JdbcMediaRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public MediaUpload insertPending(UUID ownerId, String objectKey, String contentType, long declaredSize,
                                     Instant now) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into media_upload (id, owner_id, object_key, content_type, declared_size, status, created_at)
                values (?, ?, ?, ?, ?, 'PENDING', ?)
                """, id, ownerId, objectKey, contentType, declaredSize, Timestamp.from(now));
        return new MediaUpload(id, ownerId, objectKey, contentType, declaredSize, null, null, null, "PENDING",
                null, now);
    }

    @Override
    public Optional<MediaUpload> findById(UUID id) {
        return jdbc.query("""
                select id, owner_id, object_key, content_type, declared_size, actual_size, width, height, status,
                       listing_id, created_at
                from media_upload where id = ?
                """, (rs, rowNum) -> new MediaUpload(rs.getObject("id", UUID.class),
                rs.getObject("owner_id", UUID.class), rs.getString("object_key"), rs.getString("content_type"),
                rs.getLong("declared_size"), (Long) rs.getObject("actual_size"),
                (Integer) rs.getObject("width"), (Integer) rs.getObject("height"), rs.getString("status"),
                rs.getObject("listing_id", UUID.class), rs.getTimestamp("created_at").toInstant()), id)
                .stream().findFirst();
    }

    @Override
    public void markReady(UUID id, long actualSize, int width, int height, Instant now) {
        jdbc.update("""
                update media_upload set status = 'READY', actual_size = ?, width = ?, height = ?, completed_at = ?
                where id = ?
                """, actualSize, width, height, Timestamp.from(now), id);
    }

    @Override
    public void markRejected(UUID id) {
        jdbc.update("update media_upload set status = 'REJECTED' where id = ?", id);
    }

    @Override
    public void delete(UUID id) {
        jdbc.update("delete from media_upload where id = ?", id);
    }

    @Override
    public void attach(UUID mediaId, UUID listingId) {
        jdbc.update("update media_upload set listing_id = ? where id = ?", listingId, mediaId);
    }
}
