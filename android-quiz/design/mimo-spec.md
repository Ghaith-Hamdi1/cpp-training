# Reference style spec

Measured on 2026-11-10 from the reference app (Mimo) on a Samsung S21 FE (1080x2340, 480 dpi, so 1 dp = 3 px).
Screenshots stay local and are not part of this repository; this file records the measurements only.
We copy layout, proportions and motion. Artwork, mascot drawings, sounds and text are our own.

## Colour tokens (sRGB, measured)

| Token | Value | Where |
|---|---|---|
| bg | `#252746` | page body, prompt band, sheets behind content |
| bar | `#333661` | top bar, file tab strip, bottom action bar, answer sheet, stat chips |
| card | `#4A4D85` | path nodes, chapter header card, section cards |
| option | `#3F4273` | answer options, snippet tiles, progress track |
| blank | `#383B66` | empty code blank |
| code | `#1D1F32` | code panel in lessons |
| codeEditor | `#141522` | full editor in practice (darker) |
| dot | `#191B33` | path background dots |
| path | `#6E3EC8` | path connector line |
| primary | `#8D60E2` face, `#6338B4` edge | primary button |
| primaryDisabled | `#453E7B` | disabled submit and check button |
| progress | `#B89CED` fill on `#3F4273` | lesson and chapter progress |
| ok | `#97E58D` | right-answer border, praise title, code strings |
| bad | `#F6A0AC` | "Almost there!" title, wrong border |
| select | `#2EC5F2` | selected option border |
| streak | `#3890FA` | streak flame and day dot |
| coin | `#F5C33B` | coins, XP bolt |
| syntax keyword | `#A98292` | `let`, `if`, `else` |
| syntax function | `#956C59` | `console.log` |
| syntax punctuation | `#ADADAD` | brackets, semicolons |
| line number | `#535471` | editor gutter |

## Type

- Text: a geometric grotesque about 15 sp for body and prompts, 17 sp for answers.
- Headings, titles, numbers and code: monospace, bold for titles ("Lesson complete!", "Practice Past Topics", "Coding Else Statements").
- Code in lessons is about 16 sp mono; code in the practice editor is about 15 sp with line numbers.
- Praise title in the answer sheet about 20 sp, coloured `ok` or `bad`.

## Layout, per screen

### Lesson step (all types)
- Top bar `bar`, 72 dp: close X (left), progress pill 6 dp tall, flag icon (right, opens report sheet).
- Prompt band on `bg`, 14 dp side padding.
- Code area: **full width, edge to edge**, file tab strip `bar` (file name 14 sp, 40 dp tall), then `code` panel at least 85 dp tall. No rounded card.
- Options sit directly under the code area: 14 dp side margin, 16 dp radius, `option` fill, 6 dp gap, no visible edge. Small "(i) Tap the correct answer" hint above options in code questions.
- Bottom bar `bar` with Submit (primary, disabled `primaryDisabled`).

### Tap the snippets
- Blanks are inline boxes in the code (`blank`, 16x20 dp) with a blinking caret in the active blank.
- Toolbar on `bar`: reset (circular arrow), clear (backspace), check button 40 dp square, rounded 12 dp, at right.
- Tile tray below on `bar`: tiles `option`, 12 dp radius, 2 dp darker edge, centred, wrapping; a used tile leaves an empty `option`-coloured slot.
- Placed snippets are highlighted chips inline in the code.

### Typing
- Tapping the blank opens the system keyboard; a symbol bar sits above it (`_ = : " ( ) {` separated by thin dividers) with the check button at its right end.

### Answer sheet (correct / wrong)
- Rounded top 24 dp, `bar`, handle, robot (about 60 dp) left, two speech bubbles (outlined, 1 dp `card` line, 12 dp radius): title bubble and message bubble.
- Correct: rotating praise ("That's right!", "Great job!", "Spot on!", "Well done!", "Fantastic!") plus "Let's keep it going.", one primary Continue.
- Wrong: "Almost there!" in `bad` plus a specific hint ("Make sure to pick =, followed by \"apple\"."), buttons Skip (secondary) and Try again (primary). Try again resets the exercise; it does not reveal the answer.

### Explainer steps
- Text with inline code chips, a centred code line, and an illustration of the idea (a labelled box; the value chip flies into the box). Continue at the bottom.

### Lesson complete sequence
1. "Calculating your progress..." with the robot, about 1.5 s.
2. Lesson complete: large illustration (robot reading, steam from a mug), mono title, subtitle, a three-column stat card (Exercises, XP Earned, Accuracy, each with an icon), a daily-goal gradient bar (purple to green) filling with "Daily goal conquered! 130/100 XP", primary "Collect reward".
3. Reward: coin counter chip top right, robot with coin stacks, "You earned 20 coins!" with the number in `coin`.
4. Streak: big `streak` flame with a number badge, sparks rising, "You've started a streak!", a week strip in an outlined card; today's dot grows, fills and pops a check. Share link top right.
5. League progress: badge, title, rank card. (Ours: personal best for endless practice.)

### Learn tab
- Chips row on `bar`: coins, keys, streak. Each opens a sheet (store, keys, Activity calendar).
- Sticky header card `card`, 22 dp radius: course name (dim), chapter title (mono), progress pill. Tapping it opens the course overview.
- Path: nodes 80 dp, 22 dp radius, 3D edge; states: done (purple), current (ring + popover "Continue learning"), in progress (circular ring with "2/3"), locked; practice node is a circle with a bolt.
- Project cards inline in the path ("Project / Bot - Part 1" with code-window preview).
- End of section: "On track to unlock by Nov 24" card with an archway illustration and "Continue next".

### Course overview
- Header "Career path / Python Developer" with a switch-course button; certificate card with progress; est. completion and daily pace tiles; vertical timeline of sections, each with a percentage ring, description, section project card and "Est. section completion".

### Activity sheet (streak chip)
- Month calendar, today ringed, streak days filled `streak`; three stat tiles (day streak, XP today, league).

### Practice tab
- Hero band, light lavender gradient: "DAILY REVIEW" pill, mono title, "9 min", animated robot (workout), primary Start now.
- "Practice Past Topics" with See all, horizontal cards; "Your Practice Progress" outlined split card; Playgrounds list with "Create new".
- Practice runs a real editor: tabs `script.js` / `Console`, RUN button, line numbers, current-line highlight, floating check button; RUN switches to Console with a "Run" header and output.

### Profile and settings
- Profile: avatar with plan badge, name, three stat tiles, "Share my progress", friends, certificate lists (badge icon, title, percent ring), dashed empty state for trophies.
- Settings: grouped list, small section labels, rows with outline icons and trailing values or switches, Log out as an outlined button, version footer.
- Report sheet: "Report Exercise" title, radio list of reasons, Report button.

## Motion (measured from 15 fps screen recordings)

| What | Behaviour | Duration |
|---|---|---|
| Step change | old step slides left out, new slides in from right | about 300 ms |
| Progress pill | animates to the new value | about 400 ms |
| Tile to blank | tile shrinks out of the tray, chip appears in the blank | about 200 ms |
| Answer sheet | slides up from the bottom; robot appears, title bubble then message bubble pop in | sheet 250 ms, bubbles staggered 150 ms |
| Robot | blinks; on a right answer its face changes to a pixel tick, sparkles appear | loop |
| Lesson complete | "Calculating" robot, then the screen fades in; goal bar fills left to right | 1.5 s, then 800 ms fill |
| Coins | counter ticks, robot cycles expressions (eyes, sparkle, heart eyes) | 2 to 3 s |
| Streak | today's dot grows and fills, check pops; sparks rise from the flame | 600 ms, then loop |
| Buttons | 3D: face moves down onto the edge while pressed | 80 ms |
