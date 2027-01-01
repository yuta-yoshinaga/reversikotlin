# ReversiKotlin

## Overview

ReversiKotlin serves a browser Reversi game. The Kotlin server applies the game rules, chooses CPU moves, and returns drawing events to the shared page.

## Requirements

Use JDK 25 and Maven. Docker is needed to build and smoke test the production image. Node.js 26 and npm are needed for the shared page browser tests.

## Commands

- `mvn package` builds `target/reversikotlin.jar`; run it from the repository root with `java -jar target/reversikotlin.jar`.
- `mvn test` runs Kotlin tests.
- `scripts/ktlint.sh` checks formatting; `scripts/ktlint.sh format` formats Kotlin sources.
- `mvn verify` runs tests and the JaCoCo coverage gate.
- `.claude/receipt-check.sh` runs ktlint and Maven verify; `quick` runs Maven test compilation only.
- `scripts/shared-page.sh check` checks the shared page copy.
- `scripts/hooks-test.sh` runs the agent hook tests.
- `scripts/api-docs.sh` builds Dokka HTML in `_site/`.
- `scripts/audit.sh` scans Maven dependencies, including transitive dependencies, with OSV Scanner.
- `scripts/smoke-image.sh reversikotlin` checks a built Docker image.

## Architecture

`src/main/kotlin/reversi/domain/` contains the board, rules, CPU, and game state. `usecase/` runs game operations. `adapter/` translates requests and builds replies. `infrastructure/` serves HTTP routes, assets, sessions, cookies, and `/version`.

The session store is in memory. After a restart, the game is restored from the browser's game cookie. If the cookie format changes, increase its version and continue reading the previous version.

The authoritative page and server contract is [reversigo's `docs/page-server-contract.md`](https://github.com/yuta-yoshinaga/reversigo/blob/develop/docs/page-server-contract.md).

`public/` is a copy of the tag in `scripts/shared-page.version`. Do not edit it here. Make page changes in reversigo, then run `scripts/shared-page.sh sync <tag>`.

`src/test/resources/golden/` records the Go version's behavior. Do not change expected results to match an implementation. Recreate the records only with the generation scripts in reversirust, then copy the resulting files here. Line coverage for `reversi.domain`, `reversi.usecase`, and `reversi.adapter` must remain at least 80%.

## Shared hooks

The files in `.claude/hooks/shared-hooks.manifest` are exact copies from repo-standards, at the commit in `scripts/shared-hooks.conf`. CI fails when a copy differs. Change them in repo-standards, then run `scripts/shared-hooks.sh sync <SHA>` here with a commit of its `main`. Run `scripts/hooks-test.sh` after changing `.claude/` or `.agents/`.

## Skills, agents, and rules

Use `.claude/skills/land-pr` to check required PR gates and `.claude/skills/mutation-proof` to verify that a focused Kotlin test catches a mutation. The `vacuous-test-hunter` agent reviews Kotlin tests for assertions that miss claimed behavior. Repository contracts and Kotlin development rules are in `.agents/rules/` and `.claude/rules/kotlin.md`.

## Testing

Run the relevant Maven tests for a focused change, and use `scripts/shared-page.sh check` after page-related changes. CI builds and smoke tests the Docker image and runs the shared page browser tests against this server.

## Git workflow

`develop` is the default branch and the target for pull requests. A push to `master` deploys production and creates a GitHub Release. Pushes, pull requests, and merges require an explicit instruction in the current session.

The Verify Deploy workflow checks production after pushes to `master` and daily. The Vulnerability Check workflow scans dependencies on pull requests to `develop` or `master`, weekly, and when started manually. CodeQL analyzes Kotlin with a manual Maven build; keep Kotlin below 2.5.0 until the pinned CodeQL supports Kotlin 2.5. Render deploys `master` using the root Dockerfile. The service is `reversikotlin`, its health check is `/`, and its Build Filter is `Dockerfile, .dockerignore, pom.xml, src/main/**, public/**`. When adding a file used by the image, add it to this list and to Render's Build Filter. When changing Render's Build Filter, update `scripts/verify-deploy.sh` to keep its site file list in sync. `render.yaml` carries this service configuration and the same Build Filter; Render reads this file from `develop`.

`/version` returns the commit that is running.

`.github/workflows/api-docs.yml` builds Dokka documentation and publishes it at https://yuta-yoshinaga.github.io/reversikotlin/ on pushes to `develop`. Public declarations need KDoc and Dokka warnings fail the build; private and internal declarations are included in the generated pages. The Dokka goal is run by `scripts/api-docs.sh`, not by `mvn verify`.

## Renovate

Only JDK versions with long-term support (25, 29, 33, and so on) are offered, in one pull request for every build file; update the JDK number in the documents by hand. ktlint and OSV Scanner arrive as "checked downloads": write the new `sha256` in `scripts/ktlint.sh` or `scripts/audit.sh` by hand, or CI fails.

## Commit message format

Use Conventional Commits: `<type>[optional scope]: <description>`. Use a short, lowercase, imperative description without a period. Common types are `feat`, `fix`, `refactor`, `perf`, `docs`, `test`, `ci` and `chore`.

## Core principles

- Keep the Kotlin behavior aligned with the Go golden records.
- Keep the shared page unchanged in this repository; update it in reversigo and sync its release tag.
- Preserve the page and server contract when changing the HTTP interface or cookies.
- Keep production image inputs in sync with Render's Build Filter.
