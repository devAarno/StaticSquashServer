# AGENTS.md — Guidelines for AI-Assisted Development

This document provides instructions for AI agents (including opencode, Qwen, Google AI) working on the Static Squash Server project.

---

## Project Overview

**Static Squash Server** — a lightweight web server for viewing static content from compressed archives without pre-extraction. Optimized for viewing Allure reports and similar static assets.

### Tech Stack

- **Java**: 25
- **Framework**: Helidon SE 4.5.6 (webserver, http-media, logging-jul)
- **Archive Handling**: Apache Commons Compress 1.28.0
- **CLI**: JCommander 3.0
- **Compression Libraries**: commons-io 2.22.0, xz 1.12
- **Build Tool**: Maven (shade plugin for fat JAR)
- **Target**: GraalVM Native Image support (native-maven-plugin, musl static)

### Test Stack

- **JUnit**: 6.1.3 (junit-jupiter, junit-bom)
- **Allure**: 3.1.1 (allure-junit-platform, allure-maven plugin)
- **Mockito**: 5.24.0 (mockito-core, mockito-junit-jupiter) + byte-buddy-agent
- **Helidon Testing**: helidon-webserver-testing-junit5, helidon-webclient
- **Coverage/Quality**: JaCoCo 0.8.16, SonarQube scanner, slf4j-nop

### Supported Archive Formats

- `.zip`
- `.tar.gz` (`.tgz`)
- `.tar.xz`

---

## Sources for Analysis

When working on this project, consult the following sources (in priority order). They are the authoritative ground truth for how the application actually behaves today:

1. **Git history** — `git log --oneline` reveals the evolution and intent behind each change (e.g. the single-scan-worker design, Allure step wrapping, CRC32 checksum assertions).
2. **AI prompts** — `ai/*_prompt.txt` and `ai/00_task.txt`, `ai/arch_plan.md`, `ai/test_archive_design.md` document the original requirements and staged development plan.
3. **Source code** — `src/main/java/**` is the current implementation; always read it before writing new code.
4. **Dependencies** — Maven javadocs/sources (`mvn dependency:sources dependency:resolve -Dclassifier=javadoc`), **context7**, and official library docs.
5. **Tests** — `src/test/java/**` and the fixed archives in `src/test/resources/test_archives/` define expected behaviour and are the reference for assertion style.

---

## Mandatory Requirements

### Coding Standards

1. **Java 25 Features**: Use records, sealed classes, pattern matching, switch expressions, text blocks, `var`, Stream API, and Optional where appropriate.

2. **Immutability**: Use `final` and immutable objects everywhere where it doesn't lead to memory copying.

3. **Lazy Evaluation**: Apply lazy computations wherever possible.

4. **No Deprecated APIs**: Using methods marked `@Deprecated` is strictly prohibited. Always verify with:
   - Maven dependency javadocs: `mvn dependency:sources dependency:resolve -Dclassifier=javadoc`
   - **context7** MCP server for up-to-date documentation
   - Official library documentation

5. **Async Programming**: Respect Helidon SE's asynchronous, non-blocking architecture.

6. **Stream Processing**: Handle giant files via streaming — never load entire files into memory.

7. **No Pre-extraction**: Strictly forbidden to extract archives or individual files to disk.

### Concurrency Model

- The HTTP server runs on Helidon **virtual threads**.
- Archive scanning runs on a **single persistent platform thread** (`scan-thread`). It is started exactly once via `ensureScanStarted()` (CAS-guarded) and must never be restarted or duplicated.
- HTTP requests are delegated to the scan loop through an `ArrayBlockingQueue` of `RequestResponseTask`s; duplicate requests for the same entry share one buffered archive stream and fan out on a virtual-thread executor.
- Tasks not served in one pass are carried over ("tenured") for one more full scan before being treated as an error (2 full scans total).
- `stop()` sets a `stopping` flag, interrupts the scan thread, drains and fails queued tasks, and closes the fan-out executor.

### Architecture Constraints

- ❌ No authorization
- ❌ No encryption
- ❌ No caching (at this stage)
- ❌ No databases

### HTTP Requirements

- Set `Content-Type` header correctly based on file extension (via `MimeTypeResolver`)
- Return `404` for missing files
- Return `503 Service Unavailable` when the server is overloaded or stopping
- Return `500 Internal Server Error` for archive corruption / transfer failures
- Centralize error responses through `HttpResponses` (status + headers must be set before the response is committed)
- Stream file content directly from archive to Helidon response stream

### Logging

- Minimal logging using built-in Helidon logging (java.util.logging)
- No additional logging dependencies in production code (slf4j-nop is test-only)

---

## Testing & Allure Integration

Tests are a first-class part of the project. They use **Allure** for reporting, and every assertion is wrapped as an Allure **step** via the shared `AllureWrapper` helper.

### Test Infrastructure

- `src/test/java/ru/devaarno/staticsquashserver/AllureWrapper.java` — wraps JUnit assertions (`assertEqualsStep`, `assertTrueStep`, `assertThrowsStep`, etc.) so each assertion becomes an Allure step and, for `assertEqualsStep`, attaches an `Expected:`/`Actual:` attachment.
- `src/test/java/ru/devaarno/staticsquashserver/Messages.java` — centralizes frequently reused assertion messages as constants.
- `src/test/java/ru/devaarno/staticsquashserver/Crc32.java` — CRC32 checksum helpers and expected checksums for the fixed test archives.
- Fixed test archives live in `src/test/resources/test_archives/` (`test.zip`, `test.tar.gz`, `test.tar.xz`, `dot_test.tar.xz`, `big.tar.xz`).

### Assertion Messages Must Convey Context

Because each assertion becomes an Allure step whose **name is the assertion message**, the message is what a reader sees in the Allure report. Therefore:

- A message must **not merely restate the obvious logic of the assert** (e.g. `"Expected value should equal actual value"` adds nothing).
- It must **concisely convey context**: which file/entry/format/option is under test, and what outcome is expected.
- Prefer parameterized messages that interpolate the subject — e.g. `HTML_TYPE_SHOULD_BE_RESOLVED + fileName` ("HTML type should be resolved for index.html"), or `MSG_RESPONSE_STATUS + " 200 for " + path`.
- Reuse constants from `Messages.java` for frequently repeated phrasing; inline a short literal when the message is specific to one test.
- Keep messages short, accurate, and in English.

This directly improves how clearly each test's meaning is reflected in Allure reports.

---

## Agent Workflow

### 1. Search Before Writing

**Always** search the codebase for existing implementations before creating new classes or methods:

```bash
# Use grep to find similar patterns
grep -r "class.*Service" src/main/java
```

Prevent duplication of:
- Existing business logic
- Library capabilities
- Shared test helpers (`AllureWrapper`, `Messages`, `Crc32`)

### 2. Use context7 for Documentation

**Force use context7** for any library/framework questions:

```
1. Resolve library ID: context7_resolve-library-id
2. Query documentation: context7_query-docs
```

Priority sources (in order):
1. Maven repository javadocs (`~/.m2/repository/`)
2. **context7** MCP server
3. Apache Commons Compress docs: https://commons.apache.org/proper/commons-compress/examples.html
4. Tests in the codebase

### 3. Leverage Skills

Load appropriate skills based on task type:

| Task Type | Skill |
|-----------|-------|
| REST endpoints, HTTP status codes, API versioning, pagination, ProblemDetail errors, OpenAPI annotations | `api-design` |
| Architectural decisions, ADRs | `architecture-decision-records` |
| Library documentation, setup, CLI tools | `context7` |
| opencode configuration | `customize-opencode` |
| Large Java codebase navigation | `iterative-retrieval` |
| Java 17+ idioms (records, sealed types, pattern matching, streams) | `java-coding-standards` |
| Java 17–25 policy, pitfalls, refactoring | `java-engineer` |
| Modern Java patterns, Spring Boot | `java-patterns` |
| JUnit testing | `junit` |
| New feature/bug fix implementation | `search-first` |
| Session compaction, context management | `strategic-compact` |
| TDD workflow (RED → GREEN → REFACTOR) | `tdd-workflow` |
| Quality gates, verification pipeline | `verification-loop` |

### 4. MCP Server Usage

Use MCP servers for:
- **context7**: Up-to-date library documentation
- Resource templates for structured data access

---

## Project Structure

```
src/main/java/ru/devaarno/staticsquashserver/
├── Main.java                      # Application entry point
├── archive/
│   ├── ArchiveParser.java         # Parser interface (initScan, forEachEntry, format)
│   ├── AbstractTarArchiveParser.java
│   ├── TarGzArchiveParser.java
│   ├── TarXzArchiveParser.java
│   ├── ZipArchiveParser.java
│   ├── ArchiveParserFactory.java  # Format detection & parser selection
│   ├── ArchiveDescriptor.java     # Immutable archive metadata (path, format, entries)
│   ├── ArchiveEntryInfo.java      # record: path, size, mediaType, modificationTime
│   └── ArchiveFormat.java         # enum: ZIP, TAR_GZ, TAR_XZ
├── cli/
│   ├── CliConfig.java             # CLI configuration (JCommander)
│   ├── PortValidator.java
│   └── ArchiveValidator.java
├── contentprovider/
│   ├── ContentProvider.java       # Queue + single scan worker + streaming
│   └── RequestResponseTask.java
├── mime/
│   └── MimeTypeResolver.java      # Extension → MediaType (switch expression)
└── server/
    ├── ArchiveWebServer.java      # HTTP routes, request handling
    └── HttpResponses.java         # Central error-response factory

src/test/java/ru/devaarno/staticsquashserver/
├── AllureWrapper.java             # Assertions wrapped as Allure steps
├── Messages.java                  # Shared assertion messages
├── Crc32.java                     # CRC32 helpers & expected checksums
├── archive/                       # Parser, descriptor, corrupted & dot-prefix tests
├── cli/CliConfigTest.java
├── contentprovider/               # ContentProvider unit tests + FakeServerResponse
├── mime/MimeTypeResolverTest.java
└── server/                        # Integration, error-handling, shutdown tests
    └── shared/CliConfigBuilder.java
```

### Key Components

1. **Main**: Parses CLI arguments, initializes server, installs shutdown hook.
2. **ArchiveWebServer**: Registers a GET route per archive entry, delegates serving to `ContentProvider`, handles 404/500/503 via `HttpResponses`.
3. **ContentProvider**: Owns the request queue and the single scan worker; streams entries directly from the archive without extraction.
4. **CliConfig**: CLI parameters (`-p/--port`, `-a/--archive`).
5. **MimeTypeResolver**: Maps file extensions to `MediaType` for correct `Content-Type`.

---

## Request Flow

```
┌─────────────┐
│  GET /path  │   (Helidon virtual thread)
└──────┬──────┘
       ▼
┌──────────────────────────┐
│ ContentProvider.fillOutput│  enqueue RequestResponseTask
│  → queue.offer(...)       │  → ensureScanStarted() (CAS, once)
└──────┬───────────────────┘
       ▼
┌──────────────────────────┐
│ Scan worker (platform    │  single persistent thread
│ thread) drains queue     │  tenured tasks carried 1 extra pass
└──────┬───────────────────┘
       ▼
┌──────────────────────────┐
│ Entry found? ──── No ───► 500 (after 2 scans) / 404 (unregistered)
│     Yes                  │
└──────┬───────────────────┘
       ▼
┌──────────────────────────┐
│ Stream entry → response  │  no extraction; set Content-Type
│ (fan-out on virtual      │  & Content-Length
│  threads for duplicates) │
└──────────────────────────┘
```

---

## Build & Run

### Build

```bash
# Standard JAR
mvn clean package

# Native Image
mvn -P native-image clean package

# Docker (BuildKit, multi-stage)
docker build --rm --target native -t static-squash-server:latest .
docker build --rm --target default -t static-squash-server:jvm .
```

### Run

```bash
java -jar target/StaticSquashServer.jar --port 8080 --archive path/to/archive.tar.gz
# short options also supported:
java -jar target/StaticSquashServer.jar -p 8080 -a path/to/archive.zip
```

### CLI Parameters

| Parameter | Short | Default | Required | Description |
|-----------|-------|---------|----------|-------------|
| `--port` | `-p` | 8080 | No | Server port (validated 1–65535) |
| `--archive` | `-a` | — | Yes | Path to archive file |
| `--help` | `-h` | — | No | Show help |

---

## Verification Commands

```bash
# Compile
mvn compile

# Run tests (produces target/allure-results + JaCoCo coverage)
mvn test

# Generate Allure report
mvn allure:report

# Check for deprecated API usage
mvn compiler:compile -X  # Enable debug to see warnings

# Static analysis
mvn sonar:sonar
```

---

## Commit Convention

Use **Conventional Commits** with scopes:

```
<type>(<scope>): <description>
```

### Scopes

| Scope | Area |
|-------|------|
| `ai` | AI generation, prompts, skills |
| `archive` | Archive handling (ZIP, TAR, XZ) |
| `cli` | Command-line interface |
| `contentprovider` | ContentProvider component |
| `core` | Core project logic |
| `deps` | Dependencies, versions |
| `doc` | Documentation |
| `docker` | Dockerfile, container builds |
| `github` | GitHub integration |
| `log` | Logging |
| `mime` | MIME type resolution |
| `native` | Native image, shading |
| `server` | Web server, ArchiveWebServer, HttpResponses |
| `spell` | Typo fixes |
| `test` | Tests (general) |

### Examples

```bash
feat(server): add request queue for duplicate merging
fix(archive): handle corrupted ZIP gracefully
refactor(contentprovider): use stream-based reading
refactor(test): wrap assertions in Allure steps for report integration
build(deps): upgrade commons-compress to 1.28.0
```

---

## Token Budget

- **Target limit**: 100,000 tokens per session
- Use `strategic-compact` skill when approaching limits
- Summarize progress when switching major tasks

---

## License

- **Code**: AGPL-3.0
- **Prompts/Data in `/ai`**: CC BY-SA 4.0

---

*Last updated: 2026-11-14*

<!-- CODEGRAPH_START -->
## CodeGraph

In repositories indexed by CodeGraph (a `.codegraph/` directory exists at the repo root), reach for it BEFORE grep/find or reading files when you need to understand or locate code:

- **MCP tool** (when available): `codegraph_explore` answers most code questions in one call — the relevant symbols' verbatim source plus the call paths between them, including dynamic-dispatch hops grep can't follow. Name a file or symbol in the query to read its current line-numbered source. If it's listed but deferred, load it by name via tool search.
- **Shell** (always works): `codegraph explore "<symbol names or question>"` prints the same output.

If there is no `.codegraph/` directory, skip CodeGraph entirely — indexing is the user's decision.
<!-- CODEGRAPH_END -->
