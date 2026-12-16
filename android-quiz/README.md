# C++ Quiz for Android

Learn and quiz yourself on C++, offline:

- Seven courses of short lessons, with compiler-checked questions, step-throughs of code with a memory view, build-the-code and fix-the-code exercises.
- Quick quizzes across the topics you choose, review of your mistakes, endless generated questions, and CppQuiz puzzles.
- Progress: understanding per topic and lesson, what to revise next, a streak against a daily goal, and every past session.

The website's [App courses](https://ghaith-hamdi1.github.io/cpp-training/courses.html) page runs the same content, and reads and writes the same backup file (Settings, Backup).

## Build

JDK 17 and the Android SDK with platform 37.2 are needed.

```sh
./gradlew testDebugUnitTest   # data, migration, backup and domain tests
./gradlew assembleDebug        # app/build/outputs/apk/debug
./gradlew assembleRelease      # R8, with the checked-in Baseline Profile
```

With an emulator or phone connected:

```sh
./gradlew connectedDebugAndroidTest                    # UI tests
./gradlew :app:generateBaselineProfile \
  -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.enabledRules=BaselineProfile
./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.enabledRules=Macrobenchmark   # cold start
```

## Layout

| Package | What is in it |
|---|---|
| `data` | Content assets (kotlinx.serialization), the answer log (`answers.jsonl`, `sessions.jsonl`), settings in DataStore, endless memory, backup |
| `domain` | Pure logic: the catalog, mastery, streaks, the quiz picker, exercise checking, the endless generator |
| `app` | `AppContainer` (manual dependency injection), navigation, reminders (WorkManager), sounds |
| `ui` | Theme and shared components: code blocks with highlighting, option cards, rings and bars |
| `feature` | Screens: `learn`, `play` (the lesson and quiz player), `practice`, `progress`, `settings` |

The content in `src/main/assets` is generated: edit `content/` and the site quizzes, then run `node tools/export-android-content.mjs` from the repository root.

## Upgrading from 1.x

Installing 2.0 over 1.x keeps everything. Answers and sessions are read as they are. Settings, finished lessons, missed items and endless records move to DataStore on first start. Hearts, XP, badges and the placement test are gone.

Design notes are in [design/m3-spec.md](design/m3-spec.md).
