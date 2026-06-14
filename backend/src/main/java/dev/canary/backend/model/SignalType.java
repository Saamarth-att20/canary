package dev.canary.backend.model;

/**
 * Fine-grained event type derived from the source payload.
 * Used by scoring factors to filter the signal stream.
 *
 * @author Saamarth Attray
 */
public enum SignalType {
    // GitHub
    GITHUB_PR_OPENED,
    GITHUB_PR_MERGED,
    GITHUB_PR_CLOSED,
    GITHUB_PR_REVIEW,
    GITHUB_COMMIT,
    GITHUB_FORCE_PUSH,

    // Jira
    JIRA_ISSUE_CREATED,
    JIRA_ISSUE_REOPENED,
    JIRA_ISSUE_TRANSITION,
    JIRA_ISSUE_RESOLVED,

    // PagerDuty
    PAGERDUTY_INCIDENT_TRIGGERED,
    PAGERDUTY_INCIDENT_ACKNOWLEDGED,
    PAGERDUTY_INCIDENT_RESOLVED,

    // Slack
    SLACK_MESSAGE,
    SLACK_REACTION,
    SLACK_STRESS_INDICATOR,
    SLACK_QUESTION,
    SLACK_ESCALATION
}
