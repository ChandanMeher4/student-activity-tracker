# StudyFlow — Student Activity, Coding & AI Mentor

**StudyFlow** is a native Android app built in Kotlin for tracking student daily study activities, assignments, class schedules, and competitive programming progress—paired with a context-aware AI Mentor, PDF assignment parsing, Duolingo-style gamification and notifications, and an interactive home-screen streak widget.

- **Download Page (GitHub Pages):** `https://chandanmeher4.github.io/student-activity-tracker/`
- **Direct Latest APK (GitHub Releases):** `https://github.com/ChandanMeher4/student-activity-tracker/releases/latest/download/StudyFlow.apk`

---

## Key Features

### 1. Activity, Task & Schedule Tracking (`Home` & `Planner`)
- **Daily Focus Dashboard:** Tracks today's completed tasks and daily XP goal progress in a unified dashboard with live streak and XP pills.
- **Session Logger:** Log focused study or development sessions (topic, domain, duration in minutes) to earn XP, consistency points, and advance your daily streak.
- **Assignment Tracker & College PDF Parser:** Import college assignment `.pdf` files via `PDFBox` to auto-extract course/subject, title, due date, and requirements (using Gemini when online or an offline heuristic parser), cycle statuses (`Pending` → `In Progress` → `Submitted`), and generate inline 4-step action plans.
- **Schedule Blocks:** Maintain daily classes and study blocks with check-off tracking directly from Home or Planner.

### 2. Context-Aware AI Mentor (`Mentor`)
- **Student-Context Injection:** Every prompt automatically includes the student's live profile: target career goal (e.g., *Full-Stack Developer*), LeetCode & CodeChef ratings and solved breakdowns, current streak, open tasks, and pending assignments.
- **Secure Cloudflare Worker Proxy + Offline Fallback:** Calls Google Gemini (`gemini-3.5-flash-lite`) via a free Cloudflare Worker proxy (`https://studyflow-ai.mchandan1204.workers.dev/`) so no API secret is embedded in the public APK, supports an optional personal key override in **Profile → Edit**, and falls back cleanly to `SmartOfflineAdvisor` when offline.
- **Clean Typography:** Lightweight markdown (`**bold**`, headings, bullets) is parsed into native Android `SpannableStringBuilder` spans via `UiFormatters`.

### 3. Competitive Programming Profile Sync (`Profile`)
- **LeetCode Sync:** Live GraphQL integration (`https://leetcode.com/graphql`) fetching contest rating, total solved, Easy/Medium/Hard distribution, and top solved problem tags.
- **CodeChef Sync:** Live public profile parser (`https://www.codechef.com/users/<handle>`) extracting current rating, star tier, peak rating, and problems solved.
- **Local Caching & Manual Fallback:** All fetched metrics persist locally, with **Edit manually** dialogs available anytime for offline demos or manual updates.

### 4. Duolingo-Style Gamification & Smart Notifications
- **Streaks & Streak Freezes:** Automatic consecutive-day streak tracking, 1-day missed-day protection when holding a Streak Freeze, and a free freeze awarded on every 7-day milestone (capped at 5).
- **Points & Freeze Shop:** Earn XP and points from tasks, study logs, schedule completions, and hitting daily XP targets (+10 bonus points); spend 50 points to equip a Streak Freeze.
- **Levels & Milestones:** Progressive XP level curve (`Apprentice` → `Explorer` → `Builder` → `Specialist` → `Architect` → `Grandmaster Learner`) and 8 unlockable milestone badges.
- **Smart Reminders (`WorkManager`):** Sends non-nagging evening streak protection alerts when your daily goal isn't met, deadline alerts for overdue/upcoming assignments, and badge milestone notifications—configurable in **Profile → Smart Reminders** with an instant **Test Alert** button.

### 5. Home-Screen Streak Widget
- **State-Aware Mood:** Switches automatically between a deep-slate nudge theme (*"Extend your streak today"*) and a warm celebration theme once you log activity for the day.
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
| **PDF & Background Work** | `pdfbox-android` (`2.0.27.0`), `work-runtime-ktx` (`2.10.0`), `BootReceiver` |
| **Networking & AI Proxy** | `HttpURLConnection` + `org.json` (LeetCode GraphQL, CodeChef HTML parser, Gemini REST via Cloudflare Worker proxy) |
| **App Widget** | `AppWidgetProvider` (`StreakWidgetProvider`) + `RemoteViews` |
| **CI/CD & Hosting** | GitHub Actions (`release-apk.yml`), GitHub Releases, GitHub Pages (`docs/index.html`) |

---

## Project Structure

```text
.github/workflows/release-apk.yml      # Automated test, APK build & GitHub Release workflow
docs/index.html                        # GitHub Pages public download landing page
app/src/main/
├── AndroidManifest.xml
├── java/com/example/project/
│   ├── MainActivity.kt                  # Single-activity shell, bottom nav, edge-to-edge insets, permission prompt
│   ├── StudyFlowApp.kt                  # Application singleton, notification channels, WorkManager scheduler
│   ├── data/
│   │   ├── PdfAssignmentParser.kt       # PDFBox text extraction + Gemini/heuristic metadata parser
│   │   ├── ProfileStore.kt              # SharedPreferences persistence for StudentProfile
│   │   ├── StudyFlowDbHelper.kt         # SQLite tables (tasks, assignments, schedule, logs, chat, badges)
│   │   └── StudyFlowRepository.kt       # Single source of truth, deadline checks, widget refresh broadcasts
│   ├── gamification/
│   │   └── GamificationEngine.kt        # Streak math, freeze recovery, levels, badges, 7-day week slots
│   ├── model/
│   │   └── Models.kt                    # Immutable domain models & DashboardSnapshot
│   ├── network/
│   │   ├── AiTutorService.kt            # Cloudflare Worker / Gemini API client + SmartOfflineAdvisor fallback
│   │   └── CompetitiveProfileService.kt # LeetCode GraphQL & CodeChef HTML parsers
│   ├── notifications/
│   │   ├── BootReceiver.kt              # Reschedules reminders after device reboot
│   │   ├── NotificationHelper.kt        # Notification channels & deep-linked notifications
│   │   ├── ReminderEvaluator.kt         # Pure Kotlin deadline & streak alert evaluation
│   │   └── StudyReminderWorker.kt       # Periodic & targeted WorkManager background reminders
│   ├── ui/
│   │   ├── HomeFragment.kt              # Dashboard, daily progress, tasks, session logger, timeline
│   │   ├── PlannerFragment.kt           # Assignments, PDF picker & schedule workspace
│   │   ├── PlannerAdapters.kt           # AssignmentAdapter & ScheduleAdapter
│   │   ├── TutorFragment.kt             # AI Mentor chat UI & quick prompts
│   │   ├── ChatAdapter.kt               # Chat bubble RecyclerView adapter
│   │   ├── ProfileFragment.kt           # Identity, rewards, reminders, LC/CC sync, badges, widget pin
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

### 1. Clone & Build
```bash
git clone https://github.com/ChandanMeher4/student-activity-tracker.git
cd student-activity-tracker
```

- **Android Studio:** Open the project folder, choose an emulator or physical device, and click **Run**.
- **Command Line (Windows PowerShell):**
  ```powershell
  $env:JAVA_HOME = "C:\Program Files\Java\jdk-25"
  .\gradlew.bat testDebugUnitTest assembleDebug assembleRelease --console=plain
  ```
  > If building from an IDE extension whose embedded JRE lacks `jlink.exe`, add `org.gradle.java.home=C:/Program Files/Java/jdk-25` to your user-level `%USERPROFILE%\.gradle\gradle.properties` and run `.\gradlew.bat --stop`.

### 2. Optional Release Signing on GitHub Actions
To sign CI releases with your own keystore (instead of the automatic debug keystore fallback), add these repository secrets under **Settings → Secrets and variables → Actions**:
- `SIGNING_KEY` (base64-encoded `.jks` keystore)
- `KEY_ALIAS`
- `KEY_STORE_PASSWORD`
- `KEY_PASSWORD`

---

## Testing

Unit tests run on the local JVM with JUnit 4 (`app/src/test/java/com/example/project/`):

- `GamificationEngineTest` (7 tests) — Streak initialization, consecutive-day progression, daily XP bonus points, 1-day Streak Freeze recovery, multi-day reset, level scaling, freeze shop rules, and 7-day calendar slot statuses.
- `CompetitiveProfileAndTutorTest` (4 tests) — LeetCode GraphQL parsing, CodeChef HTML parsing, context-aware offline tutor & assignment plans, and Cloudflare Worker/custom key endpoint routing.
- `PdfAndReminderTest` (5 tests) — College assignment PDF heuristic extraction, flexible due-date parsing, deadline alerts, and Duolingo-style streak reminder gating.
- `ExampleUnitTest` (1 test) — Baseline sanity check.

Run all unit tests (`17 / 17` passing):
```powershell
.\gradlew.bat "-Dorg.gradle.java.home=C:/Program Files/Java/jdk-25" testDebugUnitTest --console=plain
```
