# Photo check

## Definition
A quiet look at each new photo of a report. It has three parts: the **time and place** of the picture, whether the picture was **used before**, and the **content check** by the [AI helper](ai-helper.md).

## Why it exists
A photo of a screen, an old photo or a photo of something else wastes a ground admin's trip. The check tells the administrator which reports to open first.

## Code names
Time and place: see "Photo facts and the photo check" in [photo](photo.md) (milestone M1). The other two parts have none yet; the first story of milestone M11 adds them here and to `language.yaml`.

## Results
The time and the place each end in `matches`, `differs` or `unknown`; [photo](photo.md) holds the limits. The photo check as a whole reads as one of two:

| Wire value | Shown as | When |
|---|---|---|
| `looks_right` | Looks right | No part found a reason |
| `needs_a_look` | Needs a look | At least one part found a reason |

A photo without a whole result has not been looked at. That is normal: the content check runs after the upload, and a pod can run without AI.

## Reasons for "needs a look"
| Wire value | Found by | Meaning |
|---|---|---|
| `place_differs` | Code | The place result is `differs` |
| `time_differs` | Code | The time result is `differs` |
| `reused` | Code | The same picture was sent with another report |
| `unrelated` | AI | It shows no municipal problem |
| `other_problem` | AI | It shows a different type of problem than the report names |
| `unclear` | AI | It is too dark or too blurred to judge |
| `photo_of_screen` | AI | It is a photo of a screen or of a printed picture |

An `unknown` time or place is missing information, not a reason.

## Invariants
- The report goes through first. The check runs afterwards and never blocks, rejects or hides anything.
- Administrators see the result and its reasons. A ground admin sees them for an issue they verify, without distances or times. No other member sees anything of it, not even the reporter.
- The parts made by code run without an AI key.
- Each content check keeps its reasons, its date and the AI model that gave them.
- The check does not claim to know whether a picture was made by AI. No service can tell that reliably.

## Relationships
- Belongs to a [photo](photo.md). A [verification](verification.md) by a ground admin on site outranks it.

## Say / do not say
- Say **photo check**, "looks right" and "needs a look". Do not say "fake", "fraud", "verified" or "AI score". Verification is what a ground admin does.

## Decided by
The owner, 2026-12-25.
