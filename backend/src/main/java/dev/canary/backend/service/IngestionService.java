package dev.canary.backend.service;

import dev.canary.backend.model.Signal;
import dev.canary.backend.model.SignalSource;
import dev.canary.backend.parser.ParserRegistry;
import dev.canary.backend.parser.SignalParser;
import dev.canary.backend.repository.SignalRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Entry point for inbound signal data. The webhook controller hands off here.
 *
 * The {@code ingestAsync} method is annotated {@link Async} so the webhook responds
 * with 202 immediately. Parsing + persistence happen on the {@code ingestionExecutor}
 * thread pool (configured in {@code AsyncConfig}).
 *
 * @author Saamarth Attray
 */
@Service
public class IngestionService {

    private static final Logger log = LoggerFactory.getLogger(IngestionService.class);

    private final ParserRegistry parsers;
    private final SignalRepository signals;
    private final ServiceResolver resolver;
    private final ObjectProvider<IntegrationActivityRecorder> activityRecorder;

    public IngestionService(
        ParserRegistry parsers,
        SignalRepository signals,
        ServiceResolver resolver,
        ObjectProvider<IntegrationActivityRecorder> activityRecorder
    ) {
        this.parsers = parsers;
        this.signals = signals;
        this.resolver = resolver;
        this.activityRecorder = activityRecorder;
    }

    @Async("ingestionExecutor")
    public void ingestAsync(String tenantId, SignalSource source, String rawJson) {
        try {
            ingest(tenantId, source, rawJson);
        } catch (Exception e) {
            // Async methods can't propagate exceptions to the caller — log and move on.
            // In production this also publishes to a dead-letter queue.
            log.error("Ingestion failed: tenant={} source={}", tenantId, source, e);
        }
    }

    /** Synchronous ingest — exposed for tests and for the SQS consumer Lambda. */
    public int ingest(String tenantId, SignalSource source, String rawJson) {
        SignalParser parser = parsers.forSource(source)
            .orElseThrow(() -> new IllegalStateException("No parser registered for " + source));

        List<Signal> parsed = parser.parse(tenantId, rawJson);
        if (parsed.isEmpty()) {
            log.debug("No signals extracted: tenant={} source={}", tenantId, source);
            return 0;
        }

        // Map each signal to its owning service (via target/actor → service mapping table).
        for (Signal s : parsed) {
            s.setServiceId(resolver.resolveServiceId(tenantId, source, s));
        }

        signals.saveAll(parsed);

        // Update integration health (Postgres only; no-op otherwise).
        IntegrationActivityRecorder recorder = activityRecorder.getIfAvailable();
        if (recorder != null) {
            recorder.recordEvents(tenantId, source, parsed.size());
        }

        log.info("Ingested {} signal(s): tenant={} source={}", parsed.size(), tenantId, source);
        return parsed.size();
    }
}
