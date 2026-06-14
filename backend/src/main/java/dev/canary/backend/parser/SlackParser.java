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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Parses Slack Events API payloads into normalized Signal objects.
 *
 * Handles event types:
 *   - message              — channel messages (incl. timestamps for after-hours detection)
 *   - message.channels     — same, scoped
 *   - reaction_added       — sentiment proxy
 *   - app_mention          — escalation / question signal
 *
 * Sentiment is computed via a lightweight keyword lexicon. Production deployments
 * swap this for a hosted classifier (Claude API or Bedrock).
 *
 * @author Saamarth Attray
 */
@Component
public class SlackParser implements SignalParser {

    private static final Logger log = LoggerFactory.getLogger(SlackParser.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    // Minimal stress lexicon. Words are lowercased before matching.
    private static final List<String> STRESS_TERMS = List.of(
        "broken", "down", "outage", "incident", "p0", "p1", "panic", "blocker",
        "regression", "rollback", "fire", "urgent", "asap", "critical", "stuck",
        "fail", "failure", "error", "exception", "crashed", "hotfix"
    );
    private static final List<String> QUESTION_TERMS = List.of(
        "why", "how", "anyone", "help", "what's", "wtf", "huh", "broken?"
    );

    @Override
    public SignalSource source() {
        return SignalSource.SLACK;
    }

    @Override
    public List<Signal> parse(String tenantId, String rawJson) {
        List<Signal> signals = new ArrayList<>();
        try {
            JsonNode root = MAPPER.readTree(rawJson);

            // URL verification challenge — return empty list, controller handles response.
            if (root.has("challenge")) {
                return signals;
            }

            String eventType = root.path("type").asText();
            if (!"event_callback".equals(eventType)) {
                log.debug("Ignoring non-event_callback type: {}", eventType);
                return signals;
            }

            JsonNode event = root.path("event");
            String innerType = event.path("type").asText();

            switch (innerType) {
                case "message" -> signals.addAll(parseMessage(tenantId, event));
                case "reaction_added" -> signals.add(parseReaction(tenantId, event));
                case "app_mention" -> signals.add(parseAppMention(tenantId, event));
                default -> log.debug("Slack event type not tracked: {}", innerType);
            }
        } catch (Exception e) {
            log.error("Failed to parse Slack payload", e);
        }
        return signals;
    }

    private List<Signal> parseMessage(String tenantId, JsonNode event) {
        List<Signal> out = new ArrayList<>();

        // Skip bot messages and edits to avoid double-counting.
        if (event.has("bot_id") || event.has("subtype")) {
            return out;
        }

        String channel = event.path("channel").asText();
        String user = event.path("user").asText();
        String text = event.path("text").asText("");
        String ts = event.path("ts").asText();
        Instant timestamp = parseSlackTs(ts);

        // Base message signal — tracks volume, after-hours detection happens in scoring layer.
        out.add(Signal.builder()
            .signalId(UUID.randomUUID().toString())
            .tenantId(tenantId)
            .source(SignalSource.SLACK)
            .type(SignalType.SLACK_MESSAGE)
            .actor(user)
            .target(channel)
            .timestamp(timestamp)
            .metadata(java.util.Map.of(
                "channel", channel,
                "length", String.valueOf(text.length()),
                "thread", event.path("thread_ts").asText("")
            ))
            .build());

        // Stress signal — if the message contains stress lexicon terms.
        int stressScore = computeStressScore(text);
        if (stressScore > 0) {
            out.add(Signal.builder()
                .signalId(UUID.randomUUID().toString())
                .tenantId(tenantId)
                .source(SignalSource.SLACK)
                .type(SignalType.SLACK_STRESS_INDICATOR)
                .actor(user)
                .target(channel)
                .timestamp(timestamp)
                .metadata(java.util.Map.of(
                    "channel", channel,
                    "stressScore", String.valueOf(stressScore),
                    "preview", text.length() > 80 ? text.substring(0, 80) + "…" : text
                ))
                .build());
        }

        // Question signal — for question-to-answer ratio on service channels.
        if (isQuestion(text)) {
            out.add(Signal.builder()
                .signalId(UUID.randomUUID().toString())
                .tenantId(tenantId)
                .source(SignalSource.SLACK)
                .type(SignalType.SLACK_QUESTION)
                .actor(user)
                .target(channel)
                .timestamp(timestamp)
                .metadata(java.util.Map.of("channel", channel))
                .build());
        }

        return out;
    }

    private Signal parseReaction(String tenantId, JsonNode event) {
        String reaction = event.path("reaction").asText();
        String user = event.path("user").asText();
        String channel = event.path("item").path("channel").asText();
        Instant ts = parseSlackTs(event.path("event_ts").asText());

        return Signal.builder()
            .signalId(UUID.randomUUID().toString())
            .tenantId(tenantId)
            .source(SignalSource.SLACK)
            .type(SignalType.SLACK_REACTION)
            .actor(user)
            .target(channel)
            .timestamp(ts)
            .metadata(java.util.Map.of(
                "reaction", reaction,
                "channel", channel,
                "polarity", reactionPolarity(reaction)
            ))
            .build();
    }

    private Signal parseAppMention(String tenantId, JsonNode event) {
        String user = event.path("user").asText();
        String channel = event.path("channel").asText();
        String text = event.path("text").asText("");
        Instant ts = parseSlackTs(event.path("ts").asText());

        return Signal.builder()
            .signalId(UUID.randomUUID().toString())
            .tenantId(tenantId)
            .source(SignalSource.SLACK)
            .type(SignalType.SLACK_ESCALATION)
            .actor(user)
            .target(channel)
            .timestamp(ts)
            .metadata(java.util.Map.of(
                "channel", channel,
                "stressScore", String.valueOf(computeStressScore(text))
            ))
            .build();
    }

    /** Slack timestamps are "1234567890.123456" — seconds with microsecond suffix. */
    private Instant parseSlackTs(String ts) {
        if (ts == null || ts.isBlank()) return Instant.now();
        try {
            double seconds = Double.parseDouble(ts);
            long millis = (long) (seconds * 1000);
            return Instant.ofEpochMilli(millis);
        } catch (NumberFormatException e) {
            return Instant.now();
        }
    }

    /** Count distinct stress terms in the text. Bounded so a single message can't dominate. */
    int computeStressScore(String text) {
        if (text == null || text.isBlank()) return 0;
        String lower = text.toLowerCase();
        int count = 0;
        for (String term : STRESS_TERMS) {
            if (lower.contains(term)) count++;
        }
        return Math.min(count, 5);
    }

    boolean isQuestion(String text) {
        if (text == null || text.isBlank()) return false;
        if (text.contains("?")) return true;
        String lower = text.toLowerCase();
        return QUESTION_TERMS.stream().anyMatch(lower::startsWith);
    }

    /** Slack emoji polarity bucket. Returned as a string for DynamoDB serialization. */
    private String reactionPolarity(String reaction) {
        return switch (reaction) {
            case "+1", "tada", "rocket", "white_check_mark", "heart", "fire" -> "positive";
            case "-1", "x", "warning", "rotating_light", "sob", "face_with_head_bandage" -> "negative";
            default -> "neutral";
        };
    }
}
