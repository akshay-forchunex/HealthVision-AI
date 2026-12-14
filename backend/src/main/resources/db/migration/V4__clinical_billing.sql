CREATE TABLE encounters (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    patient_id      uuid        NOT NULL REFERENCES patients (id),
    doctor_id       uuid        NOT NULL REFERENCES doctors (id),
    appointment_id  uuid UNIQUE REFERENCES appointments (id),
    status          varchar(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'CLOSED')),
    chief_complaint varchar(500),
    opened_at       timestamptz NOT NULL DEFAULT now(),
    closed_at       timestamptz
);
CREATE INDEX encounters_patient_idx ON encounters (patient_id, opened_at DESC);

CREATE TABLE vitals (
    id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    encounter_id  uuid        NOT NULL REFERENCES encounters (id),
    temperature_c numeric(4, 1),
    pulse         integer,
    systolic      integer,
    diastolic     integer,
    spo2          integer,
    weight_kg     numeric(5, 1),
    recorded_by   uuid        NOT NULL REFERENCES users (id),
    recorded_at   timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE diagnoses (
    id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    encounter_id uuid         NOT NULL REFERENCES encounters (id),
    icd_code     varchar(10),
    description  varchar(300) NOT NULL
);
CREATE TABLE prescriptions (
    id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    encounter_id uuid        NOT NULL REFERENCES encounters (id),
    patient_id   uuid        NOT NULL REFERENCES patients (id),
    status       varchar(10) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'DISPENSED', 'CANCELLED')),
    created_at   timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE medicines (
    id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name          varchar(150)   NOT NULL UNIQUE,
    unit_price    numeric(10, 2) NOT NULL CHECK (unit_price >= 0),
    reorder_level integer        NOT NULL CHECK (reorder_level >= 0)
);
CREATE TABLE prescription_items (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    prescription_id uuid         NOT NULL REFERENCES prescriptions (id),
    medicine_id     uuid REFERENCES medicines (id),
    medicine_name   varchar(150) NOT NULL,
    dosage          varchar(80)  NOT NULL,
    frequency       varchar(80)  NOT NULL,
    duration_days   integer      NOT NULL CHECK (duration_days > 0),
    quantity        integer      NOT NULL CHECK (quantity > 0)
);
CREATE TABLE medicine_batches (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    medicine_id uuid        NOT NULL REFERENCES medicines (id),
    batch_no    varchar(50) NOT NULL,
    expiry_date date        NOT NULL,
    quantity    integer     NOT NULL CHECK (quantity >= 0),
    UNIQUE (medicine_id, batch_no)
);

CREATE TABLE lab_tests (
    id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name          varchar(120)   NOT NULL UNIQUE,
    unit          varchar(30),
    ref_low       numeric(10, 2),
    ref_high      numeric(10, 2),
    critical_low  numeric(10, 2),
    critical_high numeric(10, 2),
    price         numeric(10, 2) NOT NULL CHECK (price >= 0)
);
CREATE TABLE lab_orders (
    id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    encounter_id uuid        NOT NULL REFERENCES encounters (id),
    patient_id   uuid        NOT NULL REFERENCES patients (id),
    test_id      uuid        NOT NULL REFERENCES lab_tests (id),
    status       varchar(10) NOT NULL DEFAULT 'ORDERED'
        CHECK (status IN ('ORDERED', 'COLLECTED', 'RESULTED', 'VERIFIED')),
    result_value numeric(12, 3),
    result_text  varchar(500),
    flag         varchar(10) CHECK (flag IN ('NORMAL', 'LOW', 'HIGH', 'CRITICAL')),
    ordered_at   timestamptz NOT NULL DEFAULT now(),
    verified_by  uuid REFERENCES users (id),
    verified_at  timestamptz
);

CREATE SEQUENCE invoice_no_seq START 1000;
CREATE TABLE invoices (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    number     varchar(20)    NOT NULL UNIQUE DEFAULT 'INV-' || nextval('invoice_no_seq'),
    patient_id uuid           NOT NULL REFERENCES patients (id),
    status     varchar(15)    NOT NULL DEFAULT 'ISSUED'
        CHECK (status IN ('ISSUED', 'PARTIALLY_PAID', 'PAID', 'VOID')),
    total      numeric(12, 2) NOT NULL CHECK (total >= 0),
    paid       numeric(12, 2) NOT NULL DEFAULT 0 CHECK (paid >= 0 AND paid <= total),
    created_at timestamptz    NOT NULL DEFAULT now()
);
CREATE TABLE charges (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    patient_id  uuid           NOT NULL REFERENCES patients (id),
    source_type varchar(20)    NOT NULL,
    source_id   uuid           NOT NULL,
    description varchar(250)   NOT NULL,
    amount      numeric(12, 2) NOT NULL CHECK (amount >= 0),
    invoice_id  uuid REFERENCES invoices (id),
    created_at  timestamptz    NOT NULL DEFAULT now(),
    UNIQUE (source_type, source_id)
);
CREATE TABLE payments (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    invoice_id      uuid           NOT NULL REFERENCES invoices (id),
    amount          numeric(12, 2) NOT NULL CHECK (amount > 0),
    method          varchar(10)    NOT NULL CHECK (method IN ('CASH', 'CARD', 'UPI', 'INSURANCE')),
    idempotency_key varchar(64)    NOT NULL UNIQUE,
    paid_at         timestamptz    NOT NULL DEFAULT now()
);
