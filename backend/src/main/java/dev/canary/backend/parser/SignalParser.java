package dev.canary.backend.parser;

import dev.canary.backend.model.Signal;
import dev.canary.backend.model.SignalSource;

import java.util.List;

/**
 * Strategy interface for parsing third-party webhook payloads into normalized signals.
 *
 * Implementations must be Spring components; the {@link ParserRegistry} discovers
 * them at startup and dispatches by {@link #source()}.
 *
 * @author Saamarth Attray
 */
public interface SignalParser {

    /** The source this parser handles. */
    SignalSource source();

    /**
     * Parse a raw webhook payload into zero or more signals.
     *
     * @param tenantId  the tenant the webhook was authenticated against
     * @param rawJson   the raw JSON payload as received
     * @return          a list of extracted signals (may be empty)
     */
    List<Signal> parse(String tenantId, String rawJson);
}
