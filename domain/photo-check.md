# Photo check

## Definition
A quiet look at each new photo of a report, by code and by the [AI helper](ai-helper.md), that ends in "looks right" or "needs a look" with the reasons.

## Why it exists
A photo of a screen, an old photo or a photo of something else wastes a ground admin's trip. The check tells the administrator which reports to open first.

## Code names
None yet. The first story of milestone M11 adds them here and to `language.yaml`.

## Results
| Wire value | Shown as |
|---|---|
| `looks_right` | Looks right |
| `needs_a_look` | Needs a look |

A photo without a result has not been checked. That is normal: the check runs after the upload, and a pod can run without AI.

## Reasons for "needs a look"
| Wire value | Found by | Meaning |
|---|---|---|
| `reused` | Code | The same picture was sent with another report |
| `far_from_report` | Code | It was taken far from the reported place |
| `taken_earlier` | Code | It was taken long before the report |
| `unrelated` | AI | It shows no municipal problem |
| `other_problem` | AI | It shows a different type of problem than the report names |
| `unclear` | AI | It is too dark or too blurred to judge |
| `photo_of_screen` | AI | It is a photo of a screen or of a printed picture |

## Invariants
- The report goes through first. The check runs afterwards and never blocks, rejects or hides anything.
- Administrators and ground admins see the result and its reasons. Members do not.
- The checks made by code run without an AI key.
- Each result keeps its reasons, its date and the AI model that gave them.
- The check does not claim to know whether a picture was made by AI. No service can tell that reliably.

## Relationships
- Belongs to a [photo](photo.md). A [verification](verification.md) by a ground admin on site outranks it.

## Say / do not say
- Say **photo check**, "looks right" and "needs a look". Do not say "fake", "fraud", "verified" or "AI score". Verification is what a ground admin does.

## Decided by
The owner, 2026-12-25.
