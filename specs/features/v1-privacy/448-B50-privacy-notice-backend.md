---
issue: 448
story: B50
title: "Anyone can read the privacy notice in three languages"
platform: backend
status: completed
depends_on: []
touches: [backend/src/main/kotlin/com/munserv/privacy, backend/src/main/resources/privacy-notice, backend/src/main/kotlin/com/munserv/shared/config/SecurityConfig.kt, specs/contracts/openapi.json, domain]
ui: false
user_facing: true
proves: ""
eyeball_exempt: [AC5]
design_canvas: ""
design_artboards: []
design_approved: false
created_by: feature-planner
created_at: "2026-12-25"
files_changed:
  - backend/src/main/kotlin/com/munserv/privacy/domain/PrivacyNotice.kt
  - backend/src/main/kotlin/com/munserv/privacy/config/PrivacyNoticeProperties.kt
  - backend/src/main/kotlin/com/munserv/privacy/service/PrivacyNoticeService.kt
  - backend/src/main/kotlin/com/munserv/privacy/api/PrivacyNoticeController.kt
  - backend/src/main/kotlin/com/munserv/privacy/api/PrivacyNoticeResponse.kt
  - backend/src/main/kotlin/com/munserv/shared/config/SecurityConfig.kt
  - backend/src/main/resources/application.yml
  - backend/src/main/resources/privacy-notice/version.txt
  - backend/src/main/resources/privacy-notice/en.txt
  - backend/src/main/resources/privacy-notice/af.txt
  - backend/src/main/resources/privacy-notice/zu.txt
  - specs/contracts/openapi.json
  - specs/contracts/types.md
  - domain/privacy-notice.md
  - domain/language.yaml
  - infrastructure/CLAUDE.md
tests_added:
  - backend/src/test/kotlin/com/munserv/privacy/domain/PrivacyNoticeTest.kt
  - backend/src/test/kotlin/com/munserv/privacy/service/PrivacyNoticeServiceTest.kt
  - backend/src/test/kotlin/com/munserv/privacy/api/PrivacyNoticeApiTest.kt
---

# B50 · Anyone can read the privacy notice in three languages (Backend)

Read `domain/README.md` and `domain/privacy-notice.md` first. This handoff is complete on its own.

## Outcome
The app and the portal can show one privacy notice, in English, Afrikaans or isiZulu, and a pod can replace its text without new code.

## Acceptance criteria
- [ ] AC1 `GET /api/v1/privacy-notice?language=af` answers without a login, with the version, the language, a title and the sections. `en`, `af` and `zu` have the same version and the same number of sections.
- [ ] AC2 Without `language` the answer is English. Another language gets `400` with the code `VALIDATION_ERROR`.
- [ ] AC3 The text that ships is a placeholder and says so in each language. It makes no promise about where data is stored.
- [ ] AC4 A pod can set a folder with its own files. A missing, empty or malformed file there stops the start of the backend with a message that names the file.
- [ ] AC5 `openapi.json` and `domain/` name the new route and classes.

## Contract
New operation `getPrivacyNotice`, tag `Privacy`, public:
```json
{"version": "placeholder-1", "language": "en", "title": "Privacy notice (placeholder)",
 "sections": [{"heading": "This is not the final text", "text": "This text is a placeholder. …"}]}
```
`text` is plain text; an empty line separates paragraphs. No Markdown and no HTML. `400` is `{"error": {"code": "VALIDATION_ERROR", "message": "…"}}`.

Setting: `munserv.privacy-notice.location`, `${PRIVACY_NOTICE_LOCATION:classpath:/privacy-notice/}`. The folder holds `version.txt`, `en.txt`, `af.txt` and `zu.txt`. In a language file a line with `# ` is the title, a line with `## ` starts a section, and the rest is text.

The three files, exactly:
```text
# Privacy notice (placeholder)
## This is not the final text
This text is a placeholder. A lawyer has not read it yet. The real privacy notice of this community takes its place before the community opens.
```
```text
# Privaatheidskennisgewing (plekhouer)
## Dit is nie die finale teks nie
Hierdie teks is 'n plekhouer. 'n Prokureur het dit nog nie gelees nie. Die regte privaatheidskennisgewing van hierdie gemeenskap neem die plek daarvan in voordat die gemeenskap oopmaak.
```
```text
# Isaziso sobumfihlo (isibambi ndawo)
## Lona akuwona umbhalo wokugcina
Lo mbhalo uyisibambi ndawo. Ummeli akakawufundi okwamanje. Isaziso sangempela sobumfihlo salo mphakathi sizothatha indawo yawo ngaphambi kokuba umphakathi uvulwe.
```

## Steps
Write the tests of steps 2 and 5 first and see them fail.
1. `backend/src/main/resources/privacy-notice/`: `version.txt` with `placeholder-1`, and the three files above, in UTF-8.
2. `backend/src/main/kotlin/com/munserv/privacy/domain/PrivacyNotice.kt` (new): `NoticeVersion` (value class, 1 to 40 characters from `[A-Za-z0-9.-]`), the enum `NoticeLanguage` with wire values `en`, `af`, `zu` and a `fromWire` that returns null for others, `NoticeSection`, `PrivacyNotice`, and a pure `parsePrivacyNotice(version, language, raw)` that returns a sealed result with the reason. Test: `privacy/domain/PrivacyNoticeTest.kt`: a good file, two sections, no title, no section, a section without text, Windows line ends.
3. `.../privacy/config/PrivacyNoticeProperties.kt` (new; follow `shared/config/CorsProperties.kt`) and the setting in `application.yml`.
4. `.../privacy/service/PrivacyNoticeService.kt` (new): reads the four files once at the start through Spring's `ResourceLoader`, as UTF-8. It fails the start when a file is bad, or when the languages differ in their number of sections. `fun current(language: NoticeLanguage): PrivacyNotice` and `val currentVersion: NoticeVersion`. Test: `PrivacyNoticeServiceTest.kt`, with files in a `@TempDir` and with the shipped ones.
5. `.../privacy/api/PrivacyNoticeController.kt` (new, path `/api/v1/privacy-notice`) and its response type. `SecurityConfig.kt`: `permitAll` for `GET` on exactly this path. Test: `privacy/api/PrivacyNoticeApiTest.kt` (`@SpringBootTest`, `@AutoConfigureMockMvc`, `@ActiveProfiles("test")`, `@Import(TestContainersConfig::class)`): AC1 for each language, AC2, and that no login is needed.
6. Run `./gradlew test --tests '*OpenApiContractTest*'` twice: the first run writes the file and fails, the second passes.
7. `domain/privacy-notice.md`, the Kotlin row, and `domain/language.yaml`, `privacy-notice`: the class names. `infrastructure/CLAUDE.md`: a row for `PRIVACY_NOTICE_LOCATION`; keep the card within 80 lines.

## Do not
- Do not write legal text, and do not make the placeholder look like a real notice.
- Do not mention South Africa, a host or a company in the files. The proof of exit M6-3 reads them.
- Do not put the text in `translation.json` or in the app. There is one source.
- Do not keep the notice in the database or build a screen to edit it.
- Do not fall back to English when a language file is missing. A person must not accept a text in a language they did not choose.
- Do not touch `specs/requirements/exits.yaml` or a test it names. A separate proof handoff does that.

## Done when
```bash
# every command must exit 0 before you finish; run this block once at the end, not after every step
cd backend && ./gradlew ktlintFormat && ./gradlew ktlintCheck test
cd .. && python3 scripts/validate-domain-language.py
```
Then update the frontmatter (`status: completed`, `files_changed`, `tests_added`) and end with a summary of changes. If you cannot finish, set `status: blocked` and end your message with `BLOCKED: <reason>`.

## Eyeball
```yaml
- id: E1
  title: The notice comes in three languages, and an unknown one is refused
  as: none
  auto: true
  services: [db, backend]
  url: http://localhost:8080/swagger-ui/index.html#/Privacy/getPrivacyNotice
  probe:
    - {method: GET, path: "/api/v1/privacy-notice", expect_status: 200, expect_body: ['"language":"en"', "placeholder"]}
    - {method: GET, path: "/api/v1/privacy-notice?language=af", expect_status: 200, expect_body: ['"language":"af"', "plekhouer"]}
    - {method: GET, path: "/api/v1/privacy-notice?language=zu", expect_status: 200, expect_body: ['"language":"zu"', "isibambi ndawo"]}
    - {method: GET, path: "/api/v1/privacy-notice?language=fr", expect_status: 400, expect_body: VALIDATION_ERROR}
  steps:
    - Open the address above and press Try it out.
    - Run it without a language, then with af, zu and fr.
  expect: The first three say in their own language that the text is a placeholder, and fr gets 400.
  covers: [AC1, AC2, AC3]
- id: E2
  title: A folder without files stops the start and says why
  as: none
  services: [db]
  url: http://localhost:8080/actuator/health
  steps:
    - Stop the backend that runs now.
    - '`cd backend && SPRING_PROFILES_ACTIVE=local PRIVACY_NOTICE_LOCATION=file:/nowhere/ ./gradlew bootRun 2>&1 | grep -m1 "/nowhere/"`'
  expect: One line names the missing file in the folder nowhere.
  covers: [AC4]
```
