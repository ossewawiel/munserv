---
issue: 261
story: TD261
title: "State classes initialise in any order without a null or a deadlock"
platform: backend
status: completed
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/issues/domain, backend/src/main/kotlin/com/munserv/auth/domain, backend/src/test/kotlin/com/munserv/shared/domain]
ui: false
user_facing: false
eyeball_exempt: []
design_canvas: ""
design_artboards: []
design_approved: false
created_by: investigator
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/issues/domain/IssueState.kt
  - backend/src/main/kotlin/com/munserv/auth/domain/MemberStatus.kt
  - backend/src/test/kotlin/com/munserv/shared/domain/SealedStateInitialisationTest.kt
tests_added:
  - backend/src/test/kotlin/com/munserv/shared/domain/SealedStateInitialisationTest.kt
---

# TD261 · State classes initialise in any order without a null or a deadlock (Backend)

Read `domain/README.md` (terms: issue state, member). This handoff is complete on its own; the evidence is in `261-sealed-state-initialisation-investigation.md`. Title `fix(backend): build state lists lazily (#261)`; the PR body says `Plan step: none` and `Closes #261`.

## Outcome
The full test suite no longer fails at random on `IssueStateTest`, and two first requests at the same moment cannot block each other on a state class.

## Acceptance criteria
The issue has no checklist; these come from its text and from the search for the same pattern.
- [ ] AC1: `IssueState.entries` holds the seven states and no null, whichever state object the JVM initialises first.
- [ ] AC2: No state object of `IssueState`, `MemberStatus`, `BootstrapStatus` or `PodSetupStatus` builds a collection of other states while its class initialises.
- [ ] AC3: A test proves both for every state object as the first one, with a result that does not depend on test order.

## Visual (ui stories only)
None.

## Contract
None. `specs/contracts/openapi.json` stays as it is.

## Steps
Why: the JVM initialises a superclass before its subclass. When `IssueState.Reported` is touched first, `IssueState` initialises, and its `entries` list reads `Reported.INSTANCE` before it is assigned. The list keeps that null for the life of the JVM. `MemberStatus` has a cycle too: `Active` and `Suspended` each build a set that needs the other. It never yields a null, but two threads that start from opposite ends deadlock. `by lazy` breaks both cycles, and `IssueState.allowedTransitions` already uses it.

1. `backend/src/test/kotlin/com/munserv/shared/domain/SealedStateInitialisationTest.kt` (new, plain JUnit, no Spring): write it first. A class initialises once per class loader, so each case uses a fresh one:
   ```kotlin
   private fun freshLoader(): URLClassLoader =
       URLClassLoader(
           listOf(IssueState::class.java, Unit::class.java)
               .map { it.protectionDomain.codeSource.location }
               .toTypedArray(),
           ClassLoader.getPlatformClassLoader(),
       )
   ```
   The parent must be the platform loader; with the default parent the classes come back already initialised and the test proves nothing. Close each loader with `use`. The cases are class names from `@MethodSource` functions (`@JvmStatic`, in the companion): the `declaredClasses` of the sealed class that extend it and declare an `INSTANCE` field. Two `@ParameterizedTest`s:
   - `` `should list no null entry when this state initialises first` ``, for the 7 `IssueState` objects: `Class.forName(name, true, loader)`, then read the `Companion` field of `IssueState` from the same loader and call `getEntries` by reflection. The list has 7 elements and `shouldNotContain(null)`.
   - `` `should hold no other state in a static field when this state initialises` ``, for the objects of all four sealed classes: `Class.forName(name, true, loader)`, then look at the static `declaredFields` of that class and its superclass (`isAccessible = true`). No field may hold a non-empty `Collection`; collect the offenders as `class.field` and assert `shouldBeEmpty()`, so a failure names the field.

   Run it before step 2. Today 17 of its 22 cases fail, on every run: all 7 of the first test, and 10 of 15 in the second (7 `IssueState`, then `MemberStatus` `Active`, `PendingApproval` and `Suspended`).
2. `backend/src/main/kotlin/com/munserv/issues/domain/IssueState.kt`: change `entries` to `val entries: List<IssueState> by lazy { listOf(...) }`, same order. Test: the 14 `IssueState` cases pass.
3. `backend/src/main/kotlin/com/munserv/auth/domain/MemberStatus.kt`: change `allowedTransitions` of `PendingApproval`, `Active` and `Suspended` to `by lazy { setOf(...) }`. Leave `Deleted` with `emptySet()`. Test: all 22 cases pass, and `MemberStatusTest` and `IssueStateTest` still pass unchanged.

## Do not
- Do not fix it by touching a class early (an `init` block, a test base class, a fixed test order); that hides the order instead of removing it.
- Do not filter nulls out of `entries` or make its element type nullable.
- Do not use `LazyThreadSafetyMode.NONE` or `PUBLICATION`; the default is right here.
- Do not turn the sealed classes into enums and do not change any transition.
- Do not change `BootstrapStatus` or `PodSetupStatus`; they have no cycle and are in the test as a guard.
- Do not write a test that races two threads; it can pass by luck. The static field check covers the same cause every time.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
test -z "$(git diff --name-only origin/master -- specs/contracts backend/src/main/resources)"
cd backend && ./gradlew ktlintCheck test && ./gradlew build -x test
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.
