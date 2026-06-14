package dev.canary.backend.parser;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.canary.backend.model.Signal;
import dev.canary.backend.model.SignalSource;
import dev.canary.backend.model.SignalType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Parses PagerDuty v3 webhook payloads into normalized signals.
 *
 * Handled event types (in {@code messages[].event.event_type}):
 *   - incident.triggered
 *   - incident.acknowledged
 *   - incident.resolved
 *
 * A single webhook can contain multiple events in the {@code messages} array.
 *
 * @author Saamarth Attray
 */
@Component
public class PagerDutyParser implements SignalParser {

    private static final Logger log = LoggerFactory.getLogger(PagerDutyParser.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override
    public SignalSource source() {
        return SignalSource.PAGERDUTY;
    }

    @Override
    public List<Signal> parse(String tenantId, String rawJson) {
        List<Signal> signals = new ArrayList<>();
        try {
            JsonNode root = MAPPER.readTree(rawJson);

            // V3 webhook payloads come in two shapes:
            //   1. { "event": { ... } }                   single event
            //   2. { "messages": [ { "event": { ... }} ]} batched
            if (root.has("messages") && root.path("messages").isArray()) {
                for (JsonNode msg : root.path("messages")) {
                    parseEvent(tenantId, msg.path("event")).ifPresent(signals::add);
                }
            } else if (root.has("event")) {
                parseEvent(tenantId, root.path("event")).ifPresent(signals::add);
            } else {
                log.debug("PagerDuty payload has no event(s)");
            }
        } catch (Exception e) {
            log.error("Failed to parse PagerDuty payload", e);
        }
        return signals;
    }

    private java.util.Optional<Signal> parseEvent(String tenantId, JsonNode event) {
        if (event.isMissingNode()) return java.util.Optional.empty();
        String eventType = event.path("event_type").asText();

        SignalType type = switch (eventType) {
            case "incident.triggered"    -> SignalType.PAGERDUTY_INCIDENT_TRIGGERED;
            case "incident.acknowledged" -> SignalType.PAGERDUTY_INCIDENT_ACKNOWLEDGED;
            case "incident.resolved"     -> SignalType.PAGERDUTY_INCIDENT_RESOLVED;
            default -> null;
        };
        if (type == null) {
            log.debug("PagerDuty event type not tracked: {}", eventType);
            return java.util.Optional.empty();
        }

        JsonNode data = event.path("data");
        String serviceId = data.path("service").path("id").asText();
        String incidentId = data.path("id").asText();
        String assignee = data.path("assignees").path(0).path("summary").asText("");
        Instant ts = parseTs(event.path("occurred_at").asText());

        return java.util.Optional.of(Signal.builder()
            .signalId(UUID.randomUUID().toString())
            .tenantId(tenantId)
            .source(SignalSource.PAGERDUTY)
            .type(type)
            .actor(assignee)
            .target(serviceId)
            .timestamp(ts)
            .metadata(java.util.Map.of(
                "incidentId", incidentId,
                "urgency", data.path("urgency").asText(""),
                "title", data.path("title").asText("")
            ))
            .build());
    }

    private Instant parseTs(String iso) {
        if (iso == null || iso.isBlank()) return Instant.now();
        try {
            return Instant.parse(iso);
        } catch (DateTimeParseException e) {
            return Instant.now();
        }
    }
}
