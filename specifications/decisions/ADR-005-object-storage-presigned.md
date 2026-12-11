# ADR-005 — S3-compatible object storage with pre-signed uploads

- Status: proposed · Date: 2026-12-11
- Requirements: SRC-1 "picture upload"; RULE-510…RULE-512; Q-006

## Context
Images must not be stored in the database or on the application's local disk (container restarts, GDPR
deletion, traffic). Uploads must be validated and must not exhaust application memory.

## Decision
- Private S3-compatible bucket(s): `listing-images`, `banner-images` (MinIO locally).
- Two-step upload: `POST /api/v1/media/uploads` returns a pre-signed `PUT` URL (≤ 10 min) and a
  server-generated object key scoped to the user; `POST /api/v1/media/{mediaId}/complete` verifies size,
  content type and magic bytes, records dimensions, and marks the media `READY`.
- Images are attached to listings/banners by id; the API returns short-lived pre-signed `GET` URLs.
- Deleting a listing/image marks storage objects for deletion; a daily job removes them within 24 h.

## Alternatives considered
- Store bytes in PostgreSQL (`bytea`): rejected — bloats backups, poor streaming.
- Local filesystem volume: rejected — breaks horizontal scaling, backup and deletion guarantees.
- Client uploads with long-lived credentials: rejected — credential exposure.

## Consequences
- Content validation cannot rely on the client-declared content type; magic-byte inspection and
  pixel-dimension checks are mandatory.
- Orphaned uploads (intent without completion) are garbage-collected after 24 h.
- Deployment needs an S3 endpoint and credentials; local development uses MinIO in compose.
