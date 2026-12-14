# HealthVision AI

A healthcare management system built as a Spring Boot modular monolith with a React frontend and two Python AI services.

> **Learning/demonstration project. Not a medical device.** Use synthetic data only. Do not enter real patient information.

## What it does

| Area | Features |
|---|---|
| Accounts | Sign-in, eight roles, account lockout, password change, audit log |
| Patients and doctors | Registration, allergies, departments, doctor shifts and leave |
| Appointments | Free-slot booking without double booking, check-in, cancel, no-show |
| Medical records | Visits, vitals, diagnoses, signed notes with addenda, prescriptions with allergy warning |
| Laboratory | Test catalogue, order → collect → result → verify, abnormal flags |
| Pharmacy | Stock batches, dispensing by earliest expiry, low-stock flag |
| Billing | Charges, invoices, payments (recorded only; no payment gateway), void |
| Wards and nursing | Beds, admit, transfer, discharge, tasks, medication record, notes |
| Monitoring | Webcam frames analysed by YOLO pose; fall, bed-exit and immobility alerts |
| AI assistant | Record summary, and optional Claude-written answers |
| Reports | Dashboard for administrators |

**Not built:** refunds, insurance claims, drug-interaction checks, email/SMS notifications, live push (alerts are polled every 3 seconds).

## Stack

| Area | Technology |
|---|---|
| Backend | Java 21, Spring Boot 4.2.0, Spring Modulith 2.2.0, Gradle 9.9.4 (wrapper) |
| Frontend | React 19, TypeScript 7, Vite 8, Material UI |
| AI services | Python 3.12, FastAPI, Ultralytics YOLO |
| Data | PostgreSQL 18, MongoDB 8 |

## Prerequisites

- JDK 21, Node.js 24, Python 3.12
- PostgreSQL and MongoDB installed locally ([setup](docs/local-databases.md)), or Docker

## First-time setup

Commands are for Windows PowerShell, run from the repository root.

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
```

Fill the blank values in `.env` (database passwords and ports, `JWT_SECRET` of at least 32 random characters,
`BOOTSTRAP_ADMIN_PASSWORD` of at least 12 characters, `SERVICE_TOKEN`). The file is git-ignored.

```powershell
cd frontend; npm ci; cd ..
cd ai-services\assistant;  python -m venv .venv; .venv\Scripts\python -m pip install -r requirements-dev.txt; cd ..\..
cd ai-services\monitoring; python -m venv .venv; .venv\Scripts\python -m pip install -r requirements-dev.txt -r requirements-yolo.txt; cd ..\..
```

The YOLO libraries are large. The model file is downloaded the first time a camera frame is analysed.

If you use Docker for the databases instead of local installations:
`docker compose --env-file .env -f infra/docker-compose.yml up -d` (ports 5433 and 27018; not yet tested here).

## Run

```powershell
powershell -ExecutionPolicy Bypass -File scripts\start-local.ps1
```

Open http://localhost:5173. Sign in with `BOOTSTRAP_ADMIN_EMAIL` and `BOOTSTRAP_ADMIN_PASSWORD` from `.env`.
Close the four windows to stop the application.

The bootstrap admin is created only while there are no users. Changing the values in `.env` later does not change the account.

## Demo data

With the backend running, `python scripts/seed-demo-data.py` adds synthetic staff, patients, appointments, visits,
lab work, stock, admissions and invoices. Sign in as `doctor1@demo.local`, `doctor2`, `nurse`, `reception`, `lab`,
`pharmacy`, `billing` or `patient` (all `@demo.local`) with `DEMO_USER_PASSWORD` from `.env`, which the script generates.

## Setting up a hospital (in this order)

1. **Users** (admin): create a doctor, nurse, receptionist, lab technician, pharmacist and billing user.
2. **Doctors** (admin): add a department, add the doctor profile, add weekly shifts.
3. **Wards and beds**, **Pharmacy** medicines and stock, **Laboratory** tests.
4. Receptionist: register a patient, book an appointment, check them in.
5. Doctor: **Appointments** → *Start visit*, then record, prescribe and order tests.
6. Lab technician, pharmacist and billing staff complete their steps.

Each role sees only its own pages.

## Patient monitoring

Admit a patient who has consented to monitoring (a checkbox on the patient), sign in as a nurse or doctor,
open **Monitoring**, choose the patient and start the camera. Frames are not stored.

The detection rules are simple heuristics: they miss events and raise false alarms. Never rely on them for safety.

## AI assistant

Out of the box the assistant shows a summary built from the database, without any AI. To let Claude write answers:

1. Set `ASSISTANT_LLM_ENABLED=true` in `.env`.
2. Sign in with `ant auth login`, or set `ANTHROPIC_API_KEY` in `.env`.
3. Restart the assistant service.

**This sends the patient's record summary and your question to Anthropic.** Use synthetic data only.
The request uses Claude Opus 5.5 with server-side fallback, so a declined request may be answered by another Claude model.
API use is billed.

## Checks

| Part | Command |
|---|---|
| Backend, with integration tests on throwaway databases | `powershell -ExecutionPolicy Bypass -File scripts\test-with-local-db.ps1` |
| Frontend (in `frontend`) | `npm run lint`, `npm test`, `npm run build` |
| AI services (in each folder) | `.venv\Scripts\python -m pytest` |
| Running services | `postman collection run postman/healthvision-health.postman_collection.json` |

A plain `.\gradlew.bat build` skips the integration tests when neither Docker nor the `HV_IT_*` variables are available.

## Layout

```
backend/        Spring Boot API
frontend/       React single-page app
ai-services/    assistant/ and monitoring/ (FastAPI)
infra/          Docker Compose for the databases
scripts/        start and test scripts
docs/           architecture, decisions, local database setup
postman/        health-check collection
```

## Before any real use

- Services listen on `127.0.0.1` over plain HTTP. Add TLS and set `SECURE_COOKIE=true` before exposing anything.
- MongoDB must have access control enabled.
- Ultralytics YOLO is **AGPL-3.0**; a closed-source commercial product needs a paid licence or another detector.
- Health data is regulated. Nothing here has been assessed for compliance.

## Documentation

- [Architecture](docs/architecture.md)
- [Decisions](docs/decisions.md)
- [Using local databases instead of Docker](docs/local-databases.md)
