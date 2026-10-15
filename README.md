# Anki Card Agent

Generate Anki sentence cards for Japanese learning: paste a sentence, get a ready-to-import card with furigana, translation, grammar points and vocabulary.

Backed by Google Gemini AI — deployed on Google Cloud Run at [anki.chelonix.org](https://anki.chelonix.org).

## Table of Contents

- [Features](#features)
- [Architecture](#architecture)
  - [Java Packages](#java-packages)
  - [Frontend](#frontend)
  - [Anki Templates](#anki-templates)
- [Prerequisites](#prerequisites)
- [Configuration](#configuration)
  - [AnkiConnect Plus CORS](#ankiconnect-plus-cors)
- [Build & Run](#build--run)
  - [Development mode (file storage)](#development-mode-hot-reload)
  - [Development mode (Firestore emulator)](#development-mode-with-firestore-emulator)
  - [Production build](#production-build)
  - [Native build](#native-build-graalvm)
- [Tests](#tests)
- [Deploy to Cloud Run](#deploy-to-cloud-run)
- [User Flow](#user-flow)
- [In-app Help](#in-app-help)
- [Extensibility](#extensibility)

---

## Features

- **Morphological analysis** of the example sentence (tokenisation, reading, part-of-speech) via Kuromoji
- **AI card generation** (Gemini): translation, grammar point, vocabulary in context
- **Automatic furigana** on the Anki card back (native `漢字[かんじ]` format)
- **Inline editing** of all fields before sending (translation, grammar, vocabulary)
- **Direct send to Anki** from the browser via AnkiConnect
- **Google authentication** — only allowlisted email addresses can access the app
- **User config** persisted per user (deck name) — file-based locally, Firestore in production
- **Personal text library** persisted per user (file locally, Firestore in production)
- **Mangas tab (feature-flagged)** — scan one selected root folder, detect Mokuro volumes and import them independently without uploading ZIP archives; files go directly to Google Cloud Storage in production, with a 5 GiB quota per user
- **Dynamic reader tabs** — open multiple library texts and cloud-backed Mokuro volumes, each in its own closable tab
- **Progressive web UI** served by Quarkus

---

## Architecture

```mermaid
flowchart TD
    subgraph Browser
        UI["index.html / app.js"]
        AnkiJS["anki.js"]
    end

    subgraph Quarkus["Quarkus Server (port 8080)"]
        AR["AnalysisResource\nPOST /api/analyze\nPOST /api/analyze/furigana"]
        CR["CardResource\nPOST /api/cards"]
        GDR["GrammarDiagramResource\nPOST /api/grammar/diagram"]
        NPR["NotePayloadResource\nPOST /api/anki/note-payload\nGET /api/anki/config"]
        UCR["UserConfigResource\nGET/PUT /api/user/config"]
        LR["LibraryResource\nGET/POST /api/library/texts\nGET /api/library/texts/{id}"]
        MR["MokuroResource\nvolume upload/list/read/delete"]
        RR["ReaderResource\nPOST /api/reader/upload\nGET /api/reader/page"]
        MA["MorphologicalAnalyzer\n(Kuromoji)"]
        TAI["TranslationAiService"]
        VAI["VocabularyAiService"]
        GAI["GrammarAiService"]
        GDA["GrammarDiagramAiService"]
        JMD["JMDictService"]
        NM["AnkiNoteMapper"]
        UCS["UserConfigStore\n(file or Firestore)"]
        LTS["LibraryTextStore\n(file or Firestore)"]
        MVS["MokuroVolumeStore\n(file or GCS + Firestore)"]
    end

    Gemini["Google Gemini API"]
    AnkiConnect["AnkiConnect\n(port 8765)"]
    Firestore["Cloud Firestore"]
    GCS["Private Google Cloud Storage bucket"]

    UI -->|"1. analyze"| AR
    AR --> MA
    UI -->|"2. generate"| CR
    CR --> TAI
    CR --> VAI
    CR --> GAI
    GAI --> GDA
    TAI -->|"LLM call"| Gemini
    VAI -->|"LLM call"| Gemini
    GAI -->|"LLM call"| Gemini
    GDA -->|"LLM call"| Gemini
    UI -->|"3. furigana (ruby)"| AR
    UI -->|"4. note-payload"| NPR
    UI -->|"library CRUD + open text"| LR
    UI -->|"reader pagination"| RR
    UI -->|"authenticated volume metadata and page reads"| MR
    UI -->|"resumable file uploads"| GCS
    NPR --> NM
    NPR --> MA
    NPR --> UCS
    RR --> JMD
    LR --> LTS
    MR --> MVS
    UCR --> UCS
    UCS -.->|prod profile| Firestore
    LTS -.->|prod profile| Firestore
    MVS -.->|quota and catalog| Firestore
    MVS -.->|private volume files| GCS
    AnkiJS -->|"5. addNote (direct)"| AnkiConnect
```

### Java Packages

All packages are under `org.chelonix.anki`.

| Package | Role |
|---|---|
| `agent` | AI services: `TranslationAiService`, `VocabularyAiService`, `GrammarAiService` — card generation prompts; `GrammarDiagramAiService` — jp-* HTML diagram generation |
| `card` | Domain model: `AnkiCard`, `CardRequest`, `GrammarSection`, `VocabularyItem`, `PartOfSpeech` |
| `resource` | REST endpoints: `CardResource`, `NotePayloadResource`, `GrammarDiagramResource`, `UserConfigResource`, `LibraryResource`, `MokuroResource`, `AuthResource`, `LogoutResource`, `BuildInfoResource` |
| `anki` | AnkiConnect data types + `AnkiCard → Anki fields` mapping (`AnkiNoteMapper`) + `AnkiFields` constants |
| `analysis` | `AnalysisResource` (`/api/analyze` endpoints) + `MorphologicalAnalyzer` (Kuromoji wrapper + `annotateAnki()`/`annotateRuby()`) + `Token` record |
| `userconfig` | `UserConfigStore` interface, `FileUserConfigStore`, `FirestoreUserConfigStore`, `FirestoreProducer` |
| `library` | `LibraryTextStore` interface + `FileLibraryTextStore` and `FirestoreLibraryTextStore` |
| `mokuro` | `MokuroVolumeStore` interface; local filesystem backend for development/tests and private GCS objects plus Firestore quota/catalog in production |
| `reader` | Reader API (`ReaderResource`) and text paging (`TextStore`) |
| `dictionary` | `DictionaryResource`, `JMDictService`, `DictionaryEntry` |
| `security` | `EmailAllowlistAugmentor` — grants the `user` role to allowlisted emails |

### Frontend

Files located in `src/main/resources/META-INF/resources/`.

| File | Role |
|---|---|
| `anki.html` | Main page structure |
| `style.css` | Styles |
| `app.js` | Card generation UI logic — analysis, generation, inline editing, rendering |
| `tabs.js` | Fixed + dynamic tab management |
| `library.js` | Library UI (list, import, open in reader) |
| `reader.js` | Reader UI (analysis cache, settings, pagination, per-tab state) |
| `mokuro-format.js` | Mokuro JSON validation, safe relative paths and OCR overlay geometry |
| `mokuro-store.js` | Volume image resolution, resumable GCS upload and authenticated Mokuro volume API client |
| `mokuro-reader.js` | Cloud-backed Mokuro page loading and OCR overlays |
| `anki.js` | Dedicated module for sending notes to AnkiConnect (called from the browser) |
| `auth.js` | `checkAuth()` — calls `/api/auth/me`, redirects to `/` on 401/403/opaqueredirect |
| `api-client.js` | `apiFetch()` wrapper — detects expired sessions (401/403/opaqueredirect) and redirects to login |
| `config-page.js` | Config page logic (deck name, template update) |

### Anki Templates

HTML/CSS files in `src/main/resources/anki-templates/` to copy into your Anki note type.

Fields used: `Sentence`, `SentenceWithFurigana`, `Translation`, `Image`, `GrammarPoint`, `GrammarDefinition`, `GrammarConstruction`, `Vocabulary`.

---

## Prerequisites

| Tool | Minimum version |
|---|---|
| Java | 21 |
| Maven | 3.9+ |
| Node.js | 22+ (required for JavaScript tests) |
| Anki Desktop | 2.1+ with the [AnkiConnect Plus](https://ankiweb.net/shared/info/2036732292) add-on (code: `2036732292`) |
| Gemini API key | [Google AI Studio](https://aistudio.google.com/app/apikey) |
| Google OAuth credentials | [Google Cloud Console](https://console.cloud.google.com/) — OAuth 2.0 Client ID (Web application) |

---

## Configuration

Copy `.env.example` to `.env` and fill in your values:

```bash
cp .env.example .env
# edit .env
```

| Variable | Description |
|---|---|
| `GEMINI_API_KEY` | Gemini API key |
| `GOOGLE_CLIENT_ID` | Google OAuth 2.0 client ID |
| `GOOGLE_CLIENT_SECRET` | Google OAuth 2.0 client secret |
| `ANKI_ALLOWED_EMAILS` | Comma-separated list of allowed Google emails |
| `GOOGLE_CLOUD_PROJECT` | GCP project ID (deployment only) |
| `GOOGLE_CLOUD_REGION` | GCP region, default `europe-west1` (deployment only) |
| `MOKURO_BUCKET` | Private Google Cloud Storage bucket for volume files (required in production) |
| `MOKURO_QUOTA_BYTES` | Per-user quota in bytes; default `5368709120` (5 GiB) |
| `FLAGSMITH_SERVER_KEY` | Optional Flagsmith Cloud **server-side SDK token** (`ser.*`), never sent to browsers |

Key properties in `application.properties`:

| Property | Default | Description |
|---|---|---|
| `anki.connect-url` | `http://localhost:8765` | AnkiConnect URL returned to the browser |
| `anki.deck-name` | `Default` | Default Anki deck |
| `anki.note-type` | `Anki Agent` | Anki note type name |
| `anki.user-config.backend` | `file` | Storage backend: `file` or `firestore` |
| `anki.library.backend` | `file` | Library storage backend: `file` or `firestore` |
| `anki.mokuro.backend` | `file` | Mokuro storage backend: `file` locally/tests or `gcs` in production |
| `anki.mokuro.bucket` | unset | Private GCS bucket name; required by the production backend |
| `anki.mokuro.quota-bytes` | `5368709120` | Per-user Mokuro storage quota in bytes |
| `anki.flagsmith.server-key` | unset | Server-only token for local evaluation; without it Mangas stays disabled |

### Mangas feature flag

Create a Boolean feature named `mangas_enabled` in Flagsmith Cloud and use its environment's **server-side SDK token** (`ser.*`) as `FLAGSMITH_SERVER_KEY`. The Quarkus server registers the upstream experimental Flagsmith OpenFeature Java provider at startup and evaluates the flag in memory for each user. Target users/segments in the Flagsmith Cloud console using the stable opaque ID produced by `FileUserConfigStore.userIdFromEmail(email)` (lowercased email → name-based UUID); neither the raw email nor the SDK token is sent to Flagsmith as an identity or exposed through `/api/features`. Only a Flagsmith Cloud console member can edit the flag; the application has no flag-management API or admin role.

`GET /api/features` requires the existing `user` role and returns only `{"mangasEnabled":true}` or `{"mangasEnabled":false}`. Without a token it returns false. With a configured token, the endpoint returns HTTP 503 until its initial environment request succeeds, and on evaluation or refresh HTTP failures; those failures are logged server-side and show a visible error while the rest of the app remains usable. This prevents serving the SDK's stale last-known document after a transport failure; the Mangas tab stays hidden until a successful refresh and page reload. The browser checks once per page load (reload to pick up a change), not on a timer. The provider is experimental; JVM builds are supported here, but a GraalVM native build with this provider has **not** been established.

Local evaluation refreshes the environment document every **300 seconds per running instance** (approximately 8,640 requests/month per continuously running instance, 43,200 for five, plus startup/restart traffic). Flagsmith's free Cloud tier allows **50,000 API requests/month**; the SDK's 60-second default would consume about 43,200 per instance. Cloud Run uses at most one instance via `deploy/deploy.sh` by default, while the GitHub Actions deployment allows up to five; monitor quotas when changing either limit.

### AnkiConnect Plus CORS

Because the browser sends notes directly to AnkiConnect Plus, you must allow the app's origin.
In Anki → **Tools → Add-ons → AnkiConnect Plus → Config**, add:

```json
"webCorsOriginList": [
    "http://localhost",
    "http://localhost:8080",
    "https://anki.chelonix.org"
]
```

Restart Anki after saving.

---

## Build & Run

### Development mode (hot reload)

Uses local file storage for user config (no Firestore needed).

```bash
source .env
mvn quarkus:dev
```

Application: <http://localhost:8080>  
Swagger UI: <http://localhost:8080/q/swagger-ui>

### Development mode with Firestore emulator

Tests the Firestore backend locally using the Firebase emulator.

```bash
# Terminal 1 — start the Firestore emulator
firebase emulators:start --only firestore --project anki-card-agent-local
# Emulator UI: http://127.0.0.1:4000/firestore

# Terminal 2 — start the app
FIRESTORE_EMULATOR_HOST=127.0.0.1:8181 \
GOOGLE_CLIENT_ID=... GOOGLE_CLIENT_SECRET=... GEMINI_API_KEY=... \
mvn quarkus:dev -Dquarkus.profile=local-firestore
```

Or use the helper script as a "Before launch" task in IntelliJ:

```bash
bash scripts/start-firestore-emulator.sh
```

### Production build

```bash
mvn package
java -jar target/quarkus-app/quarkus-run.jar
```

### Native build (GraalVM)

```bash
mvn package -Pnative
./target/anki-card-agent-1.0.0-SNAPSHOT-runner
```

---

## Tests

```bash
# JVM test suite
mvn test

# JVM unit + integration tests (integration tests use Docker emulators)
./mvnw verify --no-transfer-progress

# JavaScript test suite
node --test 'src/test/js/*.test.mjs'
```

JVM unit tests use `@QuarkusTest` + RestAssured and run under the `%test` profile. Maven's `verify` phase also runs `*IT` integration tests through Failsafe; the Mokuro storage integration test starts Firestore and GCS emulators with Testcontainers, so Docker must be available and host port `4443` free. JavaScript tests use Node's built-in test runner and do not require a browser dependency. CI runs the Java suite with `./mvnw verify --no-transfer-progress` and the JavaScript suite separately with Node.js. `GEMINI_API_KEY` must be set for `CardResourceTest`, since it makes real AI calls to the services in the `agent` package.

## Regenerate `jmdict.csv`

Download JMdict XML (gzipped), then regenerate the dictionary resource:

```bash
python3 scripts/generate_jmdict_csv.py JMdict_e.gz src/main/resources/jmdict.csv
```

The script also accepts a plain XML file (`.xml`) as input.

---

## Deploy to Cloud Run

### First deploy

```bash
source .env   # must include GOOGLE_CLOUD_PROJECT, ANKI_ALLOWED_EMAILS, etc.
bash deploy/deploy.sh
```

The script:
1. Enables required GCP APIs (Cloud Run, Firestore, Cloud Storage, Secret Manager, Artifact Registry)
2. Creates a private, uniform-access Mokuro bucket if needed and grants the runtime service account object access
3. Applies the bucket CORS policy for the application and local development origins
4. Creates a dedicated service account with minimal permissions
5. Stores secrets in Secret Manager (never in env vars)
6. Initialises the Firestore database if needed
7. Builds the Docker image (Maven runs locally, Docker only packages)
8. Pushes to Artifact Registry and deploys to Cloud Run
9. Prints the service URL

Set `MOKURO_BUCKET` in `.env` before deploying. For GitHub Actions deployments, also configure the repository variable `MOKURO_BUCKET`; provision the bucket and runtime service-account access once with `deploy/deploy.sh`.

### GitHub Actions deployment

After the first deployment has created the Google Cloud service account, configure Workload Identity Federation:

```bash
GOOGLE_CLOUD_PROJECT=my-project \
GITHUB_REPO=jcsirot/anki-card-agent \
bash deploy/setup-wif.sh
```

The script restricts token exchange to this repository's `main` branch and applies that condition to an existing provider as well. Add the printed `GCP_PROJECT`, `GCP_REGION`, `WIF_PROVIDER`, and `WIF_SERVICE_ACCOUNT` values as repository Actions secrets. Then open **Actions → Deploy to production → Run workflow** and select `main`. The workflow builds and deploys the production image to Cloud Run; it is guarded so deployments from other branches are skipped. It reads application secrets from Google Secret Manager. To enable Flagsmith, create its Secret Manager secret and set the repository Actions variable `FLAGSMITH_ENABLED` to `true`.

To opt into Flagsmith with the local script, set `FLAGSMITH_SERVER_KEY` in the deployment environment. The script creates/updates the `anki-card-agent-flagsmith-server-key` Google Secret Manager secret and binds it to Cloud Run as `FLAGSMITH_SERVER_KEY`; leaving it unset skips this binding. For the GitHub Actions deployment, create that secret in Google Secret Manager first, grant the runtime service account Secret Accessor access (the local deployment script does this), and set the repository variable `FLAGSMITH_ENABLED=true`. The workflow references the Secret Manager secret only when enabled; it never reads or passes the secret value in GitHub Actions. Omitting the variable preserves deployments without Flagsmith.

Cloud Run runtime can be overridden at deploy time:

```bash
CLOUD_RUN_MEMORY=2Gi \
CLOUD_RUN_CPU=1 \
CLOUD_RUN_MAX_INSTANCES=5 \
CLOUD_RUN_CONCURRENCY=10 \
bash deploy/deploy.sh
```

The container also sets JVM RAM percentages (`JAVA_TOOL_OPTIONS`) so heap scales with Cloud Run memory.

### Custom domain (anki.chelonix.org)

```bash
bash deploy/setup-domain.sh   # maps the domain, prints the CNAME to add at Gandi
bash deploy/check-domain.sh   # checks DNS propagation and SSL status
```

After DNS propagates, add `https://anki.chelonix.org/` to the **Authorized redirect URIs** of your Google OAuth client.

---

## User Flow

```
1. Sign in with Google
2. Enter a Japanese sentence
3. Click "Analyser" → tokens shown with reading on hover
4. Fill in the grammar point (or check "No grammar point")
5. Double-click tokens to add them to the vocabulary list
6. Click "✦ Generate Card" → AI generates the card (with grammar HTML diagram)
7. Review and edit (translation, grammar HTML, vocabulary) if needed
8. Click "🗂 Envoyer à Anki" → card is added to Anki
9. Click "＋ Nouvelle carte" to start over
```

---

## In-app Help

The authenticated app includes a French help center with a first-visit Card Agent tutorial and separate guides for Card Agent and the text library. Help content is modular under `src/main/resources/META-INF/resources/help/`: each feature module exports its tutorial steps and guide sections, and `help/catalog.js` registers the modules shown in the UI. To add help for a feature such as Mangas, add a module and register it in the catalog; the shared help center and tutorial controller do not need feature-specific changes.

Tutorial targets are CSS selectors in the feature module. They are highlighted only when visible, so users can skip actions and continue reading. The Card Agent tutorial uses a fixed local example instead of API/AI requests and disables sending its sample card to Anki. The completion preference is stored in the browser and does not sync between devices.

---

## Extensibility

### Adding a user config storage backend

1. Create a class implementing `UserConfigStore` in the `userconfig` package
2. Annotate with `@ApplicationScoped` and `@LookupIfProperty(name="anki.user-config.backend", stringValue="<id>")`
3. If active only in specific profiles, also add `@IfBuildProfile("<profile>")`
4. Set `anki.user-config.backend=<id>` in `application.properties`
