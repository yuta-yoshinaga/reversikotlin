---
name: mutation-proof
description: Check that a focused Kotlin test detects a one-literal mutation and restore the source bytes exactly.
allowed-tools: Read, Grep, Glob, Bash
argument-hint: "<file> <old-literal> <new-literal> -- <test command...>"
---

# Mutation Proof

Use a small change that should break a real assertion. The old literal must occur exactly once. The script restores the original bytes, including CRLF, before the baseline run.

The script reads the final Maven Surefire summary (`Tests run:`), whether Maven marks it INFO, ERROR, or WARNING. It ignores class-detail lines with elapsed time, so each test run is counted once. It sums test executions and failures/errors. Kotlin compile and test-compile failures are inconclusive. `PROVEN` requires at least one executed test and at least one failure after mutation, then a successful restored run. A successful mutated command with tests executed is `NOT PROVEN`. Zero executed tests, a compile failure, or a mutated command that fails without a failed test is `INCONCLUSIVE`. A failed restored command is `BROKEN BASELINE`. All outcomes except `PROVEN` exit 1. An ambiguous literal exits 3 without editing the file.

Example (verified against the repository test):

```bash
bash .claude/skills/mutation-proof/scripts/mutate.sh src/main/kotlin/reversi/domain/Color.kt 'fun isBlack(): Boolean = this == BLACK' 'fun isBlack(): Boolean = this == WHITE' -- mvn -B -ntp -Dtest=ColorTest test
```
