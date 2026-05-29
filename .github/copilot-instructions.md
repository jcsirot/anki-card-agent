# Copilot Instructions — Anki Card Agent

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
# Full test suite
mvn test

# Single test class
mvn test -Dtest=CardResourceTest

# Single test method
mvn test -Dtest=CardResourceTest#testGenerateEndpointIsReachable
```

`AnkiConnectClientTest` auto-skips when Anki is not running on `localhost:8765`.
Tests use `@QuarkusTest` + RestAssured. `GEMINI_API_KEY` must be set for `CardResourceTest` (it makes a real AI call).

## Deploy

```bash
source .env && bash deploy/deploy.sh          # full Cloud Run deploy
bash deploy/setup-domain.sh                   # map anki.chelonix.org (run once)
bash deploy/check-domain.sh                   # check DNS + SSL status
```

`deploy/deploy.sh` builds the JAR locally (`mvn package -Dquarkus.profile=prod`), then
packages it into a `linux/amd64` Docker image and deploys to Cloud Run with Secret Manager secrets.

## Architecture

Three-step flow, partially server-side and partially browser-side:

1. **Analyse** — `POST /api/analyze` → `MorphologicalAnalyzer` (Kuromoji) → returns `Token[]` (surface, reading, POS)
2. **Generate card** — `POST /api/cards` → `AnkiCardAiService` (LangChain4j + Gemini) → returns `AnkiCard` JSON
3. **Build payload + send to Anki** — `POST /api/anki/note-payload` (server applies furigana via `FuriganaService`, maps fields via `AnkiNoteMapper`) → browser receives the full `addNote` payload and POSTs it **directly** to AnkiConnect on `localhost:8765`

The server never calls AnkiConnect; only the browser does.

## Java Package Map

All packages live under `org.chelonix.anki`:

| Package | Contents |
|---|---|
| `agent` | `AnkiCardAiService` — LangChain4j AI service interface with embedded prompts |
| `card` | Domain records: `AnkiCard`, `GrammarSection`, `VocabularyItem`, `PartOfSpeech` |
| `resource` | REST endpoints: `CardResource`, `NotePayloadResource`, `AnalysisResource`, `UserConfigResource` |
| `anki` | AnkiConnect data types (`AnkiNote`, `AnkiConnectRequest`, …) + `AnkiNoteMapper` + `AnkiFields` constants |
| `analysis` | `MorphologicalAnalyzer` (Kuromoji wrapper) + `Token` record |
| `furigana` | `FuriganaAnnotator` interface, `KuromojiAnnotator`, `FuriganaService` |
| `userconfig` | `UserConfigStore` interface, `FileUserConfigStore`, `FirestoreUserConfigStore`, `FirestoreProducer` |

## Key Conventions

### AI Service
`AnkiCardAiService` is a plain Java interface annotated with `@RegisterAiService`. LangChain4j generates the implementation at build time. The full system prompt and user prompt are embedded as `@SystemMessage`/`@UserMessage` annotations on the method. The return type (`AnkiCard`) drives structured JSON parsing automatically — no manual deserialization needed.

### FuriganaAnnotator plugin pattern
`FuriganaService` selects an implementation at runtime by matching `FuriganaAnnotator#providerId()` to the `anki.furigana.provider` config property. To add a new provider:
1. Create a class implementing `FuriganaAnnotator` in the `furigana` package
2. Annotate it `@ApplicationScoped`
3. Return the provider id from `providerId()`
4. Set `anki.furigana.provider=<id>` in `application.properties`

No other wiring is needed.

### UserConfigStore backend selection
Two implementations exist: `FileUserConfigStore` (local) and `FirestoreUserConfigStore` (prod).
Both are annotated `@LookupIfProperty(name="anki.user-config.backend", stringValue="<id>")`.
`FirestoreUserConfigStore` is additionally `@IfBuildProfile("prod")` to avoid CDI ambiguity in non-prod builds.
Injection sites use `@Inject Instance<UserConfigStore>` and call `.get()` at runtime.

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
`AnkiCard`, `GrammarSection`, `VocabularyItem`, and `Token` are all immutable Java records. `AnkiNoteMapper` is a pure static utility with a private constructor.

### Frontend
Vanilla JS in `src/main/resources/META-INF/resources/` — no build step, served directly by Quarkus. `app.js` handles UI logic; `anki.js` is a dedicated module for the AnkiConnect call; `config-page.js` handles the config page.

### Configuration
Copy `.env.example` to `.env` and set `GEMINI_API_KEY`, `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `ANKI_ALLOWED_EMAILS`. For deployment also set `GOOGLE_CLOUD_PROJECT` and optionally `GOOGLE_CLOUD_REGION`.

### Google OAuth setup
Create an OAuth 2.0 client ID in [Google Cloud Console](https://console.cloud.google.com/) (Web application type). Authorized redirect URIs:
- Local: `http://localhost:8080/`
- Production: `https://anki.chelonix.org/`

### Authentication architecture
- `quarkus-oidc` with `application-type=web-app` handles the Google OIDC redirect flow and manages sessions via cookies
- `session-age-extension=12H` keeps sessions alive beyond the 1-hour Google token lifetime without requesting a refresh token (avoids `invalid_rapt` on Google Workspace accounts)
- `EmailAllowlistAugmentor` (`security` package) grants the `"user"` role only if the authenticated email is in `anki.allowed-emails`
- All `/api/*` endpoints require `"user"` role via both `@RolesAllowed("user")` on resources AND an HTTP permission policy in `application.properties`
- `GET /api/auth/me` returns `{email}` for the authenticated user; the frontend calls it with `{redirect:'manual'}` on load to detect auth state
- In `%test` profile OIDC is disabled; tests use `@TestSecurity(user="...", roles={"user"})` instead

### Anki note type fields
The expected Anki note type fields are: `Sentence`, `SentenceWithFurigana`, `Translation`, `Image`, `GrammarPoint`, `GrammarDefinition`, `GrammarConstruction`, `Vocabulary`. Constants defined in `AnkiFields`. HTML templates are in `src/main/resources/anki-templates/`.

### Anki template versioning
Each template file (`front.html`, `back.html`, `style.css`) contains a version comment on its first line:
- HTML: `<!-- template-version: N -->`
- CSS: `/* template-version: N */`

**Rule: whenever any of these three files is modified, increment the version number in the changed file(s).** The version is used by `ankiTemplatesUpToDate()` (browser, `anki.js`) which compares SHA-256 hashes of the server files against what is stored in Anki, so that outdated templates trigger an update modal at login.
