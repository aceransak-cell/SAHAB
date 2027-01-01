# Suspendo source snapshot

- Source: https://github.com/suspendo-dev/suspendo
- License: MIT; upstream LICENSE preserved unchanged.
- Purpose: Kotlin coroutine-native embedded durable-execution library with journaled suspend steps, crash recovery, Postgres/SQLite backends, Ktor/Spring integrations, queues, schedules, signals, and test fault injection.
- Integration note: imported as a reference implementation only. Its core concepts may inform durable task state and recovery design, but it is a server-side Kotlin library with database/runtime dependencies, not a drop-in Android component. No SAHAB application code was changed and no build was run.
- Source branch: main
- Source commit: 0db3740dc9022066e108d3f3000f87d84a6800e7
- Destination: third_party/suspendo/
- Source tracked files: 403
- Imported tracked files: 403
- Blob SHA comparison: exact match
