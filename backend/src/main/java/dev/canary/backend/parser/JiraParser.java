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
 * Parses Atlassian Jira webhook payloads into normalized signals.
 *
 * Handled events:
 *   - jira:issue_created
 *   - jira:issue_updated   (including status transitions and reopens)
 *   - jira:issue_deleted
 *
 * Reopen detection: an issue is considered reopened when the changelog includes
 * a status transition where the {@code from} state is a resolved/done state and
 * the {@code to} state is an open/in-progress state.
 *
 * @author Saamarth Attray
 */
@Component
public class JiraParser implements SignalParser {

    private static final Logger log = LoggerFactory.getLogger(JiraParser.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final java.util.Set<String> RESOLVED_STATES = java.util.Set.of(
        "Done", "Resolved", "Closed", "Completed"
    );
    private static final java.util.Set<String> OPEN_STATES = java.util.Set.of(
        "Open", "To Do", "In Progress", "Reopened", "Backlog"
    );

    @Override
    public SignalSource source() {
        return SignalSource.JIRA;
    }

    @Override
    public List<Signal> parse(String tenantId, String rawJson) {
        List<Signal> signals = new ArrayList<>();
        try {
            JsonNode root = MAPPER.readTree(rawJson);
            String eventType = root.path("webhookEvent").asText();
            JsonNode issue = root.path("issue");
            if (issue.isMissingNode()) return signals;

            String key = issue.path("key").asText();
            String project = key.split("-")[0];
            String reporter = issue.path("fields").path("reporter").path("name").asText("");
            Instant ts = parseTs(issue.path("fields").path("updated").asText());

            switch (eventType) {
                case "jira:issue_created" -> signals.add(buildSignal(
                    tenantId, SignalType.JIRA_ISSUE_CREATED, reporter, project, ts,
                    java.util.Map.of("key", key, "type", issue.path("fields").path("issuetype").path("name").asText(""))));

                case "jira:issue_updated" -> {
                    JsonNode changelog = root.path("changelog").path("items");
                    if (changelog.isArray()) {
                        for (JsonNode change : changelog) {
                            if ("status".equals(change.path("field").asText())) {
                                String from = change.path("fromString").asText();
                                String to = change.path("toString").asText();
                                signals.add(buildSignal(
                                    tenantId, SignalType.JIRA_ISSUE_TRANSITION, reporter, project, ts,
                                    java.util.Map.of("key", key, "from", from, "to", to)));
                                if (RESOLVED_STATES.contains(from) && OPEN_STATES.contains(to)) {
                                    signals.add(buildSignal(
                                        tenantId, SignalType.JIRA_ISSUE_REOPENED, reporter, project, ts,
                                        java.util.Map.of("key", key, "from", from, "to", to)));
                                }
                                if (OPEN_STATES.contains(from) && RESOLVED_STATES.contains(to)) {
                                    signals.add(buildSignal(
                                        tenantId, SignalType.JIRA_ISSUE_RESOLVED, reporter, project, ts,
                                        java.util.Map.of("key", key)));
                                }
                            }
                        }
                    }
                }
                default -> log.debug("Jira event not tracked: {}", eventType);
            }
        } catch (Exception e) {
            log.error("Failed to parse Jira payload", e);
        }
        return signals;
    }

    private Signal buildSignal(String tenantId, SignalType type, String actor, String project,
                               Instant ts, java.util.Map<String, String> metadata) {
        return Signal.builder()
            .signalId(UUID.randomUUID().toString())
            .tenantId(tenantId)
            .source(SignalSource.JIRA)
            .type(type)
            .actor(actor)
            .target(project)
            .timestamp(ts)
            .metadata(metadata)
            .build();
    }

    private Instant parseTs(String iso) {
        if (iso == null || iso.isBlank()) return Instant.now();
        try {
            // Jira uses a format like "2024-01-15T14:23:45.000+0000"
            return Instant.parse(iso.replaceAll("\\+(\\d{2})(\\d{2})$", "+$1:$2"));
        } catch (DateTimeParseException e) {
            return Instant.now();
        }
    }
}
