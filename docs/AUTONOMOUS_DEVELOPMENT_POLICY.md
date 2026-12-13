# Jarvis Autonomous Development Policy

Status: policy baseline only. This document does not enable an autonomous coding agent, grant new GitHub permissions, create secrets, or schedule background execution.

## Goal

Jarvis should progressively help maintain and develop its own Android project through GitHub, using a persistent, ordered backlog and verifiable delivery evidence. The Android app itself is not assumed to run GitHub development jobs in the background.

## Operating model

1. Keep the product scope in `docs/MASTER_FUTURE_FEATURES.md` and delivery order in `docs/JARVIS_V0.2.0_ROADMAP.md`.
2. Work one reviewable implementation slice at a time. Each slice must name its scope, acceptance criteria, tests, security impact, and rollback path.
3. Develop only on a dedicated feature branch. Never push autonomous changes directly to `master`.
4. Open or update a pull request for every implementation slice. PRs must explain changed behavior, tests run, known limitations, and any manual device checks still required.
5. Run build, unit tests, lint, instrumentation, dependency/security checks as applicable. A skipped, cancelled, timed-out, or still-running check is not a pass.
6. Report exact commit SHA, PR URL, CI run URL/status, artifacts, and remaining risks. Never claim physical-device validation based on emulator CI.

## Permission boundary

### Allowed after separately configured least-privilege access

- Read repository source, issues, pull requests, workflow results, and documentation.
- Create feature branches and commits on those branches.
- Create/update issues and pull requests.
- Run repository CI workflows that require read-only repository access.
- Upload build/test artifacts produced by trusted workflows.

### Always approval-gated

- Merge any pull request.
- Push directly to `master` or change default-branch settings.
- Publish a release or create/rotate release-signing credentials.
- Change repository permissions, branch protection, Actions secrets/variables, environments, or security settings.
- Add third-party actions, external services, paid APIs, or new network/data-sharing behavior.
- Change sensitive phone-control behavior, permission prompts, data retention, encryption, or handling of user content.
- Execute destructive database migrations or remove user data.

### Prohibited

- Store tokens, API keys, signing keys, passwords, or personal credentials in source, logs, artifacts, or prompts.
- Bypass Android permission, foreground-service, accessibility, or OEM security restrictions.
- Treat CI success as proof of real-device microphone, wake-word, Hindi recognition, Accessibility, WhatsApp, or phone-control behavior.
- Self-approve or self-merge changes.

## Automation stages

### Stage 0 — manual, review-first (current)

Use the connected GitHub integration to inspect, prepare branch changes, and open PRs. A human reviews and merges. No unattended code generation is active.

### Stage 1 — scheduled repository health reporting

A scheduled workflow may read repository state and report stale PRs, failed CI, dependency alerts, and roadmap progress. It must use read-only permissions and must not modify source code, merge PRs, publish releases, or access secrets.

### Stage 2 — supervised AI implementation

Only after a separate design/security review, an AI coding runner may receive a narrowly scoped issue and create a feature branch/PR. It must have no write access to the default branch, no release secrets, no permission to merge, and bounded runtime/cost. External model credentials, if any, must be stored as protected secrets and their cost/data handling disclosed.

### Stage 3 — expanded automation

Any broader automation requires explicit owner approval, documented threat model, least-privilege tokens, protected branches, mandatory CI/review gates, audit logs, and a tested rollback plan. Auto-merge and auto-release remain disabled by default.

## Required PR checklist

- [ ] Scope matches one approved roadmap item.
- [ ] No unrelated formatting/refactor churn.
- [ ] Unit tests and lint pass on the exact head commit.
- [ ] Instrumentation passes, or the failure/limitation is explicitly documented.
- [ ] Security/privacy and Android permission behavior reviewed.
- [ ] User-visible states and failure handling are implemented.
- [ ] Documentation and release notes are updated where relevant.
- [ ] Physical-device checks are listed separately and not falsely marked complete.
- [ ] A human reviewer approves before merge.

## Current project priorities

Follow the existing P0/P1/P2 ordering in `docs/JARVIS_V0.2.0_ROADMAP.md`. The immediate priority is to complete and review the current PR/CI evidence, then resolve P0 safety and correctness gaps before enabling any scheduled or AI-driven source changes.

## Truthful capability statement

A GitHub Actions schedule can run while the chat and Android app are closed, but a schedule alone cannot write good code. AI-driven implementation additionally needs a configured coding model/runner, protected credentials, bounded permissions, and monitoring. A ChatGPT conversation does not continue executing after it is closed. Do not describe Jarvis as autonomous until an end-to-end scheduled run has been configured, tested, and audited.
