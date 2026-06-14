package dev.canary.backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * Thread pool used by {@code @Async} methods. The ingestion service uses this so the
 * webhook controller can return 202 immediately and the parse/persist happens off
 * the request thread.
 *
 * Sized for webhook bursts during deploys, when 4 sources can each push hundreds of
 * events in a few seconds.
 *
 * @author Saamarth Attray
 */
@Configuration
@EnableAsync
@EnableScheduling
public class AsyncConfig {

    @Bean(name = "ingestionExecutor")
    public Executor ingestionExecutor() {
        ThreadPoolTaskExecutor exec = new ThreadPoolTaskExecutor();
        exec.setCorePoolSize(8);
        exec.setMaxPoolSize(32);
        exec.setQueueCapacity(500);
        exec.setThreadNamePrefix("ingest-");
        exec.setRejectedExecutionHandler((r, e) -> {
            // Don't drop signals silently — log and let the SQS dead-letter
            // queue catch the retry. The repository layer is idempotent on signalId.
            org.slf4j.LoggerFactory.getLogger(AsyncConfig.class)
                .warn("Ingestion queue saturated, dropping task");
        });
        exec.initialize();
        return exec;
    }
}
