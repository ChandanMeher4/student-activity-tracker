# StudyFlow — Student Activity, Coding & AI Mentor

**StudyFlow** is a native Android app built in Kotlin for tracking student daily study activities, assignments, class schedules, and competitive programming progress—paired with a context-aware AI Mentor, Duolingo-style gamification, and an interactive home-screen streak widget.

---

## Key Features

### 1. Activity, Task & Schedule Tracking (`Home` & `Planner`)
- **Daily Focus Dashboard:** Tracks today's completed tasks and daily XP goal progress in a unified dashboard with live streak and XP pills.
- **Session Logger:** Log focused study or development sessions (topic, domain, duration in minutes) to earn XP, consistency points, and advance your daily streak.
- **Assignment Tracker:** Manage assignments with subject tags, due dates, requirements, and status cycling (`Pending` → `In Progress` → `Submitted`, awarding XP upon submission).
- **Schedule Blocks:** Maintain daily classes and study blocks with check-off tracking directly from Home or Planner.

### 2. Context-Aware AI Mentor & Assignment Analyzer
- **Student-Context Injection:** Every prompt automatically includes the student's live profile: target career goal (e.g., *Full-Stack Developer*), LeetCode & CodeChef ratings and solved breakdowns, current streak, open tasks, and pending assignments.
- **Gemini API + Smart Offline Fallback:** Calls Google's Gemini API (`gemini-3.5-flash-lite`) when an API key is provided, and seamlessly falls back to a built-in rule-and-data-driven `SmartOfflineAdvisor` when offline or running without a key.
- **One-Tap Assignment Analyzer:** Tap **Analyze Plan** on any assignment card in **Planner** to generate and persist a 4-part execution plan (requirements, step-by-step build order, alignment with career goal, and a 25-minute starter sprint).
- **Clean Typography:** Lightweight markdown (`**bold**`, headings, bullets) is parsed into native Android `SpannableStringBuilder` spans via `UiFormatters`.

### 3. Competitive Programming Profile Sync (`Profile`)
- **LeetCode Sync:** Live GraphQL integration (`https://leetcode.com/graphql`) fetching contest rating, total solved, Easy/Medium/Hard distribution, and top solved problem tags.
- **CodeChef Sync:** Live public profile parser (`https://www.codechef.com/users/<handle>`) extracting current rating, star tier, peak rating, and problems solved.
- **Local Caching & Manual Fallback:** All fetched metrics persist locally, with **Edit manually** dialogs available anytime for offline demos or manual updates.

### 4. Duolingo-Style Gamification
- **Streaks & Streak Freezes:** Automatic consecutive-day streak tracking, 1-day missed-day protection when holding a Streak Freeze, and a free freeze awarded on every 7-day milestone (capped at 5).
- **Points & Freeze Shop:** Earn XP and points from tasks, study logs, schedule completions, and hitting daily XP targets (+10 bonus points); spend 50 points to equip a Streak Freeze.
- **Levels & Milestones:** Progressive XP level curve (`Apprentice` → `Explorer` → `Builder` → `Specialist` → `Architect` → `Grandmaster Learner`) and 8 unlockable milestone badges.

### 5. Home-Screen Streak Widget
- **State-Aware Mood:** Switches automatically between a deep-slate nudge theme (*"Extend your streak today"*) and an amber celebratory theme once you log activity for the day.
- **7-Day Consistency Row (`M T W T F S S`):** Reads distinct active dates from local SQLite logs to display checkmarks on completed days and an active ring on today.
- **Live Sync & One-Tap Pinning:** Auto-refreshes via `ACTION_WIDGET_REFRESH` whenever tasks or sessions are completed, offers direct **Start** / **Mentor** shortcuts into `MainActivity`, and can be pinned in one tap from **Profile → Pin Widget** (Android 8.0+).

---

## Architecture & Tech Stack

| Layer | Implementation |
| --- | --- |
| **Language & Build** | Kotlin, Gradle `9.6.0`, Android Gradle Plugin `9.5.1`, Java 11 target |
| **SDK Targets** | `minSdk = 24` (Android 7.0), `compileSdk = 37`, `targetSdk = 37` |
| **UI Layer** | XML Views, ViewBinding, Material Components (`1.12.0`), Fragments, `RecyclerView`, edge-to-edge `WindowInsetsCompat` |
| **State & Concurrency** | Kotlin Coroutines (`1.9.0`), Lifecycle `repeatOnLifecycle`, `StateFlow<DashboardSnapshot>` |
| **Local Persistence** | SQLite (`StudyFlowDbHelper`) + `SharedPreferences` (`ProfileStore`) |
| **Networking** | `HttpURLConnection` + `org.json` (LeetCode GraphQL, CodeChef HTML parser, Gemini REST API) |
| **App Widget** | `AppWidgetProvider` (`StreakWidgetProvider`) + `RemoteViews` |

---

## Project Structure

```text
app/src/main/
├── AndroidManifest.xml
├── java/com/example/project/
│   ├── MainActivity.kt                  # Single-activity shell, bottom nav, edge-to-edge insets
│   ├── StudyFlowApp.kt                  # Application singleton holding StudyFlowRepository
│   ├── data/
│   │   ├── ProfileStore.kt              # SharedPreferences persistence for StudentProfile
│   │   ├── StudyFlowDbHelper.kt         # SQLite tables (tasks, assignments, schedule, logs, chat, badges)
│   │   └── StudyFlowRepository.kt       # Single source of truth + widget refresh broadcasts
│   ├── gamification/
│   │   └── GamificationEngine.kt        # Streak math, freeze recovery, levels, badges, 7-day week slots
│   ├── model/
│   │   └── Models.kt                    # Immutable domain models & DashboardSnapshot
│   ├── network/
│   │   ├── AiTutorService.kt            # Gemini API client + SmartOfflineAdvisor fallback
│   │   └── CompetitiveProfileService.kt # LeetCode GraphQL & CodeChef HTML parsers
│   ├── ui/
│   │   ├── HomeFragment.kt              # Dashboard, daily progress, tasks, session logger, timeline
│   │   ├── PlannerFragment.kt           # Assignments & schedule segmented workspace
│   │   ├── PlannerAdapters.kt           # AssignmentAdapter & ScheduleAdapter
│   │   ├── TutorFragment.kt             # AI Mentor chat UI & quick prompts
│   │   ├── ChatAdapter.kt               # Chat bubble RecyclerView adapter
│   │   ├── ProfileFragment.kt           # Identity, rewards, LC/CC sync, badges, widget pinning
│   │   └── UiFormatters.kt              # Markdown-to-Spannable formatter & dialog builders
│   └── widget/
│       └── StreakWidgetProvider.kt      # Home-screen streak widget provider
└── res/
    ├── drawable/                        # Vector icons (ic_*), surfaces (bg_*), custom launcher icon
    ├── layout/                          # Activity, fragment, item, and widget layouts
    ├── mipmap-*/                        # Custom StudyFlow launcher icons (adaptive + PNGs)
    ├── values/ & values-night/          # Editorial color tokens, strings, Material3 light theme
    └── xml/                             # streak_widget_info.xml & backup rules
```

---

## Setup & Running Locally

### Prerequisites
- **Android Studio** (or Android SDK Platform 37 + JDK 25)
- **JDK 25** with `jlink` (e.g., Oracle JDK 25 or Android Studio's `jbr`)

### 1. Clone the Repository
```bash
git clone https://github.com/ChandanMeher4/student-activity-tracker.git
cd student-activity-tracker
```

### 2. Configure Gemini API Key (Optional)
The AI Mentor works out of the box using `SmartOfflineAdvisor`. To enable live **Gemini AI** (`gemini-3.5-flash-lite`) responses:
- **Option A (Build-time, gitignored):** Add your key to `local.properties` in the project root:
  ```properties
  GEMINI_API_KEY=your_api_key_here
  ```
- **Option B (Runtime):** Open the app → **Profile** → **Edit** and enter your API key in the profile dialog.

> **Security note:** `local.properties` is listed in `.gitignore` and is never committed to version control.

### 3. Build & Run
- **Android Studio:** Open the project folder, choose an emulator or physical device, and click **Run**.
- **Command Line (Windows PowerShell):**
  ```powershell
  $env:JAVA_HOME = "C:\Program Files\Java\jdk-25"
  .\gradlew.bat assembleDebug --console=plain
  ```
  > If building from an IDE extension whose embedded JRE lacks `jlink.exe`, add `org.gradle.java.home=C:/Program Files/Java/jdk-25` to your user-level `%USERPROFILE%\.gradle\gradle.properties` and run `.\gradlew.bat --stop`.

---

## Testing

Unit tests run on the local JVM with JUnit 4 (`app/src/test/java/com/example/project/`):

- `GamificationEngineTest` (7 tests) — Streak initialization, consecutive-day progression, daily XP bonus points, 1-day Streak Freeze recovery, multi-day reset, level scaling, freeze shop rules, and 7-day calendar slot statuses.
- `CompetitiveProfileAndTutorTest` (3 tests) — LeetCode GraphQL response parsing, CodeChef HTML parsing, and context-aware offline tutor & assignment plan generation.
- `ExampleUnitTest` (1 test) — Baseline sanity check.

Run all unit tests:
```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-25"
.\gradlew.bat testDebugUnitTest --console=plain
```

---

## Pinning the Home-Screen Widget
1. Launch **StudyFlow**, open the **Profile** tab, and tap **Pin Widget** (supported on Android 8.0+ launchers).
2. Alternatively, long-press empty space on your Android home screen → **Widgets** → **StudyFlow** and drag the widget onto your screen.
