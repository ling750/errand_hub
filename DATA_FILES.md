# Data File Formats — Campus Errand Hub

All data is stored in plain text files using `|` as field separator (any `|` inside a field is stored as `/`). Every file is loaded at startup and fully rewritten after each change. Empty files mean no records.

## Cloud sync (optional, data/sync_state.txt)

When `FIREBASE_DB_URL` is set in config.txt, every record of users / errands / ratings / payments / messages is mirrored to a Firebase Realtime Database (REST, `cloud/CloudSync.java`) after each save, and newer cloud records are merged back on startup. Conflicts are resolved per record by **last write wins**: the record with the newest `updatedAt` timestamp wins. Saved/bookmarks, availability and base location are retired features and are **not** synced; the cloud user record omits those fields (6 fields: `userId|name|password|userType|activeRole|photoPath`).

- **data/sync_state.txt** — one line per record: `store|recordId|lastKnownStamp` (e.g. `errands|E001|1796786600000`). It remembers each record's last synced timestamp across restarts so the startup merge can tell which copy (local or cloud) is newer. Machine-local; not synced itself. A stamp of `-1` marks a record deleted locally (e.g. a chat thread cleared when its errand completes) so the pull does not resurrect it.
- **Cloud record shape** — each cloud node under `/<store>/<id>` holds `{ "f": "<the record line>", "t": <updatedAt epoch ms> }`; user nodes additionally carry `"a": "<avatar PNG as base64>"`, which each machine writes to its own `data/avatars/` folder (photoPath is remapped to the local copy on pull). On the first run against a fresh cloud database, the app bootstraps it with the machine's full local store. Deleted records are removed from the cloud via REST DELETE.
- **Chat lifecycle** — a chat thread exists only while its errand is Accepted; completing OR cancelling the errand deletes the whole thread locally and in the cloud, and sending on a non-accepted errand is rejected with a clear error.
- **Offline** — no URL configured, network down, or database unreachable: the app runs purely from the local txt files (`Cloud sync off/offline` status), exactly as without this feature.

## data/users.txt — one line per user

| Field | Meaning |
|---|---|
| userId | login id, unique |
| name | display name |
| password | stored as entered (MVP; no hashing — noted in report challenges) |
| userType | `RQ` = Requester object, `RN` = Runner object |
| activeRole | `REQUESTER` or `RUNNER` — which dashboard is active (role switching) |
| available | `1`/`0`, only meaningful when userType is `RN` |

Example: `elin|Elin Lim|pass123|RN|RUNNER|1`

Note: legacy lines with a 7th `baseLocation` field are tolerated on load (extra field ignored) and rewritten in the 6-field format on the next save. Runners no longer have a stored location — their current position is detected via IP geolocation at recommendation time (see LocationService).

## data/errands.txt — one line per errand

| Field | Meaning |
|---|---|
| errandId | `E` + zero-padded number, e.g. `E001` |
| requesterId | who posted it |
| runnerId | assigned runner, empty while Pending |
| category | e.g. Parcel pickup, Food pickup, Grocery, Item delivery, Queuing |
| description | free text |
| pickupLocation | free text (campus location) |
| dropoffLocation | campus landmark, or the literal `Same as pickup` for on-site errands (done entirely at the pickup location, e.g. parcel collection or queuing — no delivery leg) |
| deadline | `yyyy-MM-dd HH:mm` |
| payment | offered amount in RM |
| status | `Pending` / `Accepted` / `Completed` / `Cancelled` — requester may cancel while Pending or Accepted (runner is cleared); payment and rating state live in payments.txt / ratings.txt |
| urgent | `1`/`0` — requester-flagged as needing immediate attention (lines without this field load as `0`) |
| completedAt | `yyyy-MM-dd HH:mm` when the runner completed the errand; empty unless Completed. Legacy completed rows without this field keep history but are excluded from weekly report buckets (lines without this field load as empty) |

## data/messages.txt — one line per chat message
| completedAt | `yyyy-MM-dd HH:mm` when the runner completed the errand; empty unless Completed. Legacy completed rows without this field keep history but are excluded from weekly report buckets (lines without this field load as empty) |

| Field | Meaning |
|---|---|
| messageId | `M` + zero-padded number, e.g. `M001` |
| errandId | which errand's thread the message belongs to |
| senderId | requester or assigned runner |
| text | single-line free text |
| timestamp | `yyyy-MM-dd HH:mm`, stamped when sent |

## data/saved.txt — one line per saved errand

| Field | Meaning |
|---|---|
| runnerId | who saved it |
| errandId | the saved errand |

## data/ratings.txt — one line per rating

| Field | Meaning |
|---|---|
| errandId | which completed errand it rates |
| runnerId | runner being rated |
| stars | integer 1–5 |
| comment | free text |

## data/payments.txt — one line per payment

| Field | Meaning |
|---|---|
| errandId | the errand being paid for |
| requesterId | payer |
| runnerId | payee |
| amount | RM, agreed directly between the two (simulated) |
| status | `Unpaid` / `Paid` |

## data/walk_times.txt — one line per cached measured route

Real routed distances between campus landmarks, measured once with the
OSRM routing server (OpenStreetMap data) and cached so the network is
never asked twice. The travel mode (Walking / Cycling / Driving) applies
its own speed to the cached metres at ranking time. When the router is
unreachable, a calibrated straight-line formula is used instead and
nothing is written to this file.

| Field | Meaning |
|---|---|
| from | origin landmark name |
| to | destination landmark name |
| metres | measured route distance, e.g. `1023.7` |

## Other files

- **config.txt** — `API_KEY=...`, `API_ENDPOINT=...`, `MODEL=...`, optional `LOCATION_ENDPOINT=` (IP geolocation) and `ROUTE_ENDPOINT=` (OSRM routing server) overrides, and optional `FIREBASE_DB_URL=` / `FIREBASE_AUTH_SECRET=` for cloud sync (gitignored; real keys never committed; evaluators copy `config.example.txt`).
- **ai_log.txt** — timestamped log of every AI prompt and reply shown to a user (appended, never cleared).

### reports/ — generated weekly runner performance reports

One pair per runner (the LATEST report only):
`report_<runnerId>_<weekStart>.txt` (plain text, course-required) and
`report_<runnerId>_<weekStart>.html` (styled, fully self-contained twin:
inline CSS + SVG charts + base64 avatar, no external assets). Generating
overwrites the pair — a new week deletes the previous week's files. If
the week's underlying data has not changed since the stored report,
regeneration re-serves it as-is (no AI call, no file rewrite).

**Report contents:** scorecard (earnings paid, awaiting payment, errands
completed, average rating), AI narrative + 3 coaching tips (marked
`[AI-generated]`, or deterministic text marked `[offline mode]` when the
AI service is down — the LLM never computes numbers, it only interprets
the fact sheet the backend sends), earnings-by-category chart, the week's
completed errands, ratings received, and week-over-week deltas against
the previous week's stored report when one exists.

### data/reports.txt — one line per runner: their latest weekly report (sync record)

The store behind the files above; this record is what syncs across
machines (cloud key `runnerId`, same last-write-wins merge as the data
stores). ONE record per runner — a new generation replaces it.

| Field | Meaning |
|---|---|
| runnerId | report owner (the record key — one record per runner) |
| weekStart | `yyyy-MM-dd` of the report week's Sunday |
| generatedAt | epoch millis of the last generation (last-write-wins stamp) |
| signature | `;`-separated data summary `w=week;e=earnings;p=pending;c=completed;r=avgRating;n=ratingCount` — matching it short-circuits regeneration (no AI call) |
| body | the full txt report, newlines escaped as `~`, `|` as `/` |
