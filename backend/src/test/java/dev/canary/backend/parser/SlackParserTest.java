package dev.canary.backend.parser;

import dev.canary.backend.model.Signal;
import dev.canary.backend.model.SignalSource;
import dev.canary.backend.model.SignalType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link SlackParser}.
 *
 * @author Saamarth Attray
 */
class SlackParserTest {

    private final SlackParser parser = new SlackParser();

    @Test
    void source_isSlack() {
        assertThat(parser.source()).isEqualTo(SignalSource.SLACK);
    }

    @Test
    void parse_urlVerificationChallenge_returnsEmpty() {
        String body = """
            { "type":"url_verification", "challenge":"abc123", "token":"xyz" }
            """;
        assertThat(parser.parse("tenant-1", body)).isEmpty();
    }

    @Test
    void parse_plainMessage_emitsBaseSignal() {
        String body = messageEvent("U123", "C456", "deploying the new version", "1700000000.000100");
        List<Signal> signals = parser.parse("tenant-1", body);

        assertThat(signals).hasSize(1);
        Signal sig = signals.get(0);
        assertThat(sig.getType()).isEqualTo(SignalType.SLACK_MESSAGE);
        assertThat(sig.getActor()).isEqualTo("U123");
        assertThat(sig.getTarget()).isEqualTo("C456");
        assertThat(sig.getTenantId()).isEqualTo("tenant-1");
    }

    @Test
    void parse_stressfulMessage_emitsStressIndicator() {
        String body = messageEvent("U123", "C456",
            "payments is BROKEN, we have an outage, rolling back asap", "1700000000.000200");
        List<Signal> signals = parser.parse("tenant-1", body);

        assertThat(signals)
            .extracting(Signal::getType)
            .contains(SignalType.SLACK_STRESS_INDICATOR);

        Signal stress = signals.stream()
            .filter(s -> s.getType() == SignalType.SLACK_STRESS_INDICATOR)
            .findFirst().orElseThrow();
        assertThat(stress.getMetadata()).containsKey("stressScore");
        assertThat(Integer.parseInt(stress.getMetadata().get("stressScore"))).isGreaterThanOrEqualTo(3);
    }

    @Test
    void parse_question_emitsQuestionSignal() {
        String body = messageEvent("U123", "C456", "is anyone seeing errors in prod?", "1700000000.000300");
        List<Signal> signals = parser.parse("tenant-1", body);

        assertThat(signals)
            .extracting(Signal::getType)
            .contains(SignalType.SLACK_QUESTION);
    }

    @Test
    void parse_botMessage_isIgnored() {
        String body = """
            {
              "type":"event_callback",
              "event": {
                "type":"message",
                "bot_id":"B123",
                "text":"automated post",
                "channel":"C456",
                "ts":"1700000000.000400"
              }
            }""";
        assertThat(parser.parse("tenant-1", body)).isEmpty();
    }

    @Test
    void parse_reaction_emitsReactionSignal() {
        String body = """
            {
              "type":"event_callback",
              "event": {
                "type":"reaction_added",
                "user":"U123",
                "reaction":"rotating_light",
                "item": {"channel":"C456"},
                "event_ts":"1700000000.000500"
              }
            }""";
        List<Signal> signals = parser.parse("tenant-1", body);

        assertThat(signals).hasSize(1);
        assertThat(signals.get(0).getType()).isEqualTo(SignalType.SLACK_REACTION);
        assertThat(signals.get(0).getMetadata()).containsEntry("polarity", "negative");
    }

    @Test
    void parse_appMention_emitsEscalation() {
        String body = """
            {
              "type":"event_callback",
              "event": {
                "type":"app_mention",
                "user":"U123",
                "channel":"C456",
                "text":"<@CANARY> we have a critical issue",
                "ts":"1700000000.000600"
              }
            }""";
        List<Signal> signals = parser.parse("tenant-1", body);

        assertThat(signals).hasSize(1);
        assertThat(signals.get(0).getType()).isEqualTo(SignalType.SLACK_ESCALATION);
    }

    @Test
    void computeStressScore_isBounded() {
        // 10 stress terms should still cap at 5
        String text = "broken down outage incident p0 p1 panic blocker regression rollback";
        assertThat(parser.computeStressScore(text)).isEqualTo(5);
    }

    @Test
    void computeStressScore_zeroForNeutralText() {
        assertThat(parser.computeStressScore("lunch was great today")).isZero();
        assertThat(parser.computeStressScore("")).isZero();
        assertThat(parser.computeStressScore(null)).isZero();
    }

    @Test
    void isQuestion_recognizesQuestionMark() {
        assertThat(parser.isQuestion("anyone there?")).isTrue();
    }

    @Test
    void isQuestion_recognizesLeadingQuestionWord() {
        assertThat(parser.isQuestion("why is this happening")).isTrue();
    }

    @Test
    void isQuestion_falseForStatements() {
        assertThat(parser.isQuestion("deploying now")).isFalse();
    }

    @Test
    void parse_garbageJson_logsAndReturnsEmpty() {
        assertThat(parser.parse("tenant-1", "{ not valid json")).isEmpty();
    }

    private String messageEvent(String user, String channel, String text, String ts) {
        return String.format("""
            {
              "type":"event_callback",
              "event": {
                "type":"message",
                "user":"%s",
                "channel":"%s",
                "text":"%s",
                "ts":"%s"
              }
            }""", user, channel, text.replace("\"", "\\\""), ts);
    }
}
