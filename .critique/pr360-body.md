Photo storage now names the stored file from the validated content type, not the client filename. An `image/png` upload named `logo.php` is stored as `<uuid>.png`. A content type outside jpeg, png and webp returns a validation error and writes nothing.

Closes #104

Plan step: S27 (covers #104 only)

Handoff: `specs/features/pod-chief-mvp/104-FIX104-photo-extension-from-content-type-backend.md`

Commands that passed: `./gradlew ktlintFormat`, `./gradlew ktlintCheck test`, `./gradlew build -x test`.

🤖 Generated with [Claude Code](https://claude.com/claude-code)
