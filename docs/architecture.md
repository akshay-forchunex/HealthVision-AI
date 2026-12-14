# Architecture

This is the originally approved design. The application is implemented, with the differences recorded in
[decisions.md](decisions.md) (decisions 8 to 14) and the "Not built" list in the [README](../README.md).
Module, table and phase names below may not match the code exactly.

## System context

```
React SPA ──REST/SSE──► Spring Boot API ──► PostgreSQL, MongoDB
                              │
                              ├──► ai-assistant (FastAPI) ──► LLM
                              └──► ai-monitoring (FastAPI + YOLO) ◄── camera/video
```

## Rules

1. The browser talks only to Spring Boot. In development, Vite proxies to it.
2. AI services never access the databases. Spring checks permissions and passes only the data needed.
3. Each direct subpackage of `com.healthvision` is a module. Modules use each other's public
   interfaces or domain events, never each other's repositories. `ModularityTests` enforces this.
4. `shared` is an open module for cross-cutting code. It depends on no business module.

## Module layout

A module is added in the phase that implements it:

```
com.healthvision.<module>/
  api/             controllers, request and response DTOs
  application/     services, mappers
  domain/          entities, rules, events
  infrastructure/  repositories, adapters
```

Spring Modulith treats subpackages as internal. Types other modules need go in the module's root
package or a named interface.

## Modules

| Module | Responsibility |
|---|---|
| identity | Login, users, roles, permissions, tokens |
| patient | Registration, MRN, contacts, insurance, allergies, consent |
| doctor | Profiles, departments, specialties, schedules, leave |
| appointment | Slots, booking, check-in, queue |
| emr | Encounters, vitals, diagnoses, signed notes, timeline |
| prescription | Orders, allergy and interaction checks |
| laboratory | Catalog, orders, samples, results, verification |
| pharmacy | Medicines, batches, stock, dispensing |
| billing | Charges, invoices, payments, refunds, claims |
| ward | Wards, beds, admission, transfer, discharge |
| nursing | Assignments, tasks, medication administration, handover |
| reporting | Dashboards and exports |
| assistant | Summaries, draft notes, FAQ |
| monitoring | Fall, bed-exit and immobility alerts |
| audit, notification | Access trail; in-app and email alerts |

Roles: Admin, Doctor, Nurse, Receptionist, Lab Technician, Pharmacist, Billing Staff, Patient.

## Data design

PostgreSQL is the system of record; its schema is managed only by Flyway. MongoDB holds
`clinical_notes`, `ai_conversations` and `detection_events`.

Conventions: UUID keys, audit columns, optimistic locking, `NUMERIC` for money, UTC timestamps,
no hard deletes of clinical or financial data.

| Area | PostgreSQL entities |
|---|---|
| Identity | users, roles, permissions, user_roles, role_permissions, refresh_tokens |
| Patient | patients, emergency_contacts, insurance_policies, allergies, consents |
| Doctor | departments, doctors, specialties, doctor_specialties, doctor_schedules, doctor_leaves |
| Appointment | appointments, appointment_status_history |
| EMR | encounters, vitals, diagnoses, clinical_note_refs |
| Prescription | prescriptions, prescription_items, drug_interactions |
| Laboratory | lab_tests, lab_orders, lab_order_items, samples, lab_results |
| Pharmacy | medicines, suppliers, medicine_batches, stock_movements, dispensations, dispensation_items |
| Billing | service_catalog, charges, invoices, invoice_lines, payments, refunds, insurance_claims |
| Ward | wards, rooms, beds, admissions, bed_allocations |
| Nursing | nurse_assignments, nursing_tasks, medication_administrations, shift_handovers |
| Monitoring | cameras, monitoring_sessions, monitoring_alerts |
| Shared | audit_logs, notifications |

Key relationships:

- A user is at most one patient or doctor.
- A patient has many appointments, encounters, admissions and invoices.
- An appointment has at most one encounter; an admission has one inpatient encounter.
- An encounter has many vitals, diagnoses, prescriptions and lab orders.
- A medicine has many batches, and a batch has many stock movements.
- A ward has rooms, a room has beds, a bed has allocations, and each allocation belongs to an admission.

Database-enforced rules: no double-booked doctor (exclusion constraint), one active allocation per
bed (partial unique index), no negative stock (check constraint and row locks), no duplicate
payment (unique idempotency key).

## API

Base path `/api/v1`; lists take `page`, `size` and `sort`. Main resources: `auth`, `users`,
`patients`, `departments`, `doctors`, `appointments`, `encounters`, `notes`, `prescriptions`,
`lab`, `pharmacy`, `billing`, `wards`, `beds`, `admissions`, `nursing`, `reports`, `assistant`,
`monitoring`. Service-to-service callbacks live under `/internal/v1`.

Endpoints are specified in each phase and published through OpenAPI once they exist.

## Patient journey

Registration → booking → check-in → triage → consultation → lab and prescription orders →
results → dispensing → billing → admission and monitoring if needed → discharge and follow-up.

```
Appointment: BOOKED → CHECKED_IN → IN_CONSULTATION → COMPLETED  (CANCELLED / NO_SHOW)
Lab item:    ORDERED → COLLECTED → RESULTED → VERIFIED
Bed:         AVAILABLE → OCCUPIED → CLEANING → AVAILABLE        (MAINTENANCE)
Invoice:     DRAFT → ISSUED → PARTIALLY_PAID → PAID             (VOID)
```

## AI safety

The assistant drafts and summarizes; it does not diagnose or prescribe. Fall detection is
rule-based on top of pose estimation and will produce false alarms and misses. Monitoring
requires patient consent and stores no raw video by default.

## Roadmap

| Phase | Deliverable |
|---|---|
| 0 | Skeleton and infrastructure |
| 1 | Authentication and roles |
| 2 | Patients and doctors |
| 3 | Appointments |
| 4 | EMR and prescriptions |
| 5 | Laboratory and pharmacy |
| 6 | Billing |
| 7 | Wards, beds and nursing |
| 8 | Reports |
| 9 | AI assistant |
| 10 | YOLO monitoring |
