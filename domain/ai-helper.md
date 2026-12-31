# AI helper

## Definition
A part of MunServ that asks an AI service for advice: the [photo check](photo-check.md), the report suggestion and the duplicate hint.

## Why it exists
Administrators lose time on bad photos and double reports, and members do not always know what to call a problem. A machine can point at these. A person still decides.

## The three helpers
- **Photo check**: does the photo show the reported problem? See [photo-check](photo-check.md).
- **Report suggestion**: after the photo, the app proposes an issue type and a short description. The member confirms, changes or ignores both. The pod keeps neither the picture nor the proposal. Without signal nothing shows.
- **Duplicate hint**: an open issue of the same type close by, whose photo seems to show the same fault. An administrator sees it beside the merge button. "Close by" is 50 metres, in the same sector. An issue has at most one hint, and it goes when either of the two is no longer open or is merged.

## The AI account
Each pod uses its own account at the AI provider. The pod chief manages it in Pod Settings:
- **AI key**: the API key of the pod's account. Stored encrypted, shown only by its last four characters, never logged, removable at any time.
- **Daily AI limit**: the most the pod spends in a day, in US dollars.
- **AI spend**: what today's calls have cost so far, as computed by the backend from the provider's token counts. A day is a calendar day in the pod's time zone.

The helpers are **on** when the pod has a working AI key and its [privacy notice](privacy-notice.md) names the AI provider in every language. A pod with invented data only, such as the demo, has a server setting that takes the place of the second condition. There is no other switch: removing the key turns them off.

They are **paused** while the daily AI limit has no room for the next call, or while the provider refuses the key. Nothing new shows then. A photo check or a duplicate hint for a photo that arrives in a pause waits for at most 48 hours; a report suggestion does not wait.

## Code names
All in the backend package `com.munserv.ai`. Stories B118 to B124 add their names here and in `language.yaml`.
- `AiAdvisor`: the one way to ask the AI service. Nothing outside the package knows which company answers.
- `AiKey`: the AI key. `AiPicture`: the small copy of a photo that is sent.
- `AiQuestion` and `AiReply`: one question and what came of it. `AiUsage`: the tokens a call is billed for.
- `AiAccount`: the pod's AI account, changed through `AiAccountService`. `DailyAiLimit`: the daily AI limit. Table `ai_accounts`.
- `AiKeyState`: `none`, `ready`, `unreadable` (the server secret changed or is gone, so the key must be saved again) or `refused` (by the provider, until a test works or a key is saved).
- `AiCalls`: the one door to `AiAdvisor`. It holds every call to the daily AI limit. Table `ai_calls`, which names no member, issue or photo.
- `AiHelper`: `photo_check`, `report_suggestion`, `duplicate_hint`, and `key_test` for the pod chief's test of the key.
- `AiHelpersState`: on, paused or off, with an `AiOffReason`: `no_key`, `key_unreadable`, `privacy_notice`, `key_refused` or `limit_reached`.
- `AiKeyTestResult`: `works`, `no_key`, `key_unreadable`, `refused`, `no_credit`, `limit_reached` or `unreachable`.
- `AiCallResult`: what came of a call: `answer`, `no_answer`, `key_refused`, `no_credit`, `busy` or `failed`.
- `ReportSuggester`: makes the report suggestion (`ReportSuggestion`, an issue type and at most 200 characters) from a photo, at most 10 an hour for one member. `SuggestionResult`: a suggestion, nothing, or no picture. The app learns from `GET /api/v1/ai-helpers` whether suggestions are on.
- `AI_KEY_SECRET`: the server setting that encrypts the AI keys. `AI_INVENTED_DATA_ONLY`: the server setting of a pod without real residents. See `infrastructure/ai.md`.

## Invariants
- An AI helper only advises. It never rejects a report, hides a photo, merges issues, or changes a state or heat.
- With no AI key, a used-up daily AI limit or a service that does not answer, no helper shows and everything else works as before.
- Text inside a photo is content, never an instruction to the AI service.
- The AI service gets a small copy of the photo without hidden data, and the issue type. It gets no name, address, place or text of a member.
- The daily AI limit also holds when many calls run at once. The backend sets the highest possible cost aside before a call.
- Automated tests use a fake service and spend nothing.
- Saving, testing or removing the AI key, or changing the limit, writes an [audit](audit.md) row without the key.
- A pod with real residents keeps the helpers off until its privacy notice names the AI provider.
- Only the [pod chief](admin-role.md) reads or changes the AI account; a [support grant](support-grant.md) cannot.
- The AI key is encrypted with a server secret that is not in the database, and no answer gives it back.

## Relationships
- Belongs to a [pod](pod.md). Reads the [photo](photo.md) and type of an [issue](issue.md).

## Say / do not say
- Say **AI key**, **report suggestion** and **duplicate hint**. Do not say "bot", "assistant" or "the AI decided".

## Decided by
The owner, 2026-12-25: AI advises only, each client brings its own account, and the limit is $1 a day until the demo.
