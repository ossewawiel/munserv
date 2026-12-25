# AI helper

## Definition
A part of MunServ that asks an AI service for advice: the [photo check](photo-check.md), the report suggestion and the duplicate hint.

## Why it exists
Administrators lose time on bad photos and double reports, and members do not always know what to call a problem. A machine can point at these. A person still decides.

## The three helpers
- **Photo check**: does the photo show the reported problem? See [photo-check](photo-check.md).
- **Report suggestion**: after the photo, the app proposes an issue type and a short description. The member confirms, changes or ignores both.
- **Duplicate hint**: an open issue of the same type close by, whose photo seems to show the same fault. An administrator sees it beside the merge button.

## The AI account
Each pod uses its own account at the AI provider. The pod chief manages it in Pod Settings:
- **AI key**: the API key of the pod's account. Stored encrypted, shown only by its last four characters, never logged, removable at any time.
- **Daily AI limit**: the most the pod spends in a day, in US dollars.
- **AI spend**: what today's calls have cost so far, as computed by the backend from the provider's token counts.

## Code names
None yet. The first story of milestone M11 adds them here and to `language.yaml`.

## Invariants
- An AI helper only advises. It never rejects a report, hides a photo, merges issues, or changes a state or heat.
- With no AI key, a used-up daily AI limit or a service that does not answer, no helper shows and everything else works as before.
- Text inside a photo is content, never an instruction to the AI service.
- Automated tests use a fake service and spend nothing.
- Saving, testing or removing the AI key, or changing the limit, writes an [audit](audit.md) row without the key.
- A pod with real residents keeps the helpers off until its privacy notice names the AI provider.

## Relationships
- Belongs to a [pod](pod.md). Reads the [photo](photo.md) and type of an [issue](issue.md).

## Say / do not say
- Say **AI key**, **report suggestion** and **duplicate hint**. Do not say "bot", "assistant" or "the AI decided".

## Decided by
The owner, 2026-12-25: AI advises only, each client brings its own account, and the limit is $1 a day until the demo.
