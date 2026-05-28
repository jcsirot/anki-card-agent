# Copilot Instructions — Anki Card Agent

## Build & Run

```bash
# Development (hot reload, Quarkus Dev Mode)
export GEMINI_API_KEY=your_key_here
mvn quarkus:dev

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
| `resource` | REST endpoints: `CardResource`, `NotePayloadResource`, `AnalysisResource` |
| `anki` | AnkiConnect data types (`AnkiNote`, `AnkiConnectRequest`, …) + `AnkiNoteMapper` |
| `analysis` | `MorphologicalAnalyzer` (Kuromoji wrapper) + `Token` record |
| `furigana` | `FuriganaAnnotator` interface, `KuromojiAnnotator`, `FuriganaService` |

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

### Vocabulary HTML is pre-rendered server-side
`AnkiNoteMapper.toFields()` renders vocabulary as an HTML string in the `Vocabulary` field because Anki card templates do not support loops. CSS classes (`type-verb-tr`, `type-noun`, etc.) match the styles in `src/main/resources/anki-templates/style.css`.

### Domain model uses Java records
`AnkiCard`, `GrammarSection`, `VocabularyItem`, and `Token` are all immutable Java records. `AnkiNoteMapper` is a pure static utility with a private constructor.

### Frontend
Vanilla JS in `src/main/resources/META-INF/resources/` — no build step, served directly by Quarkus. `app.js` handles UI logic; `anki.js` is a dedicated module for the AnkiConnect call.

### Configuration
Copy `.env.example` to `.env` and set `GEMINI_API_KEY`. All tuneable properties are in `src/main/resources/application.properties` (`anki.connect-url`, `anki.deck-name`, `anki.note-type`, `anki.furigana.provider`, Gemini model id).

### Anki note type fields
The expected Anki note type fields are: `Sentence`, `SentenceWithFurigana`, `Translation`, `Image`, `GrammarPoint`, `GrammarDefinition`, `GrammarConstruction`, `Vocabulary`. HTML templates are in `src/main/resources/anki-templates/`.
