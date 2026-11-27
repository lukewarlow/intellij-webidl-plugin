<!-- Keep a Changelog guide -> https://keepachangelog.com -->

# intellij-webidl-plugin Changelog

## [Unreleased]

## [0.0.5] - 2026-11-27

- Autocomplete for types, extended attributes, globals and mixins, with templates for generic types.
- Code formatting and style settings, plus automatic brackets and semicolons while typing.
- Structure View, Go to Class/Symbol, and gutter navigation for partials, mixins and exposure.
- Spec links for built-in types and WebIDL/HTML extended attributes.
- Navigation for `Global`, `Exposed` and `PutForwards`, with signatures and comments in quick documentation.
- Errors for invalid declarations, unresolved names, duplicates and cycles.
- Browser IDL compatibility fixes.
- Clearer syntax highlighting for types, members, extended attributes and literals.

## [0.0.4]

- Rewrite the lexer and parser for better performance and handling of incomplete IDL.
- Improve cross-file navigation, Find Usages and rename.
- Update build tooling and require IntelliJ 2026.3 or later.

## [0.0.3] - 2025-07-17

- Drop `async` keyword.
- Swap `async iterable` for `async_iterable`.

## [0.0.2] - 2025-07-17

### Added

- Added support for Chromium specific [ExtendedAttribute=("string1","string2")] syntax.

## [0.0.1] - 2025-07-17

### Added

- Initial scaffold created from [IntelliJ Platform Plugin Template](https://github.com/JetBrains/intellij-platform-plugin-template)

[Unreleased]: https://github.com/lukewarlow/intellij-webidl-plugin/compare/v0.0.5...HEAD
[0.0.5]: https://github.com/lukewarlow/intellij-webidl-plugin/compare/v0.0.4...v0.0.5
[0.0.4]: https://github.com/lukewarlow/intellij-webidl-plugin/compare/v0.0.3...v0.0.4
[0.0.3]: https://github.com/lukewarlow/intellij-webidl-plugin/compare/v0.0.2...v0.0.3
[0.0.2]: https://github.com/lukewarlow/intellij-webidl-plugin/compare/v0.0.1...v0.0.2
[0.0.1]: https://github.com/lukewarlow/intellij-webidl-plugin/commits/v0.0.1
