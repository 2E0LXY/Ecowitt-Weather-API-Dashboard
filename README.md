# Ecowitt Weather Dashboard (FastAPI + SQLite + AI Forecast)

Live weather dashboard for Ecowitt stations with:
- live current conditions
- server-configured Ecowitt and Weather Underground API credentials
- Configured local Weather Underground PWS and Cefas WaveNet buoy lookups
- local SQLite history storage
- trend/stat summaries from saved data
- optional Gemini AI 24-hour forecast narrative
- GitHub Actions Android APK build through Capacitor

## What this does

This project has two parts:
1. `api/` FastAPI backend that pulls Ecowitt data and stores snapshots to SQLite.
2. `static/weather.html` dashboard frontend that reads backend endpoints.

The backend can auto-save periodic snapshots (recommended on VPS via systemd timer), so your trends and AI summary survive browser refreshes and reconnects.

Configure one station per backend in api/.env. Live data and daily history require FastAPI. All clients share the same station. Select an instrument to jump to its detailed readings. Gauge arcs stop at the printed limits while numeric values show the actual reading.

## Project structure

- `api/app.py` main backend app
- `api/requirements.txt` Python dependencies
- `api/.env.example` environment template
- `static/weather.html` dashboard UI
- `package.json` Capacitor Android build scripts
- `.github/workflows/android-apk.yml` GitHub Actions APK workflow
- `data/weather_data.db` SQLite database (created automatically)
- `index.html` redirect to `/weather-dashboard/static/weather.html`

## Requirements

- Python 3.10+
- `pip`
- `venv` (recommended)
- Reverse proxy (Caddy/Nginx) for production

## 1) Get Ecowitt API credentials

1. Sign in at [Ecowitt](https://www.ecowitt.net/).
2. Open the developer/API section and create/find:
   - Application Key
   - API Key
3. Find your station MAC address (format like `AA:BB:CC:DD:EE:FF`).
4. Test quickly (optional):
   - `GET https://api.ecowitt.net/api/v3/device/real_time?...`

## 2) (Optional) Get Gemini API key for AI Forecast

1. Create a key in [Google AI Studio](https://aistudio.google.com/app/apikey).
2. Copy the key into `GEMINI_API_KEY` in `.env`.
3. Default model is `gemini-2.5-flash-lite` (low-cost).

If `GEMINI_API_KEY` is blank, the dashboard still works, but AI forecast will show unavailable.

## 3) Configure environment variables

From `api/`:

```bash
cp .env.example .env
```

Edit `.env` and fill:

- `APPLICATION_KEY=...`
- `API_KEY=...`
- `MAC_ADDRESS=AA:BB:CC:DD:EE:FF`
- `WEATHER_DB_PATH=../data/weather_data.db` (or absolute path on VPS)
- `GEMINI_API_KEY=...` (optional)
- `GEMINI_MODEL=gemini-2.5-flash-lite` (optional)
- `BACKUP_LLM_PROVIDER=openrouter` (or `openai`)
- `OPENROUTER_API_KEY=...` (recommended backup)
- `OPENROUTER_MODEL=openai/gpt-4o-mini`
- `SATELLITE_BASE_URL=http://zx3de49.glddns.com:8080`
- `SATELLITE_AI_IMAGES_ENABLED=true`
- `SATELLITE_AI_IMAGE_ENHANCEMENT=equidistant_221_composite`
- `SATELLITE_AI_IMAGE_COUNT=2`
- `OPENAI_API_KEY=...` (optional alternative backup)
- `OPENAI_MODEL=gpt-4o-mini`

## 4) Run locally

Linux/macOS:

```bash
cd api
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
uvicorn app:app --host 0.0.0.0 --port 8000
```

Windows (PowerShell):

```powershell
cd api
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
uvicorn app:app --host 0.0.0.0 --port 8000
```

Open:
- `http://127.0.0.1:8000/weather-dashboard/static/weather.html`

## 5) Backend API endpoints

- `GET /health` health check
- `GET /api/current` fetch latest Ecowitt payload
- `GET /api/current?save=1` fetch latest + save snapshot

- `GET /api/history?day=2026-06-01` fetch one day for the configured station
- `POST /api/snapshot` save one snapshot
- `GET /api/trend?hours=6` trend summary from DB
- `GET /api/stats?hours=24` 24h DB stats
- `GET /api/snapshots?limit=100` recent snapshots
- `GET /api/ai-forecast` AI text summary using DB + current data
- `GET /api/satellite/latest` latest METEOR capture metadata + proxied image URL
- `GET /api/satellite/image?url=...` proxied satellite image stream
- `GET /api/wu/nearby` configured station area
- `GET /api/cefas/buoys` configured station area
- `GET /api/nowcast` configured station area

Marine buoy data returns `not_near_marine_buoys` when no Cefas WaveNet buoy is within 100 miles of the configured location.

## Android APK build

This repo includes a Capacitor build path for Android.

Run locally if Node and Android tooling are installed:

```bash
npm install
DASHBOARD_API_BASE=https://2e0lxy.uk npm run android:apk
```

On GitHub, set the repository variable `DASHBOARD_API_BASE` to the HTTPS backend URL, then open **Actions -> Build Android APK -> Run workflow**. The unsigned release is uploaded as the `ecowitt-weather-unsigned` artifact.

Set DASHBOARD_API_BASE to your HTTPS backend URL before building Capacitor assets. Do not include credentials in the URL. Web deployments use same-origin routes.

## AI failover behavior

The AI endpoint uses provider failover:
1. Primary: Gemini (`GEMINI_API_KEY`)
2. Backup: OpenRouter or OpenAI (based on `BACKUP_LLM_PROVIDER`)
3. Final fallback: local DB-generated forecast text

If Gemini quota is exhausted, the app will automatically try the backup provider before falling back locally.

When `SATELLITE_AI_IMAGES_ENABLED=true`, Gemini also receives the latest two matching METEOR images as visual context. Backup providers receive the image metadata only.

## 6) Recommended production setup (VPS)

1. Put project at `/var/www/weather-dashboard`
2. Create Python venv in project folder
3. Install requirements
4. Create `weather-dashboard.service` (uvicorn)
5. Create `weather-collector.timer` + `weather-collector.service` for periodic `GET /api/current?save=1`
6. Reverse proxy `/api/*` to `127.0.0.1:8000`
7. Serve static from `/var/www`

## 7) Data persistence behavior

- Browser refresh/close does **not** delete history.
- DB lives on disk (`WEATHER_DB_PATH`), so history remains across restarts.
- Trend/Stats/AI quality improves as more snapshots are collected.

## 8) Security notes

- Never commit real keys in `.env`.
- Keep `.env` server-side only.
- Rotate keys if accidentally exposed.

Production web hosting uses the 2e0lxy.uk shared styles and navigation at the domain root. The Android build packages Tailwind, icons and Chart.js locally. Legacy debug builds need to be uninstalled before installing the signed release.

## Direct Android releases

Serve index.html, site.js, site.css, install.png, latest.json and the signed APK under /weather-android/ on www.2e0lxy.uk. Keep Python scripts, release keys and databases outside the web root.

The Actions workflow builds an unsigned release artifact. Verify the artifact SHA-256 from GitHub before signing. Use the existing direct-distribution key on the production host. Back up the key and its passphrase separately in secure storage. Never commit them. From the private signing directory, with the new artifact extracted and VERSION set to the build version, run

    java -cp 'tools/usr/share/java/*' com.android.apksigner.ApkSignerTool sign --ks direct.p12 --ks-pass file:direct.pass --out "Ecowitt-$VERSION.apk" app-release-unsigned.apk
    java -cp 'tools/usr/share/java/*' com.android.apksigner.ApkSignerTool verify --verbose --print-certs "Ecowitt-$VERSION.apk"

Confirm the certificate matches the previous release. Each new build needs a higher version code. Install the versioned APK first, update the release notes, static download link and checksum, then publish latest.json last. The app checks this manifest on launch, resume and hourly while active. It never silently installs a package.

## Tester administration

Use SSH on the website host. Run python3 /root/ecowitt-android/review.py counts, volunteers or requests. Review requests regularly, verify ownership before disclosing or changing records, and remove resolved requests. Do not post personal data in GitHub. Signups are unverified expressions of interest. Confirm address ownership before adding volunteers in Play Console. Only Google Play opt-ins count. No invitations are sent automatically.

The service user owns /var/lib/ecowitt-testers (0700). The FastAPI route /api/weather-beta requires same-origin JSON. Cron runs expire.py hourly, removing registrations after 90 days and privacy requests after 30 days. Apply removal requests to any exported lists as well.

## Closed-test invitations

On the website host use /usr/local/bin/weather-invites status. Signup remains open when delivery is paused. The private command runs under www-data inside the existing volunteer database. No public route exposes addresses. Invitations are limited to 50 per rolling day. Withdrawals remove associated queue entries. Requests for deletion suppress pending email.

Before enabling, create a dedicated Google Group with self-join enabled, limit member visibility and posting to managers, and add its group email to the closed testing track in Play Console. Publish the test bundle and verify access with a non-admin tester. Copy the group web URL and the Play Console web opt-in URL. Verify the scheduled sender is active before running:

    /usr/local/bin/weather-invites enable 'GROUP_WEB_URL' 'PLAY_WEB_OPT_IN_URL'

Use /usr/local/bin/weather-invites pause to stop delivery. Check status after any update of the download page and reapply the selected setting to refresh its message. The sender claims one recipient at a time, checks eligibility again, sends via Gmail, then records delivery. Uncertain deliveries are held for manual review after ten minutes. Check the ticket reference in Gmail Sent before recording a send with the sent command or releasing a failed claim. Never automatically resend uncertain deliveries. Google Group membership and Play opt-in are separate actions taken by each tester.
