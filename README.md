# 🎵 Melody Search Backend Server

This project is the backend server for the Melody Search application. It is designed to run in a Docker container on an
AWS EC2 instance.

---

## 📁 Project Structure Overview

<pre> <code> 
project-root/
├── lib/ # Contains all required JAR files 
├── META-INF/ # Contains manifest.txt for identifying the main class 
├── out/ 
│ ├── artifacts/ # Contains the compiled JAR file 
│ ├── javadoc/ # Auto-generated documentation 
│ └── production/ # Compiled production code 
├── src/ 
│ ├── exceptions/ # Custom internal exceptions 
│ ├── music/ # Core music-related Java objects 
│ ├── parser/ # Specialized music parsers
│ ├── serverCode/ # Full HTTP server stack 
│ ├── txtFiles/ # Documentation links
│ └── workers/ # Core indexing/searching logic 
└── Dockerfile # Dockerfile for containerizing the backend </code> </pre>
---

## 📦 Core Components

### 🔧 `lib/`

- Contains all required `.jar` libraries.
- Used by `src/scripts/jarAndDockServer`.

### 🗂️ `META-INF/`

- Contains `manifest.txt` to identify the main class for the server.
- Used in `jarAndDockServer`.

### 🧾 `out/`

- `javadoc/`: Auto-generated Java documentation.
- `artifacts/melodySearchBackend.jar`: Compiled executable JAR.
- `production/`: Built production code.
- **Note:** Always rebuild the JAR after changes—this is what the Docker container runs.

---

## 🧑‍💻 Source Code Overview (`src/`)

### `exceptions/`

- Contains a single internal exception: `Empty`, used for parsing-related logic.

### `music/`

- Core music domain objects:
    - `Chord`, `Document`, `KeySig`, `Measure`, `Note`

### `parser/`

- Specialized parsers for each music object.
- Also includes:
    - `AccidentalTracker`: For proper interval logic
    - `MetaDataParser`: Parsing MEI metadata

### `serverCode/`

Handles HTTP request/response lifecycle:

1. `HttpServer` attaches endpoint handlers
2. Handlers (in `Handlers/`) deserialize requests (`Requests/`), process with `Services/`
3. `Services` return a `Response` object (`Responses/`), serialized and sent back by handler

**Example flow:**

Endpoint: /addMusic → HanAddMusic → ReqAddMusic → AddMusic → ResAddMusic → response sent

### `txtFiles/`

Contains:

- Elasticsearch documentation links

### `workers/`

Key backend logic lives here:

- `ElasticProcessor`: Core indexing and search logic
- `Indexer`: Indexes database via `HttpServerProxy`. Used in the script `indexDatabase`
- `Record`: Core document structure indexed and retrieved by Elasticsearch

---

## 🐳 Docker Setup

- `Dockerfile` configures the container, env file not in GitHub.
- Only modify this if you're familiar with Docker.

---

## 📄 Documentation

- **Generated Javadocs**: Found in `out/javadoc`
- **Additional Notes**: See `src/txtFiles/documentationLinks`
- **Inline Comments**: The codebase is well-commented for clarity

---

## 📬 Questions?

For deeper configuration changes or technical questions, please reach out directly. Ensure you understand all
dependencies before modifying core components.

---

## ✅ Final Notes

> Good luck, and happy searching!