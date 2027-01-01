---
trigger: always_on
---
# Kotlin Rules

- Format Kotlin files with `scripts/ktlint.sh`; run `scripts/ktlint.sh format` to format them.
- Run `mvn -B -ntp verify` for the tests and coverage gate.
- Follow TDD: write a failing test, make it pass, then refactor.
- Run focused tests with Maven Surefire, such as `mvn -B -ntp -Dtest=BoardTest test`.
- Dependencies point inward: infrastructure -> adapter -> usecase -> domain.
- Keep tests deterministic by replacing randomness with `Picker`.
- Do not change `src/test/resources/golden/` expected values to match an implementation.
- Keep line coverage at 80% or higher for the packages checked by JaCoCo in `pom.xml`.
