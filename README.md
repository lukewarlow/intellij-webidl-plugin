# WebIDL for IntelliJ

[![Build](https://github.com/lukewarlow/intellij-webidl-plugin/actions/workflows/build.yml/badge.svg)](https://github.com/lukewarlow/intellij-webidl-plugin/actions/workflows/build.yml)

<!-- Plugin description -->
WebIDL support for IntelliJ-based IDEs. Edit `.webidl` and `.idl` files with completion, navigation, and refactoring tools that understand web platform API definitions.

- Syntax highlighting, code formatting, folding, and automatic bracket pairing
- Completion for types, keywords, extended attributes, and global names
- Go to Definition, Find Usages, and rename for named types
- Navigation between inheritance, partial definitions, mixins, and global exposure declarations
- Structure View and symbol search for definitions and members
- Quick documentation and links to the WebIDL and HTML specifications
- Inspections for unresolved references, inheritance cycles, duplicate declarations, and invalid extended-attribute forms

Supports common browser extensions alongside standard WebIDL. Validation catches many editing mistakes, but does not cover every WebIDL rule. Missing generated or external definitions may appear as unresolved references.
<!-- Plugin description end -->

## Build and try it

Requires JDK 25 and an IntelliJ-based IDE on platform 2026.3 (build 263) or later.

```sh
./gradlew runIde        # Try the plugin in an isolated IDE
./gradlew test          # Run the tests
./gradlew buildPlugin   # Build an installable ZIP
./gradlew verifyPlugin  # Check IDE compatibility
```

Install the ZIP from `build/distributions/` using **Settings → Plugins → ⚙ → Install Plugin from Disk**.

To build against an IDE you already have installed, add `-PlocalIdePath=/path/to/IDE` (use the `.app` directory on macOS).

## Development

The plugin uses a native IntelliJ lexer and PSI parser, with file-based indexes for project navigation and completion. The [representative IDL fixtures](src/test/testData/representative/README.md) are useful for tests and for trying editor features manually.

To run the optional browser corpus tests against local checkouts:

```sh
./gradlew test --tests '*WebIDLBrowserCorpusTest' \
  -PwebidlCorpusRoots=blink=/path/to/chromium/src/third_party/blink/renderer,firefox=/path/to/firefox/dom/webidl
```

These tests leave the checkouts untouched and write reports to `build/reports/browserCorpus/`. Reports need review: browser sources can include syntax tests, generated dependencies, and intentionally incomplete definitions.
