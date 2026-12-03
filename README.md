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
3. **An API key** — see the "Enabling AI features" section below. The app runs fine without it; AI features will simply show a fallback message. If you are UM students, you can create API keys in ILMU Console to use ILMU AI with sponsored credit.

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

### Option C — Compile manually with javac (no Maven at all)

1. From the project folder (requires the JavaFX SDK download from https://openjfx.io — the Maven route above handles this automatically):
   ```
   mkdir -p out
   javac -d out --module-path <path-to-javafx-sdk>/lib --add-modules javafx.controls,javafx.graphics \
     -cp "<path-to-javafx-sdk>/lib/*" src/main/java/com/strawberryespresso/*.java src/main/java/com/strawberryespresso/*/*.java
   java -cp "out;<path-to-javafx-sdk>/lib/*" com.strawberryespresso.Main
   ```
   (use `:` instead of `;` in the classpath on macOS/Linux)

## Enabling AI features 

The app uses a large language model for two features: the Intelligent Errand Planner and the Smart Runner Matching explanations. Without a key, both fall back to built-in local logic and the app still fully works.

1. Open **`config.txt`** in the project folder (it is created from `config.example.txt` if missing).
2. Replace the values with your own (use https://api.ilmu.ai/v1/chat/completions for API_ENDPOINT if you use ILMU API):
   ```
   API_KEY=your_real_api_key_here
   API_ENDPOINT=https://your-api-endpoint/v1/chat
   ```
3. Save the file and run the app. That's it — all AI requests go through the single `AIHelper` class, which reads this file at startup.
4. Every AI reply is logged to `ai_log.txt` in the project folder.

**Important:** never commit your real API key. `config.txt` is already in `.gitignore`, and evaluators should copy `config.example.txt` → `config.txt` and paste their own key.

## Project structure

```
src/main/java/com/strawberryespresso/
├── Main.java                  # entry point: GUI by default, "console" arg for the text menu
├── model/                      # User, Requester, Runner, Errand, Rating, Payment, ...
├── controller/                 # business logic: ErrandHubService facade + controllers
├── ai/                         # AIHelper, JsonUtil + AIServiceException
├── exception/                  # InvalidInputException, ErrandNotFoundException, BusinessRuleException
├── ui/                         # Scanner console menu
└── gui/                        # JavaFX GUI (LoginView, RequesterDashboard, RunnerDashboard)
```

Both frontends (console menu and JavaFX GUI) call **only** `ErrandHubService` — every business rule, validation, AI call and file save happens in the Java backend.
