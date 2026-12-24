# HealthOS 🩺

> One AI. Every health signal. One clear next step.

HealthOS is a mobile-first app that lets a person scan a medicine, a blood test, or a glass of water, and get one AI-generated answer that ties everything together with their history.

The user takes a photo (or types values manually) and receives clear, structured information, with **Gemini AI** doing the OCR, the analysis, and the plain-language explanation.

HealthOS is designed as an **information and safety-support tool**, not as a replacement for professional medical advice.

![HealthOS architecture, user flow, and dashboard](docs/healthos-overview.jpg)

---

# 🏗️ Architecture

```text
┌───────────────────────────────┐
│         📱 iPhone / Web       │
│         HealthOS App          │
│                                │
│  Scan Medicine                │
│  Scan Blood Report             │
│  Check Water                  │
│  AI Health Assistant (chat)   │
│  Dashboard                    │
└───────────────┬────────────────┘
                │
                │ HTTPS / REST (JSON)
                ▼
┌────────────────────────────────┐
│       ☕ Spring Boot API       │
│                                │
│  Controllers                  │
│  Validation                   │
│  Services                     │
└───────┬───────────┬───────────┘
        │           │
        ▼           ▼
┌──────────────┐ ┌────────────────┐
│  Feature      │ │  Gemini AI     │
│  Services     │ │  Service       │
│  (Medicine /  │ │  (OCR + text   │
│  Blood /      │ │  analysis,     │
│  Water /      │ │  falls back to │
│  Dashboard)   │ │  local rules   │
└──────┬────────┘ │  if it fails)  │
       │           └────────────────┘
       ▼
┌────────────────────────────────┐
│         H2 Database            │
│      (file-based, JPA)         │
│                                │
│  Users                         │
│  Medicines / Medication logs   │
│  Blood reports / Measurements  │
│  Water checks                  │
│  Chat history                  │
└────────────────────────────────┘
```

### Important architecture principle

**AI reads and explains; arithmetic decides.** Gemini reads photos and Exa (then Gemini) explains and answers questions. But whether a *typed* number is inside a reference range is a comparison, so the built-in rules always make that call, and an AI answer that disagrees with them is dropped. If AI is missing or fails, every typed entry still works. The app never phrases anything as a diagnosis or a treatment instruction.

* **Units matter.** A lab value typed without a unit is only judged when every plausible unit gives the same answer. Otherwise the app asks for the unit (glucose 25 is very high in mmol/L and very low in mg/dL).
* **Photos are never guessed.** An unreadable photo is an error, not a saved result. A photo of water can show a problem but is never reported as safe.
* **Urgent things skip the AI.** Messages that sound like an emergency get emergency numbers at once, and critical lab values say to get advice today.

---

# 🛠️ Technology Stack

## Mobile

* React Native
* Expo (lets the real app run on your iPhone via Expo Go without needing a Mac day-to-day; a Mac + Apple Developer account is only needed later, for an actual signed App Store build)
* React Native Web (same codebase, browser fallback — no install needed)

## Backend

* Java
* Spring Boot
* Spring Web
* Spring Data JPA
* Bean Validation
* Lombok

## Database

* H2, file-based (`jdbc:h2:file:./data/healthos`) — not in-memory, so data survives restarts
* Swappable for PostgreSQL later via a config change (JPA means no code rewrite)

## AI

* Google Gemini API (`generateContent`, multimodal — image + prompt in one call), called server-side only so the key never reaches the client

## Infrastructure (later, once we deploy)

* **Render** for the Spring Boot API + Postgres, **Netlify** for the Expo web build — see [Deployment](#-deployment) and [Credits](#credits--student-opportunities). Paid Render avoids the free-tier cold start.

## API Documentation

* OpenAPI / Swagger (planned, once the endpoints below are implemented)

---

# 📂 Project Structure

```text
MedWise-app/
├── src/main/java/com/healthos/healthos/   Spring Boot API
│   ├── config/  controller/  dto/  entity/  repository/  service/
├── src/main/resources/                    application.properties, Flyway migrations
├── src/test/                              unit and API tests
├── app/                                   Expo / React Native (iPhone + web)
│   ├── App.js, app.json, package.json
│   └── src/  api/  components/  hooks/  navigation/  screens/  theme/
├── pom.xml, mvnw                          backend build
├── start.sh, stop.sh                      run and stop backend + app together
└── render.yaml, netlify.toml              deployment
```

---

# 🔌 API

`GET /api` lists every endpoint. The app sends an `X-Device-Key` header (64 hex characters) with each request; without it you get the default user, which has sample data. The Docker image sets `HEALTHOS_REQUIRE_DEVICE_KEY=true`, so a hosted server answers 401 instead.

| Endpoint | What it does |
|---|---|
| `GET /api/health` | Liveness, and which AI providers are configured |
| `GET /api/dashboard` | Score with its reasons, next step, medicines, latest blood and water |
| `POST /api/medicine/scan` | Multipart `name` and/or `image` |
| `POST` / `DELETE /api/medicine/{id}/taken` | Log a dose / undo the latest one |
| `GET /api/medicine`, `DELETE /api/medicine/{id}` | List, delete |
| `POST /api/blood/scan` | Multipart `image` and/or `values`: `{"glucose": {"value": 7.2, "unit": "mmol/L"}}` |
| `GET /api/blood`, `DELETE /api/blood/{id}` | List, delete |
| `POST /api/water/check` | JSON with any of `ph`, `tds`, `chlorine`; or multipart with `image` |
| `GET /api/water`, `DELETE /api/water/{id}` | List, delete |
| `POST /api/chat`, `GET /api/chat`, `DELETE /api/chat` | Ask, read history, clear |
| `POST /api/me/sample-data` | Fill an empty account with sample data, removed again when the first real record is added |
| `DELETE /api/me` | Delete everything stored for this device |

The score starts at 100 and loses 15 points for each marker whose latest reading is outside its range (up to four) and 10 if the latest water check needs attention.

---

# 🤖 AI Integration

Photos are read by Gemini (`GeminiService`, needs `GEMINI_API_KEY`). Typed entries are explained by Exa (`ExaService`, needs `EXA_API_KEY`). AI calls are capped per day, at 60 per person and 1000 in total (`AI_CALLS_PER_USER_PER_DAY`, `AI_CALLS_PER_DAY`); after that the built-in rules answer. Device keys are free to make, so on a public server also set `CLIENT_ADDRESS_HEADER` to the header in which your host puts the visitor's real address. That turns on a limit of 200 calls per address (`AI_CALLS_PER_ADDRESS_PER_DAY`), so one script cannot use up everyone's calls. Send a request with a made-up value first, to check that your host overwrites it. Chat tries Exa, then Gemini, then an answer built from the user's own log (`LocalAssistant`). Reference ranges and critical limits live in `LabRanges`. They are general adult values, checked against published tables, and should still be reviewed by a clinician before any public release.

The AI must not:

* Diagnose the user
* Invent a dose or a treatment instruction
* Tell the user to stop a prescribed medication
* Claim a medicine or water sample is definitely safe for a specific person
* Replace professional medical advice

---

# 🗄️ Database

H2 (file-based) is the primary database for now, swappable for PostgreSQL later without a schema rewrite (plain JPA entities, no H2-specific features used).

```text
users
medicines
medicine_doses
blood_reports
water_checks
chat_messages
```

Every table is scoped by `user_id`. There is no login: the app creates a random key on first launch (Keychain/Keystore on phones, `localStorage` on the web), and the server stores only its SHA-256 hash. Records cannot be recovered or moved to another device if the key is lost. Records saved before device keys existed go to the first device that connects to a server running locally. On a hosted server (`HEALTHOS_REQUIRE_DEVICE_KEY=true`) they stay hidden, because they were shared by everyone who used it.

---

# 🔐 Environment Variables

Secrets and environment-specific configuration must never be committed to Git.

Create a local `.env` file based on `.env.example` (already confirmed and in place):

```env
GEMINI_API_KEY=
GEMINI_MODEL=gemini-3.5-flash-lite
EXA_API_KEY=
SERVER_PORT=8080
```

`.gitignore` already excludes `.env` and the H2 data files.

---

# 🚀 Local Development

## Prerequisites

* Java 21
* Docker Desktop (only needed once we move to Postgres for deployment — not required for H2 locally)
* Node.js, npm
* Expo tooling
* Git

## One-command start/stop

```bash
./start.sh   # starts the backend AND the Expo app together
./stop.sh    # stops both, including any child processes (e.g. Metro)
```

`.env` is optional: copy `.env.example` to `.env` to add AI keys. Without them, typed entries use the local rules and photos cannot be read. Logs go to `logs/backend.log` and `logs/app.log`; `tail -f` either to watch it live. Run `./stop.sh` any time to shut everything down cleanly, including anything else running from this folder.

## Backend only

```bash
./mvnw spring-boot:run
```

Runs on `http://localhost:8080`.

## iPhone / Web App only

```bash
cd app
npm install
npx expo start
```

Scan the QR code with **Expo Go** on your iPhone for the native app, or press `w` for the web build in a browser.

On a phone, the app finds the backend on the computer running Expo, as long as both are on the same Wi-Fi. Set `EXPO_PUBLIC_API_URL` in `app/.env` to use another server. Exported builds use the Render backend URL.

---

# 🐳 Deployment

**Current pick: Render (API) + Netlify (web)**, using available student/partner credits. A paid Render instance stays warm — the old objection to Render was only the *free-tier* ~30s cold start.

```text
iPhone (Expo Go)  ──┐
Browser (Netlify) ──┼── HTTPS ──▶  Render  (Spring Boot + Postgres)
                    ┘                     GEMINI_API_KEY and EXA_API_KEY live here only
```

| Option | Role for HealthOS |
|---|---|
| **Render** | Spring Boot API + managed Postgres. `$100` credits cover a small always-on Java service. Set `SPRING_PROFILES_ACTIVE=prod` and the Gemini key as env vars. |
| **Netlify** | Expo web export (`npx expo export --platform web`). HTTPS for the browser app. `3,000` credits. |
| Railway | Still a good host, but we have Render credits and no Railway credits. Keep as a fallback. |
| Fly.io | More control, more manual setup than this stage needs. |
| Self-hosted VPS | Cheapest at scale, but you own OS updates, security, backups, and uptime. |

Switching later is a config change (JDBC URL + `EXPO_PUBLIC_API_URL`), not a rewrite.

---

# Credits / student opportunities

Promo codes stay in the vendor dashboards — **never commit them** (not in this README, not in `.env.example`, not in Git).

| Credit | Amount | Use for HealthOS |
|---|---|---|
| **Render** | $100 | **Deploy now.** Backend + Postgres, always-on so the health app does not sleep. |
| **Netlify** | 3,000 credits | **Deploy now.** Host the Expo web build. |
| **Cursor** | $30 | Keep building features in this repo. |
| **Exa** | $50 | **Wired into `POST /api/chat`.** Public-web lookup before Gemini replies. Set `EXA_API_KEY` on the server (and on Render later). |
| **Firecrawl** | 10,000 credits | Skip for MVP. Scraping drug/label sites has ToS risk; Gemini already reads the photo. |
| **ElevenLabs** | 1 month | Optional later: spoken summaries. Demo, not launch. |
| **Wispr Flow** | 3 months Flow Pro | Personal dictation while coding. Not part of the product. |

Redeem Render and Netlify first. Point Expo Go / Netlify at the Render URL. Never put `GEMINI_API_KEY` or `EXA_API_KEY` on Netlify.

---

# 🧪 Testing

* **Unit tests** for services, the fallback rule logic, validation, and data transformations.
* **App tests** for reading typed lab values: `cd app && npm test`.
* **Integration tests** for REST endpoints, H2/JPA integration, and the Gemini call (mocked).
* Testcontainers may be introduced later if/when the project moves to Postgres.

---

# 🔒 Security

* API keys live in environment variables only, never in code or client-side.
* Gemini credentials never reach the mobile/web app — all calls happen server-side.
* Validate all incoming requests.
* Configure CORS for the app's origin(s).
* Handle Gemini failures without leaking stack traces to the client.
* Avoid logging secrets.
* Avoid storing more personal health data than the feature needs.
* HTTPS in production (handled by Render and Netlify).

---

# ⚠️ Medical Disclaimer

HealthOS provides general health information and is not a substitute for professional medical advice.

Information provided by the app should not be used to diagnose a condition, change prescribed treatment, or make emergency medical decisions.

Users should consult a qualified doctor or pharmacist for advice specific to their situation.

---

# 📈 Development Strategy

## Phase 1 — Foundation
Repository → Spring Boot → health endpoint → H2 (file-based)

## Phase 2 — Core scans
Medicine scan → Blood scan → Water check, each with photo + manual entry and a working local fallback

## Phase 3 — Gemini integration
Wire real Gemini calls into all three scans, fallback becomes the safety net rather than the primary path

## Phase 4 — AI Health Assistant
Chat endpoint pulling 6 months of history (summarized) as context, plus Exa web lookup before Gemini replies

## Phase 5 — Mobile
Expo/React Native app wired to the backend, iPhone-first with a web build from the same code

## Phase 6 — Deployment
Render (backend + Postgres) + Netlify (Expo web) → HTTPS → app points at the Render URL

## Phase 7 — App Store (later, deferred)
Apple Developer account → signed build → submission

---

## ⚠️ Status

Working locally: medicine, blood and water checks, dashboard, history and chat, with local rules when no AI key is set.

Without `DATABASE_URL`, a hosted backend keeps its data in a file that is lost on every deploy, so attach Postgres before real use.

Hosting needs a running Render service; the web build cannot load data while that service is suspended.

---

## 👨‍💻 HealthOS

**HealthOS — Scan it. Understand it. Know your next step.**