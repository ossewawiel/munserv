# ADR-008: One pod per deployment

**Date:** 2026-11-30
**Status:** Accepted

## Context
Admin login and bootstrap read the oldest `pods` row as "the current pod" and called it an MVP shortcut. Nothing stopped a second row, so the rule was implicit.

## Decision
A deployment holds exactly one pod. The unique index `uq_pods_single_pod` (migration V038) refuses a second `pods` row. Code reads the pod with `PodRepository.findCurrent()`.

## Consequences
✅ Login and bootstrap need no pod id; the database guarantees which pod they mean.
✅ The rule is named in code and schema, not hidden in an "MVP" comment.
⚠️ Multi-pod (listed under "After v1" in `specs/requirements/v1.md`) needs a new ADR that supersedes this one, a pod id on login and bootstrap, and dropping `uq_pods_single_pod`.
