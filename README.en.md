# GPS asset tracker

*[Versión en español](README.md)*

Shows on a map where devices assigned to technicians and vehicles are, with route history. It keeps working when the phone goes offline: positions are stored and sent later.

![Dashboard with fictional data](docs/panel.png)

## Architecture

```text
Android app ──HTTPS──▶ FastAPI API ──▶ SQLite or PostgreSQL
 (Kotlin, Room)            │
                           └──▶ Web dashboard (Leaflet)
```

- **`app/`**: visible location service, local Room queue and WorkManager sync. Android 8 or later.
- **`backend/`**: receives batches of positions without duplicating them and validates every field. Each device has its own revocable credential, and only its hash is stored.
- **`dashboard/`**: map, route playback, filters, CSV export, and technician and vehicle assignment.

## Try it without a phone

```bash
python -m venv backend/.venv
backend/.venv/Scripts/python -m pip install -r backend/requirements-dev.txt   # on Linux: backend/.venv/bin/python
backend/.venv/Scripts/python demo.py
```

Open the printed address and sign in with the temporary credential. The demo uses three made-up devices and routes, and deletes its database when you stop it with Ctrl+C.

## Set it up

```bash
backend/.venv/Scripts/python backend/setup.py     # creates backend/.env with random credentials
backend/.venv/Scripts/python run_server.py
```

The dashboard is at `http://localhost:8810/dashboard/`. Settings are described in `backend/.env.example`. `backend/` also has a `docker-compose.yml` with PostgreSQL.

Build the app with Android Studio and JDK 17 or 21. Create the device credential in the dashboard and enter it in the app with the server address.

## What has been tested

- API: 26 tests pass.
- Dashboard: the browser test passes for sign-in, a 2,305-position history, CSV, playback, filters and malicious text.
- App: it builds and its 7 unit tests pass. The instrumented tests were only compiled.
- This version was not tested on a real phone, with Docker or with PostgreSQL.

## Limitations

HTTPS is required outside a test network. There is a single administrator credential, with no users or roles, and history is not deleted automatically.

## Privacy

A person's location is personal data. Tell them, have a legal basis for tracking their device, limit the hours and delete the history you do not need.

## Licence

[MIT](LICENSE). Leaflet keeps its BSD-2-Clause licence in `dashboard/vendor/LICENSE`. Maps are © OpenStreetMap contributors.
