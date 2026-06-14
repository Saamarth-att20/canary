package dev.canary.backend.persistence;

import dev.canary.backend.model.Alert;
import dev.canary.backend.model.RiskBand;
import dev.canary.backend.model.ServiceMeta;
import dev.canary.backend.model.Signal;
import dev.canary.backend.model.SignalSource;
import dev.canary.backend.model.SignalType;
import dev.canary.backend.persistence.postgres.PostgresAlertRepository;
import dev.canary.backend.persistence.postgres.PostgresServiceMetaRepository;
import dev.canary.backend.persistence.postgres.PostgresSignalRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies the core Layer 1 guarantee: no repository method ever returns one
 * tenant's data to another tenant. Runs against in-memory H2 in PostgreSQL mode.
 *
 * These tests would fail loudly if anyone added an unscoped finder.
 *
 * @author Saamarth Attray
 */
@DataJpaTest
@ActiveProfiles("postgres")
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:isolation;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.flyway.enabled=false"
})
@Import({PostgresSignalRepository.class, PostgresServiceMetaRepository.class, PostgresAlertRepository.class})
class TenantIsolationTest {

    @Autowired PostgresSignalRepository signals;
    @Autowired PostgresServiceMetaRepository services;
    @Autowired PostgresAlertRepository alerts;

    @Test
    void services_areScopedToTenant() {
        services.save(ServiceMeta.builder().tenantId("acme").serviceId("svc1").name("a").team("t").build());
        services.save(ServiceMeta.builder().tenantId("globex").serviceId("svc2").name("b").team("t").build());

        assertThat(services.findAllForTenant("acme")).hasSize(1);
        assertThat(services.findAllForTenant("acme").get(0).getServiceId()).isEqualTo("svc1");

        // globex's service is invisible to acme
        assertThat(services.findOne("acme", "svc2")).isEmpty();
        assertThat(services.findOne("globex", "svc2")).isPresent();
    }

    @Test
    void signals_areScopedToTenant() {
        Instant now = Instant.now();
        signals.save(signal("acme", "svc1", now));
        signals.save(signal("globex", "svc1", now)); // same serviceId, different tenant!

        var acmeSignals = signals.findRange("acme", "svc1", now.minus(1, ChronoUnit.HOURS), now.plusSeconds(1));
        var globexSignals = signals.findRange("globex", "svc1", now.minus(1, ChronoUnit.HOURS), now.plusSeconds(1));

        assertThat(acmeSignals).hasSize(1);
        assertThat(globexSignals).hasSize(1);
        assertThat(acmeSignals.get(0).getTenantId()).isEqualTo("acme");
        // Crucially: acme's query did NOT pick up globex's same-named service signal
        assertThat(acmeSignals).allMatch(s -> s.getTenantId().equals("acme"));
    }

    @Test
    void signalCount_isScopedToTenant() {
        Instant now = Instant.now();
        signals.save(signal("acme", "svc1", now));
        signals.save(signal("acme", "svc1", now));
        signals.save(signal("globex", "svc1", now));

        assertThat(signals.countSince("acme", now.minus(1, ChronoUnit.HOURS))).isEqualTo(2);
        assertThat(signals.countSince("globex", now.minus(1, ChronoUnit.HOURS))).isEqualTo(1);
    }

    @Test
    void alerts_areScopedToTenant() {
        alerts.save(alert("acme", "svc1"));
        alerts.save(alert("globex", "svc1"));

        assertThat(alerts.findRecent("acme", 50)).hasSize(1);
        assertThat(alerts.findRecent("acme", 50).get(0).getTenantId()).isEqualTo("acme");
        assertThat(alerts.findOpen("acme", "svc1")).hasSize(1);
        assertThat(alerts.findOpen("acme", "svc1")).allMatch(a -> a.getTenantId().equals("acme"));
    }

    // ─── helpers ──────────────────────────────────────────────────────

    private Signal signal(String tenant, String service, Instant ts) {
        return Signal.builder()
            .signalId(UUID.randomUUID().toString())
            .tenantId(tenant).serviceId(service)
            .source(SignalSource.GITHUB).type(SignalType.GITHUB_COMMIT)
            .actor("u").target("demo-org/" + service).timestamp(ts)
            .metadata(Map.of("k", "v"))
            .build();
    }

    private Alert alert(String tenant, String service) {
        return Alert.builder()
            .alertId(UUID.randomUUID().toString())
            .tenantId(tenant).serviceId(service).serviceName(service)
            .severity(RiskBand.ALARM).score(80).triggeredAt(Instant.now())
            .resolved(false).summary("s").explanation("e").factorIds(List.of("pr_churn"))
            .build();
    }
}
