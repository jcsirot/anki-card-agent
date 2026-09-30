# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build & Run

```bash
# Development — file storage (default)
source .env
mvn quarkus:dev

# Development — Firestore emulator
firebase emulators:start --only firestore --project anki-card-agent-local  # terminal 1
FIRESTORE_EMULATOR_HOST=127.0.0.1:8181 mvn quarkus:dev -Dquarkus.profile=local-firestore

# Production build
mvn package
java -jar target/quarkus-app/quarkus-run.jar

# Native build (GraalVM)
mvn package -Pnative
./target/anki-card-agent-1.0.0-SNAPSHOT-runner
```

App: http://localhost:8080 — Swagger UI: http://localhost:8080/q/swagger-ui

## Tests

```bash
# Full test suite (CI runs: ./mvnw verify --no-transfer-progress)
# Requires Node.js 22+ for the JavaScript tests
mvn test

# Frontend tests only
node --test 'src/test/js/*.test.mjs'

# Single test class
mvn test -Dtest=CardResourceTest

# Single test method
mvn test -Dtest=CardResourceTest#testGenerateEndpointIsReachable
```

- Tests use `@QuarkusTest` + RestAssured, run under the `%test` profile (OIDC disabled, file storage for both user config and library — see the `%test.*` properties in `application.properties`).
- `GEMINI_API_KEY` must be set for `CardResourceTest` (it makes real AI calls to the services in the `agent` package).

## Deploy

```bash
source .env && bash deploy/deploy.sh          # full Cloud Run deploy
bash deploy/setup-domain.sh                   # map anki.chelonix.org (run once)
bash deploy/check-domain.sh                   # check DNS + SSL status
```

`deploy/deploy.sh` builds the JAR locally (`mvn package -Dquarkus.profile=prod`), packages it into a `linux/amd64` Docker image, and deploys to Cloud Run with Secret Manager secrets. `.github/workflows/deploy.yml` can also deploy via Workload Identity Federation.

## Architecture

Card generation and Anki delivery is a multi-step flow, split between server and browser:

1. **Analyse** — `POST /api/analyze` → `MorphologicalAnalyzer` (Kuromoji) → returns `Token[]` (surface, reading, POS)
2. **Generate card** — `POST /api/cards` → `CardResource.generate()` fans out three AI calls **in parallel** on the `ManagedExecutor`: `TranslationAiService.translate()`, `VocabularyAiService.generateVocabulary()`, and (only if a grammar point was given) `GrammarAiService.generateGrammar()`. The grammar call is chained into `GrammarDiagramAiService.generateDiagram()` via `CardResource.enrichWithDiagram()`, so diagram generation starts as soon as the grammar JSON comes back. Each future has an `.exceptionally()` fallback (`null`/empty list) so a single AI failure degrades that section instead of failing the whole card. Returns the assembled `AnkiCard` JSON.
3. **Furigana for UI** — `POST /api/analyze/furigana?type=ruby` → `MorphologicalAnalyzer.annotateRuby()` → HTML `<ruby>` tags for display
4. **Build payload + send to Anki** — `POST /api/anki/note-payload` (server annotates the sentence with `MorphologicalAnalyzer.annotateAnki()`, maps fields via `AnkiNoteMapper`) → browser receives the full `addNote` payload and POSTs it **directly** to AnkiConnect on `localhost:8765`

The server never calls AnkiConnect; only the browser does.

Two other features share the same morphological/dictionary building blocks:

- **Library** (`library` package + `LibraryResource`, `/api/library/texts`) — per-user, persisted (file or Firestore) collection of pasted/imported Japanese texts (title, tags, content), capped at 50 texts / 1 MiB each.
- **Reader** (`reader` package + `ReaderResource`, `/api/reader/*`) — splits raw text into paragraphs/sentences and runs `MorphologicalAnalyzer.analyze()` per sentence so the browser can render clickable, furigana-annotated text. Its `TextStore` is an **in-memory, non-persistent** `ConcurrentHashMap` keyed by a random UUID — unrelated to `LibraryTextStore`, which is the persisted store; a text opened from the library is pushed into the reader tab client-side, not re-fetched through `TextStore`. Word taps in the reader hit `GET /api/dictionary/lookup` (`DictionaryResource` / `JMDictService`) for JMDict definitions, with reading-based fallback if the surface word isn't indexed.

### Java Package Map

All packages live under `org.chelonix.anki`:

| Package | Contents |
|---|---|
| `agent` | AI services: `TranslationAiService`, `VocabularyAiService`, `GrammarAiService` (grammar point explanation), `GrammarDiagramAiService` (jp-* HTML diagram generation) |
| `card` | Domain records: `AnkiCard`, `CardRequest`, `GrammarSection` (incl. `constructionHtml`), `VocabularyItem`, `PartOfSpeech` |
| `resource` | REST endpoints: `CardResource`, `NotePayloadResource`, `GrammarDiagramResource`, `UserConfigResource`, `LibraryResource`, `AuthResource`, `LogoutResource`, `BuildInfoResource` |
| `anki` | AnkiConnect data types (`AnkiNote`, `AnkiConnectRequest`, `AddNoteParams`, `CreateModelParams`, …) + `AnkiNoteMapper` + `AnkiFields` constants |
| `analysis` | `AnalysisResource` (`/api/analyze` endpoints) + `MorphologicalAnalyzer` (Kuromoji wrapper + `annotateAnki()`/`annotateRuby()`) + `Token` record |
| `userconfig` | `UserConfigStore` interface, `FileUserConfigStore`, `FirestoreUserConfigStore`, `FirestoreProducer` |
| `library` | `LibraryTextStore` interface, `LibraryText`/`NewLibraryText` records, `FileLibraryTextStore`, `FirestoreLibraryTextStore` |
| `reader` | `TextStore` — ephemeral in-memory store backing `ReaderResource` |
| `dictionary` | `JMDictService` (loads `jmdict.csv` at startup into word/reading indexes), `DictionaryEntry`, `DictionaryResource` |
| `security` | `EmailAllowlistAugmentor` |

### Frontend

Vanilla JS, no build step, served directly by Quarkus from `src/main/resources/META-INF/resources/`.

| File | Role |
|---|---|
| `app.js` | Card generation UI logic — analysis, generation, inline editing, rendering |
| `tabs.js` | Tab management: two fixed tabs (`card-agent`, `library`) plus **dynamic per-text reader tabs** (id `reader:<textId>`), created on demand when a library text is opened and independently closable; keeps an activation history to pick a sensible fallback tab when the active one is closed |
| `library.js` | Library UI (list, import, tag display); dispatches a `library:open-reader-text` DOM event on "open in reader", which `tabs.js` listens for |
| `reader.js` | Reader UI: per-tab analysis rendering, dictionary popup on word tap, settings, pagination |
| `reader-pos.js` | Kuromoji part-of-speech mapping: bilingual label per main category, used by the reader's dictionary popup |
| `anki.js` | Dedicated module for sending notes to AnkiConnect (called from the browser) |
| `auth.js` | `checkAuth()` — calls `/api/auth/me` with `redirect:'manual'`, redirects to `/` on 401/403/opaqueredirect |
| `config-page.js` | Config page logic (deck name, template update) |

## Key Conventions

### Coding Style
- Use 4 spaces for indentation in all code files (Java, CSS, JS, HTML, etc.).

### AI Services
All AI services are plain Java interfaces annotated with `@RegisterAiService`; LangChain4j generates the implementation at build time. The full system prompt and user prompt are embedded as `@SystemMessage`/`@UserMessage` annotations on the method.
- `TranslationAiService.translate()` returns a plain `String`.
- `VocabularyAiService.generateVocabulary()` returns a `VocabularyResponse` wrapper record (`{items: [...]}`) — required for LangChain4j structured JSON output; unwrap with `.items()`.
- `GrammarAiService.generateGrammar()` returns `GrammarSection` (structured JSON parsing via Jackson), without `constructionHtml` yet.
- `GrammarDiagramAiService.generateDiagram()` returns raw HTML `String`; `GrammarDiagramResource.sanitize()` validates it before it's attached to the card.
- `CardResource` fans these out via `ManagedExecutor` + `CompletableFuture` and wraps each in `.exceptionally()`, so one AI failure degrades only that section of `/api/cards` rather than failing the whole request.

### Furigana
`MorphologicalAnalyzer` provides two annotation methods:
- `annotateAnki(sentence)` → bracket notation `漢字[reading]` with a leading space before each annotated token (required by Anki's furigana renderer). Used by `NotePayloadResource` for the `SentenceWithFurigana` Anki field.
- `annotateRuby(sentence)` → HTML `<ruby>` tags. Exposed via `POST /api/analyze/furigana?type=ruby`. Used by `app.js` in `renderResult()` for the web UI sentence display.

Both methods skip tokens that contain no kanji (pure kana and katakana are output verbatim). `AnkiNoteMapper` additionally skips the `reading` field of vocabulary items whose `dictionaryForm` contains no kanji.

### Store backend selection (`UserConfigStore`, `LibraryTextStore`)
Both interfaces follow the same pattern: a `File*` implementation (local) and a `Firestore*` implementation (prod). Both are `@LookupIfProperty(name="anki.user-config.backend"|"anki.library.backend", stringValue="<id>")`; the Firestore implementations are additionally `@IfBuildProfile("prod")` to avoid CDI ambiguity in non-prod builds. Injection sites use `@Inject Instance<...>` and call `.get()` at runtime.

When reading fields back from a Firestore `DocumentSnapshot`, deserialize defensively (e.g. `FirestoreLibraryTextStore.tags()` checks `instanceof List<?>` and coerces elements with `String::valueOf`) rather than trusting the stored shape, since production data can predate a schema change.

### Quarkus profiles

| Profile | Storage | OIDC | Usage |
|---|---|---|---|
| `default` / `dev` | file | enabled | `mvn quarkus:dev` |
| `local-firestore` | Firestore emulator | enabled | dev with `FIRESTORE_EMULATOR_HOST` |
| `prod` | Cloud Firestore | enabled | Cloud Run |
| `test` | file | disabled | `mvn test` |

### Vocabulary HTML is pre-rendered server-side
`AnkiNoteMapper.toFields()` renders vocabulary as an HTML string in the `Vocabulary` field because Anki card templates do not support loops. CSS classes (`type-verb-tr`, `type-noun`, etc.) match the styles in `src/main/resources/anki-templates/style.css`.

### Domain model uses Java records
`AnkiCard`, `CardRequest`, `GrammarSection`, `VocabularyItem`, `Token`, `LibraryText`/`NewLibraryText`, and `DictionaryEntry` are all immutable Java records. `AnkiNoteMapper` is a pure static utility with a private constructor.

### Configuration
Copy `.env.example` to `.env` and set `GEMINI_API_KEY`, `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `ANKI_ALLOWED_EMAILS`. For deployment also set `GOOGLE_CLOUD_PROJECT` and optionally `GOOGLE_CLOUD_REGION`.

### Authentication architecture
- `quarkus-oidc` with `application-type=web-app` handles the Google OIDC redirect flow and manages sessions via cookies
- Requests `prompt=consent` + `access_type=offline` so Google issues a refresh token (`access_type=offline` is the Google-specific equivalent of the `offline_access` scope, which Google doesn't accept); `session-age-extension=12H` remains as a fallback for sessions without one
- `EmailAllowlistAugmentor` (`security` package) grants the `"user"` role only if the authenticated email is in `anki.allowed-emails`
- All `/api/*` endpoints require `"user"` role via both `@RolesAllowed("user")` on resources AND an HTTP permission policy in `application.properties`
- `GET /api/auth/me` returns `{email}` for the authenticated user; `auth.js#checkAuth()` calls it with `{redirect:'manual'}` on load and redirects to `/` on 401/403/opaqueredirect
- In `%test` profile OIDC is disabled; tests use `@TestSecurity(user="...", roles={"user"})` instead

### Anki note type fields
The expected Anki note type fields are: `Sentence`, `SentenceWithFurigana`, `Translation`, `Image`, `GrammarPoint`, `GrammarDefinition`, `GrammarConstruction`, `Vocabulary`. Constants defined in `AnkiFields`. HTML templates are in `src/main/resources/anki-templates/`.

### Anki template versioning
Each template file (`front.html`, `back.html`, `style.css`) contains a version comment on its first line:
- HTML: `<!-- template-version: N -->`
- CSS: `/* template-version: N */`

**Whenever any of these three files is modified, increment the version number in the changed file(s).** The version is used by `ankiTemplatesUpToDate()` (browser, `anki.js`) which compares SHA-256 hashes of the server files against what is stored in Anki, so that outdated templates trigger an update modal at login.
