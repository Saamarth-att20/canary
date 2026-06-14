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
 * Parses GitHub webhook payloads into normalized signals.
 *
 * Handled events (X-GitHub-Event header):
 *   - pull_request (opened, closed, reopened)
 *   - pull_request_review
 *   - push (including force-push detection)
 *
 * GitHub's X-GitHub-Event header isn't passed into the parser — instead the
 * payload's own action / event fields are used so the parser is self-contained.
 *
 * @author Saamarth Attray
 */
@Component
public class GithubParser implements SignalParser {

    private static final Logger log = LoggerFactory.getLogger(GithubParser.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override
    public SignalSource source() {
        return SignalSource.GITHUB;
    }

    @Override
    public List<Signal> parse(String tenantId, String rawJson) {
        List<Signal> signals = new ArrayList<>();
        try {
            JsonNode root = MAPPER.readTree(rawJson);
            String repo = root.path("repository").path("full_name").asText("");

            if (root.has("pull_request")) {
                signals.addAll(parsePullRequest(tenantId, root, repo));
            } else if (root.has("review")) {
                signals.add(parseReview(tenantId, root, repo));
            } else if (root.has("pusher") || root.has("forced")) {
                signals.addAll(parsePush(tenantId, root, repo));
            } else {
                log.debug("GitHub event not tracked");
            }
        } catch (Exception e) {
            log.error("Failed to parse GitHub payload", e);
        }
        return signals;
    }

    private List<Signal> parsePullRequest(String tenantId, JsonNode root, String repo) {
        List<Signal> out = new ArrayList<>();
        String action = root.path("action").asText();
        JsonNode pr = root.path("pull_request");
        String author = pr.path("user").path("login").asText();
        Instant ts = parseTs(pr.path("updated_at").asText());

        SignalType type = switch (action) {
            case "opened", "reopened" -> SignalType.GITHUB_PR_OPENED;
            case "closed" -> pr.path("merged").asBoolean() ? SignalType.GITHUB_PR_MERGED : SignalType.GITHUB_PR_CLOSED;
            default -> null;
        };
        if (type == null) return out;

        out.add(Signal.builder()
            .signalId(UUID.randomUUID().toString())
            .tenantId(tenantId)
            .source(SignalSource.GITHUB)
            .type(type)
            .actor(author)
            .target(repo)
            .timestamp(ts)
            .metadata(java.util.Map.of(
                "prNumber", String.valueOf(pr.path("number").asInt()),
                "additions", String.valueOf(pr.path("additions").asInt()),
                "deletions", String.valueOf(pr.path("deletions").asInt()),
                "changedFiles", String.valueOf(pr.path("changed_files").asInt()),
                "reopened", String.valueOf("reopened".equals(action))
            ))
            .build());
        return out;
    }

    private Signal parseReview(String tenantId, JsonNode root, String repo) {
        JsonNode review = root.path("review");
        String reviewer = review.path("user").path("login").asText();
        String state = review.path("state").asText();
        Instant ts = parseTs(review.path("submitted_at").asText());

        return Signal.builder()
            .signalId(UUID.randomUUID().toString())
            .tenantId(tenantId)
            .source(SignalSource.GITHUB)
            .type(SignalType.GITHUB_PR_REVIEW)
            .actor(reviewer)
            .target(repo)
            .timestamp(ts)
            .metadata(java.util.Map.of(
                "state", state,
                "prNumber", String.valueOf(root.path("pull_request").path("number").asInt()),
                "changeRequested", String.valueOf("changes_requested".equals(state))
            ))
            .build();
    }

    private List<Signal> parsePush(String tenantId, JsonNode root, String repo) {
        List<Signal> out = new ArrayList<>();
        String pusher = root.path("pusher").path("name").asText();
        Instant now = Instant.now();
        boolean forced = root.path("forced").asBoolean();

        if (forced) {
            out.add(Signal.builder()
                .signalId(UUID.randomUUID().toString())
                .tenantId(tenantId)
                .source(SignalSource.GITHUB)
                .type(SignalType.GITHUB_FORCE_PUSH)
                .actor(pusher)
                .target(repo)
                .timestamp(now)
                .metadata(java.util.Map.of("ref", root.path("ref").asText()))
                .build());
        }

        // One commit signal per commit in the push (capped at 50 to avoid swamping).
        JsonNode commits = root.path("commits");
        int count = 0;
        if (commits.isArray()) {
            for (JsonNode commit : commits) {
                if (count++ >= 50) break;
                Instant ts = parseTs(commit.path("timestamp").asText());
                String author = commit.path("author").path("username").asText(
                    commit.path("author").path("email").asText(pusher));
                out.add(Signal.builder()
                    .signalId(UUID.randomUUID().toString())
                    .tenantId(tenantId)
                    .source(SignalSource.GITHUB)
                    .type(SignalType.GITHUB_COMMIT)
                    .actor(author)
                    .target(repo)
                    .timestamp(ts)
                    .metadata(java.util.Map.of(
                        "sha", commit.path("id").asText(),
                        "afterHours", String.valueOf(isAfterHours(ts))
                    ))
                    .build());
            }
        }
        return out;
    }

    private Instant parseTs(String iso) {
        if (iso == null || iso.isBlank()) return Instant.now();
        try {
            return Instant.parse(iso);
        } catch (DateTimeParseException e) {
            return Instant.now();
        }
    }

    /** Naive after-hours check: outside 9am-6pm UTC. The full scoring engine
     *  uses per-contributor timezone inference; this is the rough proxy
     *  carried on the signal. */
    private boolean isAfterHours(Instant ts) {
        int hourUtc = ts.atZone(java.time.ZoneOffset.UTC).getHour();
        return hourUtc < 9 || hourUtc > 18;
    }
}
