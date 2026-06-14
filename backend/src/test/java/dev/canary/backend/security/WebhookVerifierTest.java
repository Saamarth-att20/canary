package dev.canary.backend.security;

import dev.canary.backend.repository.TenantSecretRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link WebhookVerifier}. Uses a fake {@link TenantSecretRepository}
 * so tests are hermetic.
 *
 * @author Saamarth Attray
 */
class WebhookVerifierTest {

    private static final String SECRET = "super-secret-shhh";
    private static final String TENANT = "tenant-1";

    private WebhookVerifier verifier;

    @BeforeEach
    void setUp() {
        TenantSecretRepository repo = new TenantSecretRepository() {
            @Override public Optional<String> githubSecret(String t)    { return Optional.of(SECRET); }
            @Override public Optional<String> jiraSecret(String t)      { return Optional.of(SECRET); }
            @Override public Optional<String> pagerDutySecret(String t) { return Optional.of(SECRET); }
            @Override public Optional<String> slackSecret(String t)     { return Optional.of(SECRET); }
        };
        verifier = new WebhookVerifier(repo);
    }

    @Test
    void verifyGithub_correctSignature_returnsTrue() {
        String body = "{\"action\":\"opened\"}";
        String sig = "sha256=" + hmac(SECRET, body);
        assertThat(verifier.verifyGithub(TENANT, sig, body)).isTrue();
    }

    @Test
    void verifyGithub_wrongSignature_returnsFalse() {
        String body = "{\"action\":\"opened\"}";
        String sig = "sha256=" + hmac("WRONG", body);
        assertThat(verifier.verifyGithub(TENANT, sig, body)).isFalse();
    }

    @Test
    void verifyGithub_missingSignature_returnsFalse() {
        assertThat(verifier.verifyGithub(TENANT, null, "{}")).isFalse();
    }

    @Test
    void verifyGithub_malformedHeader_returnsFalse() {
        assertThat(verifier.verifyGithub(TENANT, "md5=abc", "{}")).isFalse();
    }

    @Test
    void verifyJira_correctSecret_returnsTrue() {
        assertThat(verifier.verifyJira(TENANT, SECRET)).isTrue();
    }

    @Test
    void verifyJira_wrongSecret_returnsFalse() {
        assertThat(verifier.verifyJira(TENANT, "wrong")).isFalse();
    }

    @Test
    void verifyPagerDuty_acceptsAnyMatchingV1() {
        String body = "{\"incident\":\"i1\"}";
        String good = hmac(SECRET, body);
        String header = "v1=deadbeef,v1=" + good;
        assertThat(verifier.verifyPagerDuty(TENANT, header, body)).isTrue();
    }

    @Test
    void verifyPagerDuty_rejectsWhenAllSignaturesWrong() {
        assertThat(verifier.verifyPagerDuty(TENANT, "v1=aaa,v1=bbb", "{}")).isFalse();
    }

    @Test
    void verifySlack_correctSignatureAndFreshTimestamp_returnsTrue() {
        long ts = Instant.now().getEpochSecond();
        String body = "{\"event\":{}}";
        String basestring = "v0:" + ts + ":" + body;
        String sig = "v0=" + hmac(SECRET, basestring);
        assertThat(verifier.verifySlack(TENANT, sig, String.valueOf(ts), body)).isTrue();
    }

    @Test
    void verifySlack_staleTimestamp_returnsFalse() {
        long ts = Instant.now().minusSeconds(600).getEpochSecond();
        String body = "{\"event\":{}}";
        String basestring = "v0:" + ts + ":" + body;
        String sig = "v0=" + hmac(SECRET, basestring);
        assertThat(verifier.verifySlack(TENANT, sig, String.valueOf(ts), body)).isFalse();
    }

    @Test
    void extractSlackChallenge_returnsChallengeWhenPresent() {
        String body = "{\"type\":\"url_verification\",\"challenge\":\"abc123\"}";
        assertThat(verifier.extractSlackChallenge(body)).isEqualTo("abc123");
    }

    @Test
    void extractSlackChallenge_returnsNullForRegularEvent() {
        String body = "{\"type\":\"event_callback\"}";
        assertThat(verifier.extractSlackChallenge(body)).isNull();
    }

    private String hmac(String secret, String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
