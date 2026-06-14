package dev.canary.backend.bootstrap;

import dev.canary.backend.model.RiskScore;
import dev.canary.backend.model.ServiceMeta;
import dev.canary.backend.model.SignalSource;
import dev.canary.backend.repository.RiskScoreRepository;
import dev.canary.backend.repository.ServiceMappingRepository;
import dev.canary.backend.repository.ServiceMetaRepository;
import dev.canary.backend.scoring.FactorCatalog;
import dev.canary.backend.scoring.FactorScore;
import dev.canary.backend.service.TenantDirectory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

/**
 * Seeds a demo dataset on startup: a "demo" tenant, 12 services across teams,
 * 30 days of historical risk scores, integration→service mappings, and a dev
 * webhook secret per source.
 *
 * Active under the {@code local} and {@code postgres} profiles. On Postgres it
 * is idempotent — if the demo tenant already has services, it does nothing, so
 * your data survives restarts (the whole point of Layer 1).
 *
 * Deterministic: same seed → identical dataset.
 *
 * @author Saamarth Attray
 */
@Component
@Profile({"local", "postgres"})
public class DataBootstrap {

    private static final Logger log = LoggerFactory.getLogger(DataBootstrap.class);
    private static final String TENANT = "demo";
    private static final String DEV_SECRET = "dev-secret";

    private final ServiceMetaRepository serviceRepo;
    private final RiskScoreRepository scoreRepo;
    private final ServiceMappingRepository mappings;
    private final TenantDirectory tenants;
    private final FactorCatalog catalog;
    private final org.springframework.beans.factory.ObjectProvider<dev.canary.backend.bootstrap.TenantProvisioner> provisioner;

    public DataBootstrap(
        ServiceMetaRepository serviceRepo,
        RiskScoreRepository scoreRepo,
        ServiceMappingRepository mappings,
        TenantDirectory tenants,
        FactorCatalog catalog,
        org.springframework.beans.factory.ObjectProvider<dev.canary.backend.bootstrap.TenantProvisioner> provisioner
    ) {
        this.serviceRepo = serviceRepo;
        this.scoreRepo = scoreRepo;
        this.mappings = mappings;
        this.tenants = tenants;
        this.catalog = catalog;
        this.provisioner = provisioner;
    }

    /** When false (set in production), no demo tenant/data is created. */
    @org.springframework.beans.factory.annotation.Value("${canary.seed-demo-data:true}")
    private boolean seedDemoData;

    @EventListener(ApplicationReadyEvent.class)
    public void seed() {
        if (!seedDemoData) {
            log.info("Demo data seeding disabled (canary.seed-demo-data=false) — starting clean.");
            return;
        }
        tenants.register(TENANT);

        // Idempotency: if the demo tenant already has services (Postgres restart),
        // don't re-seed — the data persisted, which is the point of Layer 1.
        if (!serviceRepo.findAllForTenant(TENANT).isEmpty()) {
            log.info("Demo tenant already provisioned — skipping seed.");
            return;
        }

        // Provision the tenant row + dev webhook secrets when a provisioner is
        // present (postgres profile). In-memory profile has no provisioner bean.
        TenantProvisioner p = provisioner.getIfAvailable();
        if (p != null) {
            p.provision(TENANT, "Demo Tenant", DEV_SECRET);
        }

        List<ServiceSeed> seeds = List.of(
            new ServiceSeed("svc_001", "payments-api",     "payments",   82),
            new ServiceSeed("svc_002", "auth-gateway",     "platform",   71),
            new ServiceSeed("svc_003", "ledger-core",      "payments",   64),
            new ServiceSeed("svc_004", "notifications",    "growth",     52),
            new ServiceSeed("svc_005", "reports-worker",   "data",       47),
            new ServiceSeed("svc_006", "checkout-web",     "commerce",   38),
            new ServiceSeed("svc_007", "search-indexer",   "discovery",  31),
            new ServiceSeed("svc_008", "webhook-router",   "platform",   28),
            new ServiceSeed("svc_009", "image-pipeline",   "media",      22),
            new ServiceSeed("svc_010", "analytics-stream", "data",       19),
            new ServiceSeed("svc_011", "admin-console",    "internal",   14),
            new ServiceSeed("svc_012", "docs-site",        "internal",    8)
        );

        for (int i = 0; i < seeds.size(); i++) {
            ServiceSeed s = seeds.get(i);
            ServiceMeta meta = ServiceMeta.builder()
                .tenantId(TENANT)
                .serviceId(s.id())
                .name(s.name())
                .team(s.team())
                .description(s.team() + " team service")
                .build();
            serviceRepo.save(meta);

            // Map plausible external ids to each service so a curl-test webhook
            // routes to the right place. A real onboarding flow does this from the UI.
            mappings.register(TENANT, SignalSource.GITHUB,    "demo-org/" + s.name(), s.id());
            mappings.register(TENANT, SignalSource.JIRA,      s.name().toUpperCase().replace("-", ""), s.id());
            mappings.register(TENANT, SignalSource.PAGERDUTY, "PD-" + s.id(),         s.id());
            mappings.register(TENANT, SignalSource.SLACK,     "C-" + s.id(),          s.id());

            // 30 days of synthetic history (daily points) so the trend chart shows
            // something immediately. Drifts toward the target score with noise.
            generateHistory(s, 30, i);
        }

        log.info("Bootstrap complete: seeded {} services for tenant '{}'", seeds.size(), TENANT);
    }

    private void generateHistory(ServiceSeed seed, int days, int idx) {
        Random rng = new Random(1000L + idx * 37L);
        Instant now = Instant.now();
        for (int d = days - 1; d >= 0; d--) {
            double t = 1.0 - ((double) d / (days - 1));
            double drift = 30 + (seed.targetScore() - 30) * Math.pow(t, 1.8);
            double noise = (rng.nextDouble() - 0.5) * 12;
            int overall = Math.max(0, Math.min(100, (int) Math.round(drift + noise)));

            List<FactorScore> factors = catalog.all().values().stream()
                .map(def -> {
                    double factorNoise = (rng.nextDouble() - 0.5) * 30;
                    int value = (int) Math.max(0, Math.min(100,
                        overall * (0.6 + (seed.targetScore() / 100.0) * 0.4) + factorNoise * (1 - def.getWeight())));
                    double z = (value - 50.0) / 18.0;
                    return FactorScore.builder()
                        .factorId(def.getId())
                        .value(value)
                        .zScore(Math.round(z * 100.0) / 100.0)
                        .build();
                })
                .collect(Collectors.toList());

            scoreRepo.save(RiskScore.builder()
                .tenantId(TENANT)
                .serviceId(seed.id())
                .computedAt(now.minus(d, ChronoUnit.DAYS))
                .overallScore(overall)
                .factors(factors)
                .build());
        }
    }

    private record ServiceSeed(String id, String name, String team, int targetScore) {}
}
