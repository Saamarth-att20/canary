/**
 * In-memory repository implementations used by the {@code local} Spring profile.
 *
 * These give the backend a fully working data layer without any AWS dependencies,
 * so the whole pipeline (ingest → score → alert → serve) can run on a laptop.
 *
 * The corresponding {@code aws} profile implementations live in {@code .dynamodb}.
 *
 * @author Saamarth Attray
 */
package dev.canary.backend.repository.local;
