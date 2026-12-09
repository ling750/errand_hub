# -*- coding: utf-8 -*-
"""Builds the FOP project report DOCX following FOP_Project_Report_Template.pdf structure."""
from docx import Document
from docx.shared import Pt, Inches, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.enum.table import WD_TABLE_ALIGNMENT
import os

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "CampusErrandHub_Report.docx")
doc = Document()

# base styles
st = doc.styles["Normal"]
st.font.name = "Calibri"
st.font.size = Pt(11)
for hname, size in [("Heading 1", 16), ("Heading 2", 13)]:
    h = doc.styles[hname]
    h.font.name = "Calibri"
    h.font.size = Pt(size)
    h.font.color.rgb = RGBColor(0x13, 0x4e, 0x4a)

def p(text, bold=False, italic=False, style=None, align=None):
    par = doc.add_paragraph(style=style)
    run = par.add_run(text)
    run.bold = bold
    run.italic = italic
    if align:
        par.alignment = align
    return par

def bullet(text):
    return p(text, style="List Bullet")

def table(headers, rows, widths=None):
    t = doc.add_table(rows=1 + len(rows), cols=len(headers))
    t.style = "Table Grid"
    t.alignment = WD_TABLE_ALIGNMENT.CENTER
    for j, h in enumerate(headers):
        cell = t.rows[0].cells[j]
        cell.text = h
        cell.paragraphs[0].runs[0].bold = True
    for i, row in enumerate(rows):
        for j, val in enumerate(row):
            t.rows[i + 1].cells[j].text = str(val)
    if widths:
        for j, w in enumerate(widths):
            for r in t.rows:
                r.cells[j].width = Inches(w)
    return t

# ============ COVER PAGE (template page 4) ============
p("UNIVERSITI MALAYA", bold=True, align=WD_ALIGN_PARAGRAPH.CENTER)
p("Faculty of Computer Science and Information Technology", align=WD_ALIGN_PARAGRAPH.CENTER)
p("Fundamentals of Programming (FOP)", align=WD_ALIGN_PARAGRAPH.CENTER)
p("PROJECT REPORT", bold=True, align=WD_ALIGN_PARAGRAPH.CENTER)
doc.add_paragraph()
p("Campus Errand Hub", bold=True, align=WD_ALIGN_PARAGRAPH.CENTER)
doc.add_paragraph()
p("Track:  5 — Business & Productivity", align=WD_ALIGN_PARAGRAPH.CENTER)
p("Group name / number:  Strawberry Espresso (Gxx — fill in)", align=WD_ALIGN_PARAGRAPH.CENTER)
p("Lecturer:  [Lecturer name]", align=WD_ALIGN_PARAGRAPH.CENTER)
p("Backend:  Java", align=WD_ALIGN_PARAGRAPH.CENTER)
p("Frontend tool:  JavaFX", align=WD_ALIGN_PARAGRAPH.CENTER)
p("Submission date:  [DD/MM/YYYY]", align=WD_ALIGN_PARAGRAPH.CENTER)
p("Video link:  [Paste link here]", align=WD_ALIGN_PARAGRAPH.CENTER)
doc.add_paragraph()
p("Group Members", bold=True)
table(
    ["No.", "Full Name", "Matric No.", "Role"],
    [
        ["1", "Leow Yi Han", "[Matric No.]", "Leader"],
        ["2", "Yeoh Hui Ling", "[Matric No.]", "Member"],
        ["3", "Elin Lim Yok Ling", "[Matric No.]", "Member"],
        ["4", "Cheng Xin Jun", "[Matric No.]", "Member"],
    ],
    widths=[0.6, 2.6, 1.8, 1.4],
)
doc.add_page_break()

# ============ TOC placeholder ============
p("Table of Contents", bold=True)
p("Right-click this table of contents and choose Update Field after you finish writing.", italic=True)
doc.add_paragraph()
# real TOC field
from docx.oxml.ns import qn
from docx.oxml import OxmlElement
par = doc.add_paragraph()
run = par.add_run()
fld = OxmlElement("w:fldSimple")
fld.set(qn("w:instr"), r'TOC \o "1-2" \h \z \u')
run._r.addnext(fld)
doc.add_page_break()

# ============ 1. Introduction ============
doc.add_heading("1. Introduction", level=1)
doc.add_heading("1.1 Project Overview", level=2)
p("Campus Errand Hub is a peer-to-peer errand platform for Universiti Malaya students, built for Track 5 "
  "(Business & Productivity). A student who needs something done on campus — a parcel collected from the "
  "post office, food picked up from a cafeteria, groceries bought, a document printed, or a queue waited in — "
  "posts the errand with a description, route, deadline and the amount (in RM) they are willing to pay. "
  "Another student, working as a runner, browses or searches open errands, accepts the ones that suit them, "
  "completes them around their timetable, and earns flexible income. The system manages the full lifecycle of "
  "every errand (posting, acceptance, completion, simulated payment and rating), helps runners find the best "
  "errands to take with an AI-powered route planner and a smart recommendation engine, and keeps an in-app "
  "chat between the requester and the assigned runner. All logic runs in a Java backend, presented through a "
  "JavaFX graphical user interface (with an equivalent Scanner console menu for compliance testing).")
doc.add_heading("1.2 Objectives", level=2)
bullet("Provide a simple, safe marketplace where UM students can outsource small campus errands to other students for a fair, directly negotiated payment.")
bullet("Give student runners flexible earning opportunities with intelligent decision support: an AI route planner that orders their accepted jobs, and smart recommendations that rank open errands for their current location and travel mode.")
bullet("Manage the complete errand lifecycle — posting, acceptance, completion, simulated payment, rating and cancellation — with enforced business rules and clear feedback on invalid actions.")
bullet("Demonstrate solid Java programming practice: plain arrays with counters (no Java Collections), an inheritance hierarchy with polymorphism, custom exceptions, and text-file persistence that survives restarts.")
bullet("Explore responsible AI integration: the AI never decides scores, orders or prices — Java computes all facts, and the AI only words explanations, verdicts and reports.")
doc.add_heading("1.3 Scope and User Roles", level=2)
p("There are two user roles, and one account can switch between them at any time:")
bullet("Requester — posts errands (with optional \u201cUrgent\u201d flag and on-site \u201cSame as pickup\u201d drop-off), tracks them through status tabs, records and confirms payment when a job is completed, rates the runner, and cancels errands that are still Pending or Accepted.")
bullet("Runner — sets availability, browses and smart-searches open errands (keyword, price range, pickup location, urgent-only), saves errands for later, accepts jobs, plans their day with the AI route planner, sees AI-ranked \u201crecommended errands\u201d for their detected location and travel mode, chats with requesters, marks jobs completed, and generates a weekly AI performance report.")
p("Main business rules:")
bullet("A user cannot accept (or recommend) their own errand; only the assigned runner and the requester can chat, and only while the errand is Accepted.")
bullet("An errand moves Pending → Accepted → Completed; the requester then records payment, marks it paid, and rates the runner 1–5 stars (one payment and one rating per errand).")
bullet("Only the requester can cancel, and only while Pending or Accepted (before payment); cancelled errands release the runner and clear the chat thread.")
bullet("Payments are simulated (amount + status only) — no real money, no platform fees or commission.")
bullet("Completing or cancelling an errand wipes its chat thread locally and in the cloud.")

# ============ 2. System Design ============
doc.add_heading("2. System Design", level=1)
doc.add_heading("2.1 Class Diagram", level=2)
p("[Insert UML class diagram image here — classes, fields, methods and inheritance arrows. "
  "Suggested tool: draw.io / PlantUML covering the packages model, controller, ai, cloud, exception, fileio, gui, ui.]")
doc.add_heading("2.2 Class Descriptions", level=2)
table(
    ["Class Name", "Type", "Purpose / Responsibility"],
    [
        ["User", "Abstract", "Base class for all accounts; holds userId, name, password, type and active role; declares abstract getDashboardSummary() and createSwappedRole()."],
        ["Requester", "Subclass of User", "Requester role; overrides getDashboardSummary() and createSwappedRole() (switching to Runner returns a Runner object)."],
        ["Runner", "Subclass of User", "Runner role; overrides the same methods polymorphically, including availability handling."],
        ["Errand", "Model", "One errand: id, requester, runner, category, description, pickup, drop-off (supports on-site \u201cSame as pickup\u201d), deadline, payment, status, urgent flag, completedAt stamp."],
        ["Rating", "Model", "A 1–5 star rating with comment for a completed errand."],
        ["Payment", "Model", "Simulated payment record (Unpaid/Paid) between requester and runner."],
        ["Message", "Model", "One chat message in an errand's thread (sender, text, timestamp)."],
        ["MatchResult", "Model", "One ranked recommendation: either a runner (legacy) or an errand, with score and explanation."],
        ["PlannerSchedule", "Model", "AI route-plan output: ordered errands, per-leg travel and finish minutes, action grouping, conflict flags, instruction list, AI summary."],
        ["WeeklyReport", "Model", "Weekly runner performance report data holder (earnings, completed count, rating, narrative, tips)."],
        ["UserController", "Controller", "Registration, login, role switching (via polymorphic createSwappedRole()), persistence of users.txt."],
        ["ErrandController", "Controller", "CRUD and lifecycle for errands; loads/saves errands.txt; cancelErrand clears the runner."],
        ["RatingController / PaymentController", "Controller", "Store ratings and payments; enforce one-per-errand lookups for the facade."],
        ["MessageController", "Controller", "Chat threads per errand; add/delete messages (deleteByErrand on completion or cancellation); messages.txt."],
        ["SavedController", "Controller", "Runner's saved-errand bookmarks (runnerId|errandId pairs); saved.txt."],
        ["CampusMap", "Controller", "47 UM landmarks with real GPS coordinates (OpenStreetMap), calibrated grid, straight-line metres and offline walking-time model."],
        ["LocationService", "Controller", "Detects the runner's current location via IP geolocation (ip-api), snaps to the nearest campus landmark; every failure degrades safely to UM Central."],
        ["RouteService", "Controller", "Measured route distances from the OSRM routing server, cached in walk_times.txt; converts metres to minutes per travel mode (walking/cycling/driving)."],
        ["MatchingService", "Controller", "Deterministic weighted scoring (0–100) that ranks open errands for a runner: proximity, workload, payment, urgency, deadline feasibility, requester rating."],
        ["PlannerService", "Controller", "Builds a fact sheet for the AI planner, parses its JSON plan, cross-checks the ordering in Java and groups same-pickup stops into actions."],
        ["ReportService / ReportStoreController", "Controller", "Weekly performance report generation (AI narrative over Java-computed stats) and storage of the latest report per runner."],
        ["ErrandHubService", "Facade", "Single gateway for all UI calls (GUI and console call only this class); enforces every business rule."],
        ["Validator", "Controller", "Input validation (payment RM 1–500, future deadlines, user-id rules) — throws InvalidInputException."],
        ["AIHelper", "AI", "Calls the LLM chat-completions API over HttpURLConnection; JSON parsed with String methods only; logs every reply to ai_log.txt."],
        ["JsonUtil", "AI", "String-methods-only JSON building/parsing helpers shared by all network services."],
        ["CloudSync", "Cloud", "Optional Firebase Realtime Database mirror of the txt stores (last-write-wins merge); silently offline when unconfigured."],
        ["TextFileUtil", "File I/O", "Shared read/write/field-split helpers ('|' separator) for all txt persistence."],
        ["InvalidInputException / ErrandNotFoundException / BusinessRuleException / AIServiceException", "Custom exceptions", "Thrown on bad input, unknown ids, rule violations, and AI-service failure (with graceful fallback)."],
        ["ErrandHubApp, LoginView, RequesterDashboard, RunnerDashboard, ChatDialog, RunnerProfileView, Picker, TimePicker, StarRating, AvatarCropperDialog, DialogUtil, HubIcons", "GUI (JavaFX)", "All screens: login/register, requester and runner dashboards, chat, profile, styled dialogs and custom controls."],
        ["ConsoleMenu", "UI (Scanner)", "Complete text menu covering every feature for compliance testing and keyboard testing."],
    ],
    widths=[1.9, 1.2, 4.3],
)
doc.add_heading("2.3 Inheritance and Polymorphism", level=2)
p("The project's inheritance hierarchy is User (abstract) → Requester and Runner. User declares two abstract "
  "methods that both subclasses override:")
p("•  getDashboardSummary() — returns the greeting line shown after login. A Requester returns e.g. "
  "\u201cRequester Yeoh Hui Ling — 3 posted errands\u201d, while a Runner returns availability-aware wording such as "
  "\u201cRunner Elin Lim — available, 2 active jobs\u201d. The GUI calls the same method on either object and gets "
  "role-correct text without any instanceof checks.")
p("•  createSwappedRole() — implements role switching. Each subclass builds and returns a new object of the "
  "other type with the same identity (Requester.createSwappedRole() returns a Runner, and vice versa). "
  "Calling the method through a User reference produces the correctly-typed swapped object purely by "
  "polymorphic dispatch — this is how one account switches between the two dashboards.")
p("Polymorphism is also used at the facade boundary: ErrandHubService methods accept User references and "
  "behave according to the concrete subclass, and every UI path (JavaFX and console) is routed through the "
  "same facade so both frontends share one rule-enforcing backend.")
doc.add_heading("2.4 Data Files", level=2)
p("All data is persisted as plain text files in the data/ folder, '|' as field separator, loaded at startup "
  "and rewritten after every change. One example line each:")
table(
    ["File Name", "Format", "Example Line"],
    [
        ["users.txt", "userId|name|password|userType(RQ/RN)|activeRole|available", "elin|Elin Lim|pass123|RN|RUNNER|1"],
        ["errands.txt", "errandId|requesterId|runnerId|category|description|pickup|dropoff|deadline|payment|status|urgent|completedAt", "E001|huiling||Parcel pickup|Collect parcel|UM Post Office|KTDI|2026-12-15 18:00|5.00|Pending|1|"],
        ["ratings.txt", "errandId|runnerId|stars|comment", "E001|elin|5|On time, great communication"],
        ["payments.txt", "errandId|requesterId|runnerId|amount|status(Unpaid/Paid)", "E001|huiling|elin|5.00|Paid"],
        ["messages.txt", "messageId|errandId|senderId|text|timestamp", "M001|E009|huiling|I'm at the lobby|2026-12-09 14:05"],
        ["saved.txt", "runnerId|errandId", "elin|E003"],
        ["walk_times.txt", "from|to|metres (OSRM-measured route cache)", "UM Central|FSKTM|1023.7"],
        ["reports.txt", "runnerId|weekStart|generatedAt|signature|body(~-escaped)", "elin|2026-12-07|1797123456789|w=...;e=...|SCORECARD~..."],
        ["ai_log.txt", "timestamp + every AI prompt and reply (appended)", "[2026-12-09 14:00] PROMPT: ... REPLY: ..."],
        ["config.txt", "API_KEY / API_ENDPOINT / MODEL / endpoints / Firebase URL (gitignored)", "API_KEY=xxxx"],
    ],
    widths=[1.4, 3.4, 2.6],
)
p("Generated reports are additionally written to reports/report_<runnerId>_<weekStart>.txt (and an HTML twin). "
  "When FIREBASE_DB_URL is configured, users/errands/ratings/payments/messages/reports are mirrored to a "
  "Firebase Realtime Database with last-write-wins merging, so the same account works across machines.",)

# ============ 3. Implementation Details ============
doc.add_heading("3. Implementation Details", level=1)
doc.add_heading("3.1 Use of Arrays (No Collections)", level=2)
p("Every store of objects is a plain array plus an integer counter — no ArrayList, HashMap or any other "
  "java.util collection is used for object storage anywhere in the backend. For example, ErrandController:")
p("private Errand[] errands = new Errand[500];\nprivate int count = 0;\n\npublic void add(Errand e) {\n    errands[count] = e;\n    count++;\n    save();\n}\n\npublic Errand[] findOpen() {\n    int n = 0;\n    for (int i = 0; i < count; i++)\n        if (errands[i].getStatus().equals(\"Pending\")) n++;\n    Errand[] out = new Errand[n];   // count-then-copy\n    int j = 0;\n    for (int i = 0; i < count; i++)\n        if (errands[i].getStatus().equals(\"Pending\")) out[j++] = errands[i];\n    return out;\n}", style="No Spacing")
p("Deletion (e.g. removing a saved errand, compacting deleted chat messages) is done by shifting elements "
  "left in the array and decrementing the counter; searching is always a plain loop. Even the GUI's batch "
  "post-errand form stores its entry rows in a plain ErrandEntryRow[10] with its own counter.")

doc.add_heading("3.2 Key Methods and Business Rules", level=2)
table(
    ["Method", "Explanation"],
    [
        ["ErrandHubService.acceptErrand(runnerId, errandId)", "Rejects own-errand acceptance, requester-mode accounts, missing errands and non-Pending status; assigns the runner and moves Pending → Accepted."],
        ["ErrandHubService.completeErrand(runnerId, errandId)", "Only the assigned runner, only while Accepted; moves to Completed, stamps completedAt (used by the weekly report) and deletes the chat thread locally and in the cloud."],
        ["ErrandHubService.recordPayment / markPaid / rateRunner", "Payment exists only after completion; one payment and one rating per errand (re-attempts throw BusinessRuleException); stars validated 1–5."],
        ["ErrandHubService.cancelErrand(runnerId, errandId)", "Requester-only; allowed while Pending/Accepted and only if no payment exists; sets Cancelled, clears the runner and wipes the chat thread."],
        ["ErrandHubService.searchErrands(...)", "Plain-loop filter over open errands: keyword (case-insensitive), min/max payment, pickup location, urgent-only — excluding the caller's own errands; sorted by payment descending with selection sort."],
        ["MatchingService.rankErrands(runner, errands, origin, mode)", "Deterministic 100-point score: proximity 25 (travel minutes from the runner's detected location to pickup), workload 20, payment 25 (payment outweighs urgency by design), urgency 10, deadline feasibility 10, requester rating 10; selection-sorted descending."],
        ["PlannerService.planRunJobs(...)", "Sends the AI a deterministic fact sheet (times, routes, deadlines, same-pickup/same-dropoff/nearby relationships); sanitises the returned order (drops hallucinated ids), simulates the route in Java, flags deadline conflicts and groups errands sharing one pickup into a single action."],
        ["ReportService.generateWeeklyReport(...)", "Computes all statistics in Java (earnings, counts, average rating, week-over-week deltas); the AI only writes the narrative and coaching tips over that fact sheet; a data signature short-circuits regeneration with zero AI calls when nothing changed."],
        ["CloudSync.push / pull / merge", "Mirrors each txt record to Firebase (PUT /<store>/<id>.json), merges newer cloud records on startup with last-write-wins stamps, deletes remotely with tombstones; every failure degrades silently to local-only operation."],
    ],
    widths=[2.4, 5.0],
)
doc.add_heading("3.3 Custom Exception Handling", level=2)
table(
    ["Exception", "When It Is Thrown", "Where It Is Caught / Handled"],
    [
        ["InvalidInputException", "Bad input: payment below RM 1 or above RM 500, past/invalid deadline, unknown travel mode, empty text, malformed fields.", "Validator → thrown; caught in ErrandHubService and in every GUI dialog / console menu option, which shows a friendly inline error instead of crashing."],
        ["ErrandNotFoundException", "Any operation referencing an errand id that does not exist.", "Thrown by ErrandController/facade lookups; caught in the facade and both frontends with a \u201cno such errand\u201d message."],
        ["BusinessRuleException", "Rule violations: accepting your own errand, chatting before acceptance or as an outsider, paying/rating twice, cancelling after payment, runner availability/max workload, role-mode mismatch.", "Thrown by ErrandHubService; caught in the GUI (styled error alert per exception type) and console menu, which print the exact rule that was broken."],
        ["AIServiceException", "The AI HTTP call fails (no key, network down, bad reply).", "Thrown by AIHelper; caught wherever AI is used — planner falls back to deadline-first ordering, matching keeps deterministic explanations, reports use offline text, and the app keeps working with a clear status message."],
    ],
    widths=[1.6, 2.8, 3.0],
)
doc.add_heading("3.4 File Input and Output", level=2)
p("fileio.TextFileUtil reads and writes all data/*.txt files using '|' as the field separator (any '|' typed "
  "by a user inside a field is stored as '/'; multi-line descriptions are collapsed to one line) so the "
  "format stays parseable. Each controller loads its file in its constructor — a missing or empty file "
  "simply means no records — and fully rewrites the file after every mutation (save-on-change). On startup "
  "the facade reconstructs the whole system state from the txt files, so closing and reopening the program "
  "restores every user, errand, payment, rating, chat message and saved bookmark exactly. The optional cloud "
  "layer adds Firebase Realtime Database mirroring on top of the same files, with per-record timestamps and "
  "last-write-wins merging on startup; without configuration the app is purely local with identical behaviour.")
doc.add_heading("3.5 Frontend and Connection to the Backend", level=2)
p("The frontend is JavaFX (OpenJFX 21), launched by default via `mvn compile exec:java`; a Scanner-based "
  "console menu (`mvn exec:java -Dexec.args=console`) covers the same features for keyboard testing. The GUI "
  "consists of: a login/register screen with inline error messages; the Requester dashboard (My Errands with "
  "one status tab page per lifecycle stage — Pending / Accepted / Completed / Paid / Rated / Cancelled — a "
  "multi-row \u201cPost errands\u201d batch form with live character counters, payment and rating actions, and a "
  "runner profile row with avatar and stars on accepted cards); and the Runner dashboard (My Jobs, Plan My "
  "Day, Recommended Errands with location and travel-mode pickers, Browse with the smart-search filter bar, "
  "Saved Errands, Availability, Earnings and a profile page). A shared ChatDialog opens from both "
  "dashboards.")
p("Connection to the backend: every GUI event handler calls a method on the single shared ErrandHubService "
  "facade object — the GUI contains no business logic of its own. The facade performs validation, throws the "
  "custom exceptions, and the GUI catches them and renders styled alerts or inline red labels. Long-running "
  "AI operations (planner, recommendations, weekly report) run inside javafx.concurrent.Task background "
  "threads with status lines, and their results are rendered back on the JavaFX Application Thread via "
  "Platform.runLater. The console menu calls exactly the same facade methods, which guarantees the two "
  "frontends cannot diverge in behaviour.")
doc.add_heading("3.6 AI Feature", level=2)
p("The project integrates AI responsibly through an AIHelper class (HttpURLConnection call to the ILMU AI "
  "chat-completions endpoint; request and reply JSON built/parsed with String methods only; API key read "
  "from config.txt, never committed; every prompt and reply logged to ai_log.txt). There are three AI "
  "touchpoints, and in all of them Java computes every number — the LLM only produces wording:")
bullet("Intelligent Errand Planner (Plan My Day): the runner's accepted jobs plus a deterministic fact sheet (travel minutes from the runner's detected location, distances, deadlines, errands sharing a pickup, drop-off chains) are sent to the LLM, which returns an ordered plan and a plain-language instruction list (\u201cGo to Main Library (11 min); do E009 and E012 there...\u201d). The backend sanitises the order, re-checks every deadline and travel leg in Java, groups stops, and flags conflicts; if the AI is offline it falls back to a deadline-first plan.")
bullet("Smart Runner Matching / Recommended Errands: Java ranks open errands for the runner with a weighted 100-point score (location proximity, workload, payment, urgency, deadline feasibility, requester rating). The AI writes only a short verdict (\u201cnear pickup\u201d, \u201cgreat pick\u201d) that is prepended to the deterministic facts line — the score, times and price can never be lost or altered by the AI.")
bullet("Weekly AI Runner Report: Java computes the scorecard (earnings, completed errands, average rating, week-over-week deltas); the AI writes a narrative and three coaching tips interpreting those facts, marked [AI-generated] (or deterministic text marked [offline mode] when the service is down).")
p("Example — Plan My Day input: two accepted errands at the same pickup point with deadlines at 17:00 and "
  "19:00. Output: the planner returns one action covering both errands (\u201cone stop covers both\u201d), a numbered "
  "instruction list, per-stop finish times (~15:10) and, in Java, a red conflict flag on any errand whose "
  "deadline the modelled route cannot meet. If the API key is removed, the same screen shows a fallback "
  "message and the deadline-first order — the app never crashes on AI failure.")

# ============ 4. Screenshots ============
doc.add_heading("4. Screenshots of Output", level=1)
p("Insert one screenshot per feature, each with a short caption. Recommended shot list (retake with current "
  "data before submission — the lifecycle was simplified to Pending → Accepted → Completed, so older "
  "screenshots must be replaced):")
table(
    ["Figure", "Caption / What to capture"],
    [
        ["Figure 1", "Login screen (and register screen)"],
        ["Figure 2", "Requester dashboard — My Errands status tabs with cards"],
        ["Figure 3", "Post errands batch form (urgent checkbox, on-site drop-off, counters)"],
        ["Figure 4", "Runner dashboard — Browse + smart-search filter bar"],
        ["Figure 5", "Recommended Errands with detected location, travel mode and AI verdicts"],
        ["Figure 6", "Plan My Day — numbered instruction list, action sections, conflict flag"],
        ["Figure 7", "Chat dialog between requester and assigned runner"],
        ["Figure 8", "Saved Errands screen"],
        ["Figure 9", "Runner profile with avatar and star rating"],
        ["Figure 10", "Invalid input error (InvalidInputException — e.g. RM 0.50 payment)"],
        ["Figure 11", "Business rule error (BusinessRuleException — e.g. rating twice)"],
        ["Figure 12", "AI offline fallback message (API key removed)"],
        ["Figure 13", "Generated weekly report file opened (reports/report_...txt / .html)"],
        ["Figure 14", "Restart reload — errands/payments/ratings restored after relaunch"],
        ["Figure 15", "Console menu version (compliance)"],
        ["Figure 16", "Cloud sync status + data present on a second machine"],
    ],
    widths=[1.1, 6.3],
)

# ============ 5. Requirements Checklist ============
doc.add_heading("5. Requirements Checklist", level=1)
table(
    ["#", "Requirement", "Done?", "Evidence (Figure / section)"],
    [
        ["1", "Backend written in Java", "Yes", "All logic in com.strawberryespresso (model/controller/ai/cloud/exception/fileio) — §2.2"],
        ["2", "GUI frontend connected to the backend", "Yes", "JavaFX GUI calls only ErrandHubService — §3.5, Figs 1–9"],
        ["3", "Plain arrays with counters (no Collections)", "Yes", "All controllers use arrays + int counters — §3.1"],
        ["4", "Inheritance and polymorphism", "Yes", "abstract User → Requester/Runner with overridden methods — §2.3"],
        ["5", "Custom exceptions thrown and caught", "Yes", "4 custom exceptions — §3.3, Figs 10–11"],
        ["6", "Data saved to and reloaded from files", "Yes", "data/*.txt load-on-start/save-on-change — §3.4, Fig 14"],
        ["7", "AI feature", "Yes", "Planner + Smart Matching + weekly report AI narrative — §3.6, Figs 5–6, 12–13"],
        ["8", "All planned features working", "Yes", "Full lifecycle tested end-to-end (post → accept → complete → pay → rate; cancel; chat; search; save; reports; cloud sync)"],
    ],
    widths=[0.4, 2.9, 0.8, 3.3],
)

# ============ 6. Challenges ============
doc.add_heading("6. Challenges Faced", level=1)
table(
    ["Challenge", "How It Was Solved"],
    [
        ["Keeping AI honest: an LLM could invent distances or wrong orders", "All scores, orders, times and prices are computed in Java (deterministic weighted scoring, route simulation, deadline cross-check); the AI only words explanations, verdicts, instructions and report narratives. If AI output contains hallucinated errand ids they are dropped and re-appended by the backend."],
        ["Accurate campus distances without heavy libraries", "Landmark coordinates were collected from OpenStreetMap and calibrated onto an internal grid; route distances are measured once from the OSRM routing server and cached in walk_times.txt; a calibrated straight-line formula (detour factor, fence-crossing penalty) serves as the offline fallback."],
        ["Designing the AI planner so it cannot be wrong about facts", "The prompt carries a fully precomputed fact sheet (travel minutes, same-pickup groups, chains, deadlines) and the backend re-verifies every leg; conflict flags are computed per errand row in Java, never by the AI."],
        ["Data consistency across restarts and multiple machines", "Strict load-on-start/save-on-change txt persistence with legacy-tolerant field parsing; an optional Firebase mirror with per-record last-write-wins stamps and tombstones for deletions, which degrades silently to local-only when offline."],
        ["GUI usability bugs found during testing (dialogs not closing, buttons resizing on focus, blank dialogs)", "Established reusable patterns: every custom dialog closes through a hidden Cancel button type, focus styles change only colours (not border widths) to keep layout stable, dialogs call sizeToScene when inline errors appear, and each new GUI code path gets a build-path smoke test before release."],
        ["Teamwork and merging", "One shared facade means both frontends and all features call the same methods; shared components (star icons, pickers, dialogs) were agreed early; merges were audited with a checklist (e.g. star-rendering regressions were caught and re-fixed after each merge)."],
    ],
    widths=[3.0, 4.4],
)

# ============ 7. Conclusion ============
doc.add_heading("7. Conclusion", level=1)
p("Campus Errand Hub delivers a complete, working peer-to-peer errand marketplace for UM students: "
  "requesters post and pay for errands, runners find, plan and complete them, and the platform manages the "
  "full lifecycle with enforced rules, persistence, cloud sync and responsible AI assistance. We learned how "
  "to structure a multi-package Java project around a single facade, how to replace collection classes with "
  "plain arrays and counters without losing clarity, how polymorphism can drive role switching cleanly, and "
  "how to integrate an LLM in a way that is genuinely useful but never trusted with facts. Possible future "
  "improvements include per-path walking routes on a visual campus map, hashed passwords and proper "
  "authentication, push notifications for urgent errands, and rating systems for requesters as well as "
  "runners.")

# ============ 8. Individual Contribution ============
doc.add_heading("8. Individual Contribution", level=1)
table(
    ["Member Name", "Matric No.", "Tasks / Classes Completed"],
    [
        ["Leow Yi Han (Leader)", "[Matric No.]", "[Fill in — e.g. project coordination, facade and lifecycle design, integration testing]"],
        ["Yeoh Hui Ling", "[Matric No.]", "[Fill in — e.g. GUI dashboards and design system, location/travel-mode features, weekly reports, cloud sync]"],
        ["Elin Lim Yok Ling", "[Matric No.]", "[Fill in — e.g. runner dashboard features, testing, documentation]"],
        ["Cheng Xin Jun", "[Matric No.]", "[Fill in — e.g. profile features, data seeding, video presentation]"],
    ],
    widths=[1.9, 1.3, 4.2],
)

# ============ 9. References ============
doc.add_heading("9. References", level=1)
for ref in [
    "Oracle. (2024). JavaFX documentation (OpenJFX 21). Oracle Corporation. https://openjfx.io/",
    "Oracle. (2024). Java SE 25 API documentation. Oracle Corporation. https://docs.oracle.com/en/java/javase/25/docs/api/",
    "OpenStreetMap Foundation. (n.d.). OpenStreetMap (OSM) map data. https://www.openstreetmap.org/ (ODbL licence)",
    "OpenStreetMap. (n.d.). OSRM — Open Source Routing Machine public server documentation. https://project-osrm.org/",
    "ip-api. (n.d.). ip-api.com — free IP geolocation API documentation. https://ip-api.com/docs/api:json",
    "Google. (n.d.). Firebase Realtime Database REST API reference. Firebase documentation. https://firebase.google.com/docs/reference/rest/database",
    "Google. (n.d.). Material Design 3 guidelines. https://m3.material.io/",
    "W3C. (2018). Web Content Accessibility Guidelines (WCAG) 2.1. World Wide Web Consortium. https://www.w3.org/TR/WCAG21/",
    "Nielsen, J. (1994). 10 usability heuristics for user interface design. Nielsen Norman Group. https://www.nngroup.com/articles/ten-usability-heuristics/",
    "ILMU. (2026). ILMU AI platform documentation (API endpoint used for AI features). https://www.ilmu.ai/",
]:
    p(ref)

doc.save(OUT)
print("saved", OUT)
