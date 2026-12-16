# Design spec: C++ Quiz 2.0 (Material 3)

The app follows Material 3, in light and dark, with the system theme by default.
This file replaces the earlier measurements of a reference app: nothing is copied from another product any more.
The code is the source of truth: `app/src/main/kotlin/com/cppquiz/ui/theme/Theme.kt` for tokens, `ui/components` for shared parts.

## Colour

- **Scheme.** A full M3 scheme built from one seed blue: `#2F6FE4` for light primary, `#B0C6FF` for dark.
  - From Android 12 the user can switch to wallpaper colours (Settings, "Colours from my wallpaper"). It is off by default.
- **Extra roles.** These are not in M3, so they live in `LocalExtraColors`, with a light and a dark value each.
  - `success` for right answers and finished lessons.
  - `warning` for "Shaky", retries and challenge lessons.
  - `streak` for the streak flame.
- **Code.** Syntax colours are a separate `CodeColors` set for each theme: keyword, type, string, number, comment, preprocessor and function.
  - Code sits on `surfaceContainer`; no colour is used for meaning alone.
- **Right and wrong.** Always shown with colour plus an icon and a word ("Correct", "Not quite"), and announced through a live region.

## Type

- **Text:** Inter (400, 500, 600, 700), mapped onto the M3 roles. Body text has looser line heights: 25 sp for bodyLarge, 21 sp for bodyMedium.
- **Code:** JetBrains Mono 14/21 sp, with ligatures off so `!=` and `->` read as typed.
- **Sizes are in sp.** They follow the system font scale. The app was checked at 200%.

## Layout

- **Navigation.** Learn, Practice and Progress.
  - A bottom bar below 600 dp wide.
  - A navigation rail from 600 dp, which includes phones in landscape.
  - Settings opens from the top bar of each tab.
  - Lessons and quizzes are full screen, with no bar.
- **Width.** Lists are at most 840 dp wide and the lesson player 720 dp, centred, so lines stay readable on tablets.
- **Spacing.** 16 dp page margins, 12 dp between cards, cards with 16 dp padding and M3 medium corners.
- **Touch targets.** At least 48 dp. Primary buttons are 48 to 52 dp tall and full width in the player's bottom sheet.
- **Edge to edge.** The window draws behind the system bars; scaffolds pad for insets.

## The lesson player

- **Top bar:** close (asks before quitting), the lesson title, "n of m" and a progress bar.
- **Steps:**
  - "Read" explanations.
  - Step-throughs: a highlighted line, a "Line N: …" caption, a memory view and the console.
  - Multiple choice, true/false, build-the-code from chips, fix-the-code in a text field, and CppQuiz puzzles.
- **Bottom sheet.** It holds Check. After an answer it shows the verdict, the explanation and Continue.
  - In lessons, a wrong answer offers "Try again" once and "Show answer".
  - Missed items come back at the end as "One more try".
- **Summary:** a ring with the first-try score, the items to look at again, and Done or Next lesson.

## Motion

- Short and functional: step changes slide and fade, rings and bars animate over 600 ms, and the code line highlight moves.
- With the system's "Remove animations" setting on, Compose's animation scale drops to zero and nothing moves.

## Sound and touch

- Four short sounds: tap, correct, wrong and complete. Haptics use `CONFIRM` and `REJECT` on Android 11 and later.
- Both can be turned off in Settings.
