# Signals

What each integration emits, and how the raw events map to scoring factors.

## GitHub

| Event                  | Signal types emitted              | Feeds factor(s)                          |
|------------------------|-----------------------------------|------------------------------------------|
| `pull_request.opened`  | `GITHUB_PR_OPENED`                | `pr_churn`, `commit_velocity`            |
| `pull_request.closed`  | `GITHUB_PR_CLOSED`, `GITHUB_PR_MERGED` | `pr_churn`, `review_depth`          |
| `pull_request_review`  | `GITHUB_PR_REVIEW`                | `review_depth`                           |
| `push` (with force)    | `GITHUB_FORCE_PUSH`               | `pr_churn`                               |
| `push`                 | `GITHUB_COMMIT`                   | `commit_velocity`, `after_hours`         |

After-hours detection uses the per-contributor inferred timezone (UTC-shifted from their typical commit clock).

## Jira

| Event                | Signal types emitted          | Feeds factor(s)         |
|----------------------|-------------------------------|-------------------------|
| `issue_created`      | `JIRA_ISSUE_CREATED`          | `commit_velocity` (inv) |
| `issue_updated` (status → reopened) | `JIRA_ISSUE_REOPENED` | `jira_thrash`           |
| `issue_updated` (status transition) | `JIRA_ISSUE_TRANSITION` | `jira_thrash`         |
| `issue_resolved`     | `JIRA_ISSUE_RESOLVED`         | `jira_thrash`           |

`jira_thrash` is computed as `reopened_count / resolved_count` over the rolling window.

## PagerDuty

| Event                            | Signal types emitted              | Feeds factor(s) |
|----------------------------------|-----------------------------------|-----------------|
| `incident.triggered`             | `PAGERDUTY_INCIDENT_TRIGGERED`    | `oncall_load`   |
| `incident.acknowledged`          | `PAGERDUTY_INCIDENT_ACKNOWLEDGED` | `oncall_load`   |
| `incident.resolved`              | `PAGERDUTY_INCIDENT_RESOLVED`     | `oncall_load`   |

`oncall_load` = incidents handled / on-call engineers in the rotation window.

## Slack

| Event                              | Signal types emitted          | Feeds factor(s)                       |
|------------------------------------|-------------------------------|---------------------------------------|
| `message` (channel)                | `SLACK_MESSAGE`               | `after_hours`                         |
| `message` with stress lexicon hit  | `SLACK_STRESS_INDICATOR`      | `slack_sentiment`                     |
| `message` matching question heuristic | `SLACK_QUESTION`           | `slack_sentiment`                     |
| `reaction_added`                   | `SLACK_REACTION`              | `slack_sentiment` (polarity weighted) |
| `app_mention`                      | `SLACK_ESCALATION`            | `slack_sentiment`                     |

### Stress lexicon

The default lexicon (case-insensitive substring match, capped at 5 per message so one panic-poster can't dominate a window):

```
broken, down, outage, incident, p0, p1, panic, blocker, regression,
rollback, fire, urgent, asap, critical, stuck, fail, failure, error,
exception, crashed, hotfix
```

Tenants can override the lexicon in `TenantConfig.slackLexicon`. Production deployments will swap this for a hosted classifier (Claude API or Bedrock) once enough labeled data exists.

### Polarity buckets

```
positive: +1, tada, rocket, white_check_mark, heart, fire
negative: -1, x, warning, rotating_light, sob, face_with_head_bandage
neutral:  everything else
```

## Service resolution

Each signal carries a `target` field set by the parser (GitHub repo, Jira project key, PagerDuty service id, Slack channel id). The `ServiceResolver` looks this up in the `ServiceMappings` table to find the canonical Canary service id. Unmapped signals are bucketed under `unassigned` and remain searchable but don't pollute any service's score.
