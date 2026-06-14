package dev.canary.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Canary backend — behavioral early-warning system for engineering teams.
 *
 * Ingests webhook signals from GitHub, Jira, PagerDuty, and Slack; scores each
 * tracked service on a 0-100 risk axis; opens alerts when risk crosses configured
 * thresholds and pushes them to Slack and PagerDuty.
 *
 * @author Saamarth Attray
 */
@SpringBootApplication
public class CanaryApplication {

    public static void main(String[] args) {
        SpringApplication.run(CanaryApplication.class, args);
    }
}
