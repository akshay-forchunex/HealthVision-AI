"""Fills a running HealthVision instance with clearly synthetic demo data, through its public API.

Usage (backend must be running):  python scripts/seed-demo-data.py
Run it once. It only adds records, and stops if the demo users already exist.
The password of the demo users is DEMO_USER_PASSWORD in .env (generated on first run).
"""
import datetime as dt
import getpass
import json
import secrets
import sys
import urllib.error
import urllib.request
import uuid
from pathlib import Path

ENV_FILE = Path(__file__).resolve().parent.parent / ".env"
BASE = "http://127.0.0.1:8080/api/v1"


def read_env():
    lines = ENV_FILE.read_text(encoding="utf-8-sig").splitlines()
    return dict(line.split("=", 1) for line in lines if "=" in line and not line.startswith("#"))


def call(path, token=None, body=None, headers=None):
    request = urllib.request.Request(BASE + path, data=None if body is None else json.dumps(body).encode(),
                                     method="GET" if body is None else "POST")
    request.add_header("Content-Type", "application/json")
    if token:
        request.add_header("Authorization", f"Bearer {token}")
    for name, value in (headers or {}).items():
        request.add_header(name, value)
    try:
        with urllib.request.urlopen(request, timeout=60) as response:
            text = response.read()
            return json.loads(text) if text else None
    except urllib.error.HTTPError as error:
        sys.exit(f"{request.method} {path} failed with {error.code}: {error.read().decode()[:300]}")


def rows(path, token):
    result = call(path + ("&" if "?" in path else "?") + "size=100", token)
    return result["content"] if isinstance(result, dict) else result


def find(path, token, **match):
    for row in rows(path, token):
        if all(row.get(key) == value for key, value in match.items()):
            return row
    sys.exit(f"Nothing matching {match} in {path}")


def ensure(path, token, body, key="name"):
    """Creates a catalogue entry unless one with the same name is already there."""
    if not any(row.get(key) == body[key] for row in rows(path, token)):
        call(path, token, body)
    return find(path, token, **{key: body[key]})["id"]


env = read_env()
password = env.get("DEMO_USER_PASSWORD")
if not password:
    password = "Demo-" + secrets.token_urlsafe(12)
    with ENV_FILE.open("a", encoding="utf-8") as file:
        file.write(f"\n# Password of the demo users created by scripts/seed-demo-data.py\nDEMO_USER_PASSWORD={password}\n")


def login(email, secret):
    return call("/auth/login", body={"email": email, "password": secret})["accessToken"]


def admin_login():
    """Uses the password in .env; asks for it if it was changed in the application."""
    email = env["BOOTSTRAP_ADMIN_EMAIL"]
    try:
        return login(email, env["BOOTSTRAP_ADMIN_PASSWORD"])
    except SystemExit:
        if not sys.stdin.isatty():
            raise
        return login(email, getpass.getpass(f"The password in .env did not work. Current password of {email}: "))


admin = admin_login()
if any(user["email"] == "doctor1@demo.local" for user in rows("/users", admin)):
    sys.exit("Demo data is already there; nothing was changed.")

today = dt.date.today()

# ---- staff ----
STAFF = [
    ("doctor1", "Dr. Meera Demo", "DOCTOR"), ("doctor2", "Dr. Kabir Demo", "DOCTOR"),
    ("nurse", "Nisha Demo", "NURSE"), ("reception", "Rahul Demo", "RECEPTIONIST"),
    ("lab", "Latika Demo", "LAB_TECHNICIAN"), ("pharmacy", "Pavan Demo", "PHARMACIST"),
    ("billing", "Bina Demo", "BILLING_STAFF"), ("patient", "Aarav Demo", "PATIENT"),
]
user_ids, tokens = {}, {}
for name, full_name, role in STAFF:
    email = f"{name}@demo.local"
    user_ids[name] = call("/users", admin, {"email": email, "fullName": full_name, "password": password, "roles": [role]})["id"]
    tokens[name] = login(email, password)
nurse, reception, lab, pharmacist, cashier = (tokens[k] for k in ("nurse", "reception", "lab", "pharmacy", "billing"))
print("staff accounts created")

# ---- doctors ----
departments = {name: ensure("/departments", admin, {"name": name}) for name in ("General Medicine", "Cardiology", "Orthopaedics")}
doctors = []
for index, (user, department, specialty, fee) in enumerate(
        [("doctor1", "General Medicine", "Physician", 500), ("doctor2", "Cardiology", "Cardiologist", 800)], 1):
    call("/doctors", admin, {"userId": user_ids[user], "departmentId": departments[department], "specialty": specialty,
                             "licenseNumber": f"DEMO-LIC-{index}", "consultationFee": fee})
    doctor_id = find("/doctors", admin, fullName=STAFF[index - 1][1])["id"]
    for day in range(1, 8):
        call(f"/doctors/{doctor_id}/schedule", admin,
             {"dayOfWeek": day, "startTime": "09:00", "endTime": "20:00", "slotMinutes": 30})
    doctors.append((doctor_id, tokens[user]))
print("departments, doctors and shifts created")

# ---- catalogues ----
medicines = {}
for name, price, reorder, quantity in [
        ("Paracetamol 500 mg", 2, 50, 500), ("Ibuprofen 400 mg", 3, 50, 300), ("Amoxicillin 250 mg", 6, 40, 200),
        ("Atorvastatin 10 mg", 8, 30, 150), ("Metformin 500 mg", 4, 50, 400), ("Cetirizine 10 mg", 2, 30, 20)]:
    medicines[name] = ensure("/pharmacy/medicines", admin, {"name": name, "unitPrice": price, "reorderLevel": reorder})
    call("/pharmacy/batches", admin, {"medicineId": medicines[name], "batchNo": f"DEMO-{len(medicines)}",
                                      "expiryDate": str(today + dt.timedelta(days=120 + 60 * len(medicines))),
                                      "quantity": quantity})
tests = {}
for name, unit, low, high, critical_low, critical_high, price in [
        ("Haemoglobin", "g/dL", 12, 17, 7, 20, 200), ("Fasting glucose", "mg/dL", 70, 100, 50, 300, 150),
        ("Total cholesterol", "mg/dL", 120, 200, None, 320, 350), ("WBC count", "10^3/uL", 4, 11, 2, 30, 180),
        ("Serum creatinine", "mg/dL", 0.6, 1.3, None, 5, 220)]:
    tests[name] = ensure("/lab/tests", admin, {"name": name, "unit": unit, "refLow": low, "refHigh": high,
                                               "criticalLow": critical_low, "criticalHigh": critical_high, "price": price})
wards = {name: ensure("/wards", admin, {"name": name, "dailyRate": rate})
         for name, rate in (("Demo General Ward", 1000), ("Demo ICU", 4000))}
beds = []
for ward, numbers in (("Demo General Ward", range(1, 7)), ("Demo ICU", range(1, 3))):
    for number in numbers:
        call("/beds", admin, {"wardId": wards[ward], "bedNumber": str(number)})
        beds.append(find("/beds", admin, ward=ward, bedNumber=str(number))["id"])
print("medicines, lab tests, wards and beds created")

# ---- patients ----
patients = []
for index, (first, born, gender, blood) in enumerate([
        ("Aarav", "1988-03-14", "MALE", "O+"), ("Diya", "1995-07-02", "FEMALE", "A+"),
        ("Vivaan", "1972-11-23", "MALE", "B+"), ("Anaya", "2001-01-30", "FEMALE", "AB+"),
        ("Ishaan", "1960-05-19", "MALE", "O-"), ("Saanvi", "1983-09-08", "FEMALE", "A-"),
        ("Arjun", "1954-12-11", "MALE", "B-"), ("Myra", "2012-04-26", "FEMALE", "O+"),
        ("Reyansh", "1979-08-17", "MALE", "A+"), ("Kiara", "1991-02-05", "FEMALE", "B+")], 1):
    created = call("/patients", reception, {
        "firstName": first, "lastName": "Demo", "dateOfBirth": born, "gender": gender, "bloodGroup": blood,
        "phone": f"+91 90000000{index:02d}", "email": f"{first.lower()}@example.com", "address": "1 Demo Street",
        "emergencyContactName": "Demo Contact", "emergencyContactPhone": "+91 9000000000",
        "insuranceProvider": "Demo Insurance" if index % 3 == 0 else None,
        "insurancePolicyNumber": f"DEMO-POL-{index}" if index % 3 == 0 else None,
        "monitoringConsent": index in (3, 5, 7),
        "userId": user_ids["patient"] if index == 1 else None})
    patients.append((created["id"], f"{first} Demo"))
for index, substance, severity, reaction in [(1, "penicillin", "SEVERE", "Rash and swelling"),
                                             (4, "sulfa", "MODERATE", "Hives"), (7, "aspirin", "MILD", "Nausea")]:
    call(f"/patients/{patients[index][0]}/allergies", nurse,
         {"substance": substance, "severity": severity, "reaction": reaction})
print("patients and allergies created")

# ---- appointments: today where slots are still free, otherwise the following days ----
reasons = ["Fever and cough", "Chest discomfort", "Follow-up", "Knee pain", "Headache",
           "Blood pressure check", "Diabetes review", "Skin allergy", "Back pain", "Annual check-up"]
for index, (patient_id, _) in enumerate(patients):
    doctor_id = doctors[index % 2][0]
    ahead = 0 if index < 6 else index - 5
    slots = []
    while not slots:
        slots = call(f"/doctors/{doctor_id}/slots?date={today + dt.timedelta(days=ahead)}", reception)
        ahead += 1
    call("/appointments", reception, {"patientId": patient_id, "doctorId": doctor_id,
                                      "startsAt": slots[0]["startsAt"], "reason": reasons[index]})
print("appointments booked")

# ---- visits for the first six patients ----
visits = [
    ("Viral fever", "J06.9", (38.4, 96, 122, 80, 97, 72), "Paracetamol 500 mg", "Haemoglobin", 11.2),
    ("Hypertension", "I10", (36.8, 88, 152, 96, 98, 65), "Atorvastatin 10 mg", "Total cholesterol", 242),
    ("Type 2 diabetes", "E11", (36.7, 78, 130, 84, 98, 81), "Metformin 500 mg", "Fasting glucose", 168),
    ("Knee sprain", "S83.9", (36.6, 74, 118, 76, 99, 58), "Ibuprofen 400 mg", "WBC count", 7.4),
    ("Migraine", "G43.9", (36.9, 82, 126, 82, 99, 70), "Paracetamol 500 mg", "Serum creatinine", 0.9),
    ("Allergic rhinitis", "J30.4", (37.0, 80, 116, 74, 98, 62), "Cetirizine 10 mg", "Haemoglobin", 13.1),
]
for index, (diagnosis, icd, vitals, medicine, test, value) in enumerate(visits):
    patient_id, patient_name = patients[index]
    doctor = doctors[index % 2][1]
    appointment = find("/appointments", reception, patientId=patient_id)
    call(f"/appointments/{appointment['id']}/check-in", reception, {})
    encounter = call("/encounters", nurse, {"appointmentId": appointment["id"], "chiefComplaint": reasons[index]})["id"]
    base = f"/encounters/{encounter}"
    call(f"{base}/vitals", nurse, dict(zip(("temperatureC", "pulse", "systolic", "diastolic", "spo2", "weightKg"), vitals)))
    call(f"{base}/diagnoses", doctor, {"icdCode": icd, "description": diagnosis})
    call(f"{base}/notes", doctor, {"text": f"Synthetic note: {diagnosis}. Advice given, review in one week."})
    note = call(base, doctor)["notes"][0]["id"]
    call(f"/notes/{note}/sign", doctor, {})
    call(f"{base}/prescriptions", doctor, {"items": [{
        "medicineId": medicines[medicine], "medicineName": medicine, "dosage": "1 tablet", "frequency": "twice a day",
        "durationDays": 5, "quantity": 10}]})
    call("/lab/orders", doctor, {"encounterId": encounter, "testId": tests[test]})

    # Lab: four results verified, one collected, one still ordered.
    if index < 5:
        order = find("/lab/orders", lab, patientName=patient_name, testName=test)["id"]
        call(f"/lab/orders/{order}/collect", lab, {})
        if index < 4:
            call(f"/lab/orders/{order}/result", lab, {"resultValue": value})
            call(f"/lab/orders/{order}/verify", lab, {})
    # Pharmacy: four dispensed, two left in the queue.
    if index < 4:
        prescription = find("/pharmacy/queue", pharmacist, patientName=patient_name)["id"]
        call(f"/pharmacy/prescriptions/{prescription}/dispense", pharmacist, {})
    if index < 4:
        call(f"{base}/close", doctor, {})
print("visits, prescriptions and lab orders created")

# ---- admissions and nursing ----
for bed, index, reason in [(0, 2, "Blood sugar monitoring"), (1, 4, "Observation"), (6, 6, "Cardiac monitoring"),
                           (2, 3, "Minor procedure")]:
    patient_id = patients[index][0]
    doctor_id, doctor = doctors[index % 2]
    call("/admissions", admin, {"patientId": patient_id, "doctorId": doctor_id, "bedId": beds[bed], "reason": reason})
    admission = find("/admissions", nurse, patientId=patient_id)["id"]
    chart = f"/nursing/admissions/{admission}"
    for hours, title in ((1, "Record vitals"), (4, "Give evening medicine")):
        due = dt.datetime.now(dt.timezone.utc) + dt.timedelta(hours=hours)
        call(f"{chart}/tasks", nurse, {"title": title, "dueAt": due.isoformat(timespec="seconds")})
    call(f"{chart}/notes", nurse, {"text": "Synthetic handover note: patient comfortable, resting."})
    medications = call(f"{chart}/chart", nurse)["medications"]
    if medications:
        call(f"{chart}/medications", nurse, {"prescriptionItemId": medications[0]["id"], "note": "Taken with water"})
    if index == 3:
        call(f"/admissions/{admission}/discharge", doctor, {"summary": "Synthetic summary: recovered, discharged home."})
print("admissions and nursing records created")

# ---- billing: one paid, one part paid, one unpaid; the rest stay unbilled ----
for index, share in ((0, 1.0), (1, 0.5), (3, 0.0)):
    patient_id = patients[index][0]
    call("/billing/invoices", cashier, {"patientId": patient_id})
    invoice = find("/billing/invoices", cashier, patientId=patient_id)
    if share:
        call(f"/billing/invoices/{invoice['id']}/payments", cashier,
             {"amount": round(invoice["total"] * share, 2), "method": "UPI" if share == 1 else "CASH"},
             {"Idempotency-Key": str(uuid.uuid4())})
print("invoices created")

print("\nDashboard totals:", call("/reports/dashboard", admin)["totals"])
print("\nSign in as <name>@demo.local with DEMO_USER_PASSWORD from .env. Names:",
      ", ".join(name for name, _, _ in STAFF))
