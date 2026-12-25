# Investigation: IssueState.entries can hold a null

**Issue:** #261
**Date:** 2026-12-25
**Platforms:** Backend only
**Handoff:** `261-TD261-sealed-state-initialisation-backend.md`

## Problem

`IssueStateTest > isClosed should be inverse of isOpen` sometimes fails with an NPE on a null entry (`IssueStateTest.kt:199`). A rerun passes. The issue counts at least three lost suite runs in one day.

## Steps taken

1. Read all four sealed classes with state objects, and searched the sealed interfaces for the same pattern.
2. In a scratch copy of the backend, loaded each state class first in a fresh class loader and read `entries` and `allowedTransitions` by reflection.
3. Raced two threads that initialise two related classes at the same moment, in fresh class loaders.
4. Applied the fix in the scratch copy and repeated steps 2 and 3.

## Evidence

The null is deterministic once the first class is fixed. It is always the state that initialised first:

| First class | `IssueState.entries` today |
|---|---|
| `Reported` | `[null, Confirmed, InProgress, Fixed, Rejected, Reopened, Closed]` |
| `Confirmed` | `[Reported, null, InProgress, Fixed, Rejected, Reopened, Closed]` |
| the other five | the same, with the null in their own place |

The race, with two threads released by a barrier:

| Threads initialise | Today | With `by lazy` |
|---|---|---|
| `IssueState.Reported` and `IssueState` | stuck in 5 of 5 tries | stuck in 0 of 300 |
| `MemberStatus.Active` and `MemberStatus.Suspended` | stuck in 5 of 5 tries | stuck in 0 of 300 |

"Stuck" means that a thread had not finished after 1.5 seconds. The probe stopped at five.

## Root cause

`IssueState.kt:116` builds `entries` while `IssueState` initialises. The JVM initialises a superclass before its subclass, so when a state object is touched first, the list reads that object's `INSTANCE` before it is assigned and keeps the null.

## The same pattern in the other sealed state classes

| Class | Cycle | Result today |
|---|---|---|
| `IssueState` | `entries` needs every subclass; every subclass needs `IssueState` | Null entry; deadlock between two threads |
| `MemberStatus` (`MemberStatus.kt:19,25`) | `Active` builds a set with `Suspended`, and `Suspended` one with `Active` | No null in any order; deadlock between two threads |
| `BootstrapStatus` | none | Correct |
| `PodSetupStatus` | none | Correct |

`MemberStatus.PendingApproval` also builds its set early. It is on no cycle alone, but it starts `Active`, so it gets the same change. The sealed interfaces (`*Result`, `PhotoActor`) hold no list of their own variants. Kotlin enums build `entries` safely.

## Effect in production

- **The null:** none today. Only `IssueStateTest` reads `IssueState.entries`.
- **The deadlock:** possible, not observed. Two requests must initialise the two classes at the same moment, for example the first requests after a start. The window is very short, but the threads never recover and every later request that needs the class waits too, until a restart.

## Fix approach

`by lazy` on `IssueState.entries` and on the three non-empty `MemberStatus.allowedTransitions`. `IssueState.allowedTransitions` already does this. One handoff covers both, because the fix is the same.

The failing test is deterministic. Each case picks the first class in its own class loader, so test order has no influence. For the deadlock, the test checks the cause, a static field that already holds other states, and does not race threads. On today's code 17 of its 22 cases fail; with the fix all pass.

## Risk

- **Low.** The values and the transitions do not change.
- The test must use the platform class loader as the parent. With the default parent it would see classes that are already initialised and pass on broken code.
