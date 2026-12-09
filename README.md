# Campus Errand Hub

**Team Strawberry Espresso** · Track 5: Business & Productivity
WIX1002 Fundamentals of Programming Hackathon — Universiti Malaya, Semester 1 2026/2027

An AI-powered peer-to-peer platform where students post errands (parcel pickup, food pickup, groceries, item delivery, queuing) and other students complete them for flexible income.

## Requirements

Before running the app, make sure you have:

1. **Java 25** (or later) — check with `java -version` in a terminal.
   - If not installed, get the Temurin build from https://adoptium.net
2. **Maven 3.9+** — check with `mvn -version`.
   - Windows/macOS/Linux installer: https://maven.apache.org/download.cgi
   - If you use NetBeans (see below) you do **not** need to install Maven separately.
3. **An API key** — see the "Enabling AI features" section below. The app runs fine without it; AI features will simply show a fallback message. If you are UM students, you can create an API key in ILMU Console to use ILMU AI with sponsored credit.

## How to run

The app opens in the **graphical interface (JavaFX)** by default. A text console menu is also available — it covers the same features and is the version to use for quick keyboard testing.

### Option A — Command line

1. Open a terminal (Command Prompt / PowerShell / Git Bash) in this project folder.
2. Compile and run the GUI:
   ```
   mvn compile exec:java
   ```
   Or run the console menu instead:
   ```
   mvn exec:java -Dexec.args=console
   ```
3. You should see the welcome banner:
   ```
   =========================================
     Campus Errand Hub - Team Strawberry Espresso
     Track 5: Business & Productivity
   =========================================
   ```
   followed by an AI status line, then the GUI window (or the console menu).

### Option B — NetBeans (recommended, no Maven install needed)

1. Open NetBeans.
2. **File → Open Project…** and select this folder (`hackathon`). NetBeans recognises it as a Maven project automatically.
3. Right-click the project → **Run**.

**for other IDE, it follows a similar process as NetBeans, but you should have Maven installed beforehand**

## Enabling AI features and cloud features (Recommended)

The app uses a large language model for two features: the Intelligent Errand Planner and the Smart Runner Matching explanations. Without a key, both fall back to built-in local logic and the app still fully works.

1. Open **`config.txt`** in the project folder (it is created from `config.example.txt` if missing).
2. Replace the values with your own (use https://api.ilmu.ai/v1/chat/completions for API_ENDPOINT if you use ILMU API):
   ```
   API_KEY=your_real_api_key_here
   API_ENDPOINT=https://your-api-endpoint/v1/chat
   ```

3. Do not edit FIREBASE_DB_URL, keep it as it is.

4. Save the file and run the app. That's it — all AI requests go through the single `AIHelper` class, which reads this file at startup.
5. Every AI reply is logged to `ai_log.txt` in the project folder.

**Important:** never commit your real API key. `config.txt` is already in `.gitignore`, and evaluators should copy `config.example.txt` → `config.txt` and paste their own key.

## Weekly performance reports (AI)

Runners can generate a weekly performance report from the **Generate report** button at the top right of **My jobs** (GUI) or menu item 9 in the console. The report covers the current calendar week (Sunday–Saturday). Each report combines deterministic backend stats (earnings, completed errands, average rating, earnings by category, week-over-week deltas) with an AI-written narrative and coaching tips — the AI interprets the numbers, it never computes them.

Each runner keeps ONE report — the latest one. Generating again overwrites the previous report (files and cloud record). If nothing new was completed, paid or rated since the stored report, generation short-circuits: the stored report is shown as-is and the AI is not called again. **View latest report** (menu item 10 in the console) re-opens the stored report without generating. Reports are saved as `reports/report_<runnerId>_<weekStart>.txt` plus a styled `.html` twin that opens in any browser (charts and avatar are embedded, works offline); the generated report popup can open it directly. When cloud sync is enabled, the latest report syncs across machines like the rest of the data. Without an AI key the report still generates with built-in text marked `[offline mode]`.

## Project structure

```
src/main/java/com/strawberryespresso/
├── Main.java                  # entry point: GUI by default, "console" arg for the text menu
├── model/                      # User, Requester, Runner, Errand, Rating, Payment, ...
├── controller/                 # business logic: ErrandHubService facade + controllers
├── cloud/                      # CloudSync: Firebase Realtime DB REST push/pull
├── ai/                         # AIHelper, JsonUtil + AIServiceException
├── exception/                  # InvalidInputException, ErrandNotFoundException, BusinessRuleException
├── ui/                         # Scanner console menu
└── gui/                        # JavaFX GUI (LoginView, RequesterDashboard, RunnerDashboard)
```

Both frontends (console menu and JavaFX GUI) call **only** `ErrandHubService` — every business rule, validation, AI call and file save happens in the Java backend.
