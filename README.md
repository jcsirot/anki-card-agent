# Anki Card Agent

AI-powered web application for generating Anki flashcards to learn Japanese, backed by Google Gemini.

## Table of Contents

- [Features](#features)
- [Architecture](#architecture)
  - [Java Packages](#java-packages)
  - [Frontend](#frontend)
  - [Anki Templates](#anki-templates)
- [Prerequisites](#prerequisites)
- [Configuration](#configuration)
  - [AnkiConnect CORS](#ankiconnect-cors)
- [Build & Run](#build--run)
  - [Development mode](#development-mode-hot-reload)
  - [Production build](#production-build)
  - [Native build](#native-build-graalvm)
- [Tests](#tests)
- [User Flow](#user-flow)
- [Extensibility](#extensibility)

---

## Features

- **Morphological analysis** of the example sentence (tokenisation, reading, part-of-speech) via Kuromoji
- **AI card generation** (Gemini): translation, grammar point, vocabulary in context
- **Automatic furigana** on the Anki card back (native `漢字[かんじ]` format)
- **Inline editing** of all fields before sending (translation, grammar, vocabulary)
- **Direct send to Anki** from the browser via AnkiConnect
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
        AR["AnalysisResource\nPOST /api/analyze"]
        CR["CardResource\nPOST /api/cards"]
        NPR["NotePayloadResource\nPOST /api/anki/note-payload\nGET /api/anki/config"]
        MA["MorphologicalAnalyzer\n(Kuromoji)"]
        AI["AnkiCardAiService"]
        NM["AnkiNoteMapper"]
        FS["FuriganaService"]
        KA["KuromojiAnnotator"]
    end

    Gemini["Google Gemini API"]
    AnkiConnect["AnkiConnect\n(port 8765)"]

    UI -->|"1. analyze"| AR
    AR --> MA
    UI -->|"2. generate"| CR
    CR --> AI
    AI -->|"LLM call"| Gemini
    UI -->|"3. note-payload"| NPR
    NPR --> NM
    NPR --> FS
    FS --> KA
    AnkiJS -->|"4. addNote (direct)"| AnkiConnect
```

### Java Packages

All packages are under `org.chelonix.anki`.

| Package | Role |
|---|---|
| `agent` | `AnkiCardAiService` interface — system & user prompts |
| `card` | Domain model: `AnkiCard`, `GrammarSection`, `VocabularyItem`, `PartOfSpeech` |
| `resource` | REST endpoints: `CardResource`, `NotePayloadResource`, `AnalysisResource` |
| `anki` | AnkiConnect client + `AnkiCard → Anki fields` mapping |
| `analysis` | Kuromoji morphological analyser + `Token` record |
| `furigana` | `FuriganaAnnotator` interface, `KuromojiAnnotator` implementation, `FuriganaService` |

### Frontend

Files located in `src/main/resources/META-INF/resources/`.

| File | Role |
|---|---|
| `index.html` | Page structure |
| `style.css` | Styles |
| `app.js` | UI logic — analysis, generation, inline editing, rendering |
| `anki.js` | Dedicated module for sending notes to AnkiConnect (called from the browser) |

### Anki Templates

HTML/CSS files in `src/main/resources/anki-templates/` to copy into your Anki note type.

Fields used: `Sentence`, `SentenceWithFurigana`, `Translation`, `Image`, `GrammarPoint`, `GrammarDefinition`, `GrammarConstruction`, `Vocabulary`.

---

## Prerequisites

| Tool | Minimum version |
|---|---|
| Java | 21 |
| Maven | 3.9+ |
| Anki Desktop | 2.1+ with the [AnkiConnect](https://ankiweb.net/shared/info/2055492159) add-on (code: `2055492159`) |
| Gemini API key | [Google AI Studio](https://aistudio.google.com/app/apikey) |

---

## Configuration

Copy `.env.example` to `.env` and fill in your API key:

```bash
cp .env.example .env
# edit .env and replace your_api_key_here
```

All configurable properties in `application.properties`:

| Property | Default | Description |
|---|---|---|
| `quarkus.langchain4j.ai.gemini.api-key` | `${GEMINI_API_KEY}` | Gemini API key (via env variable) |
| `quarkus.langchain4j.ai.gemini.chat-model.model-id` | `gemini-2.5-flash` | Gemini model |
| `anki.connect-url` | `http://localhost:8765` | AnkiConnect URL returned to the browser |
| `anki.deck-name` | `Default` | Target Anki deck |
| `anki.note-type` | `Japanese Sentence Card` | Anki note type name |
| `anki.furigana.provider` | `kuromoji` | Furigana provider (`kuromoji` or `ai` — future) |

### AnkiConnect CORS

Because the browser sends notes directly to AnkiConnect, you must allow the server's origin.
In Anki → **Tools → Add-ons → AnkiConnect → Config**, add:

```json
"webCorsOriginList": [
    "http://localhost",
    "http://localhost:8080"
]
```

Restart Anki after saving.

---

## Build & Run

### Development mode (hot reload)

```bash
export GEMINI_API_KEY=your_key_here
mvn quarkus:dev
```

Application: <http://localhost:8080>  
Swagger UI: <http://localhost:8080/q/swagger-ui>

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
mvn test
```

`AnkiConnectClientTest` is automatically skipped when Anki is not running on `localhost:8765`.

---

## User Flow

```
1. Enter a Japanese sentence
2. Click "Analyser" → tokens shown with reading on hover
3. Fill in the grammar point (or check "No grammar point")
4. Double-click tokens to add them to the vocabulary list
5. Click "✦ Generate Card" → AI generates the card
6. Review and edit (translation, grammar, vocabulary) if needed
7. Click "🗂 Envoyer à Anki" → card is added to Anki
8. Click "＋ Nouvelle carte" to start over
```

---

## Extensibility

### Adding a furigana provider (e.g. `ai`)

1. Create `AiFuriganaAnnotator implements FuriganaAnnotator` in the `furigana` package
2. Implement `providerId()` → `"ai"` and `annotate(String sentence)`
3. Annotate with `@ApplicationScoped`
4. Set in `application.properties`: `anki.furigana.provider=ai`

No other changes needed — `FuriganaService` automatically selects the implementation by its `providerId()`.
