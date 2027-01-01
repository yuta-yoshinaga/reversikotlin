---
globs: ["**/*.kt"]
---
# Kotlin Development Rules

- Format Kotlin files with `scripts/ktlint.sh format`.
- Follow TDD: write a failing test, make it pass, then refactor.
- Keep dependencies pointing inward: infrastructure -> adapter -> usecase -> domain.
- Keep tests deterministic by replacing randomness with `Picker`.
- Do not change `src/test/resources/golden/` expected values to match an implementation.
- Keep line coverage for domain, usecase, and adapter at 80% or higher.
- Keep public API declarations documented; API docs build with Dokka.
