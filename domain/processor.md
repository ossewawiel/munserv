# Processor

## Definition
A company or service outside the pod that gets personal data of members or administrators while MunServ runs.

## Why it exists
Each one is a place where data leaves the community. The responsible party must know them all, and POPIA asks for a ground (s72) when the data crosses the border.

## Code names
None. The list is a document, `specs/privacy/processors.md`; story I23 writes it.

## Values
Status: `in use`, `planned` (a later milestone brings it) or `off` (the code can use it, and no setting turns it on).

## Invariants
- The list names every processor, and every outside host that the code calls.
- A change that adds an outside host adds its row in the same PR.
- The s72 ground stays `open` until the lawyer has read it. Nobody else fills it in.

## Relationships
- The [privacy notice](privacy-notice.md) tells the member about them.

## Say / do not say
- Say **processor**. Do not say "vendor", "partner" or "third party". POPIA says "operator"; MunServ does not, because an operator here is a person who runs a pod.

## Decided by
`specs/requirements/v1.md`, M6; `specs/features/v1-privacy/spec.md`.
