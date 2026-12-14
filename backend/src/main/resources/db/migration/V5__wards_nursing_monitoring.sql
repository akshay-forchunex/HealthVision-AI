CREATE TABLE wards (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name       varchar(100)   NOT NULL UNIQUE,
    daily_rate numeric(10, 2) NOT NULL CHECK (daily_rate >= 0)
);
CREATE TABLE beds (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    ward_id    uuid        NOT NULL REFERENCES wards (id),
    bed_number varchar(20) NOT NULL,
    status     varchar(12) NOT NULL DEFAULT 'AVAILABLE'
        CHECK (status IN ('AVAILABLE', 'OCCUPIED', 'CLEANING', 'MAINTENANCE')),
    UNIQUE (ward_id, bed_number)
);
CREATE TABLE admissions (
    id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    patient_id        uuid         NOT NULL REFERENCES patients (id),
    doctor_id         uuid         NOT NULL REFERENCES doctors (id),
    bed_id            uuid         NOT NULL REFERENCES beds (id),
    status            varchar(12)  NOT NULL DEFAULT 'ADMITTED' CHECK (status IN ('ADMITTED', 'DISCHARGED')),
    reason            varchar(500) NOT NULL,
    admitted_at       timestamptz  NOT NULL DEFAULT now(),
    discharged_at     timestamptz,
    discharge_summary varchar(5000)
);
-- One patient per bed and one active admission per patient, even under concurrency.
CREATE UNIQUE INDEX admissions_bed_uq ON admissions (bed_id) WHERE status = 'ADMITTED';
CREATE UNIQUE INDEX admissions_patient_uq ON admissions (patient_id) WHERE status = 'ADMITTED';

CREATE TABLE nursing_tasks (
    id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    admission_id uuid         NOT NULL REFERENCES admissions (id),
    title        varchar(200) NOT NULL,
    due_at       timestamptz  NOT NULL,
    done_at      timestamptz,
    done_by      uuid REFERENCES users (id)
);
CREATE TABLE medication_administrations (
    id                   uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    admission_id         uuid        NOT NULL REFERENCES admissions (id),
    prescription_item_id uuid        NOT NULL REFERENCES prescription_items (id),
    given_by             uuid        NOT NULL REFERENCES users (id),
    given_at             timestamptz NOT NULL DEFAULT now(),
    note                 varchar(300)
);
CREATE TABLE nursing_notes (
    id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    admission_id uuid          NOT NULL REFERENCES admissions (id),
    author_id    uuid          NOT NULL REFERENCES users (id),
    text         varchar(2000) NOT NULL,
    created_at   timestamptz   NOT NULL DEFAULT now()
);

CREATE TABLE monitoring_alerts (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    admission_id    uuid          NOT NULL REFERENCES admissions (id),
    type            varchar(20)   NOT NULL CHECK (type IN ('FALL', 'BED_EXIT', 'IMMOBILITY')),
    confidence      numeric(4, 3) NOT NULL,
    status          varchar(15)   NOT NULL DEFAULT 'NEW' CHECK (status IN ('NEW', 'ACKNOWLEDGED', 'RESOLVED')),
    detected_at     timestamptz   NOT NULL DEFAULT now(),
    acknowledged_by uuid REFERENCES users (id),
    resolved_by     uuid REFERENCES users (id),
    resolved_at     timestamptz
);
-- At most one open alert per admission and type, so a sustained event does not flood the ward.
CREATE UNIQUE INDEX monitoring_alerts_open_uq ON monitoring_alerts (admission_id, type) WHERE status <> 'RESOLVED';
