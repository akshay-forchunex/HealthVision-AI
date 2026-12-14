CREATE TABLE audit_logs (
    id        uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    at        timestamptz NOT NULL DEFAULT now(),
    actor_id  uuid REFERENCES users (id),
    action    varchar(40) NOT NULL,
    entity    varchar(40) NOT NULL,
    entity_id uuid
);
CREATE INDEX audit_logs_at_idx ON audit_logs (at DESC);

CREATE SEQUENCE patient_mrn_seq START 1000;
CREATE TABLE patients (
    id                      uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    mrn                     varchar(20)  NOT NULL UNIQUE DEFAULT 'HV-' || nextval('patient_mrn_seq'),
    user_id                 uuid UNIQUE REFERENCES users (id),
    first_name              varchar(80)  NOT NULL,
    last_name               varchar(80)  NOT NULL,
    date_of_birth           date         NOT NULL,
    gender                  varchar(10)  NOT NULL CHECK (gender IN ('MALE', 'FEMALE', 'OTHER')),
    phone                   varchar(20)  NOT NULL,
    email                   varchar(254),
    address                 varchar(300),
    blood_group             varchar(5),
    emergency_contact_name  varchar(150),
    emergency_contact_phone varchar(20),
    insurance_provider      varchar(100),
    insurance_policy_number varchar(60),
    monitoring_consent      boolean      NOT NULL DEFAULT false,
    created_at              timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX patients_name_idx ON patients (lower(last_name), lower(first_name));

CREATE TABLE allergies (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    patient_id uuid         NOT NULL REFERENCES patients (id),
    substance  varchar(100) NOT NULL,
    severity   varchar(10)  NOT NULL CHECK (severity IN ('MILD', 'MODERATE', 'SEVERE')),
    reaction   varchar(200)
);
CREATE UNIQUE INDEX allergies_uq ON allergies (patient_id, lower(substance));

CREATE TABLE departments (
    id   uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name varchar(100) NOT NULL UNIQUE
);
CREATE TABLE doctors (
    id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id          uuid           NOT NULL UNIQUE REFERENCES users (id),
    department_id    uuid           NOT NULL REFERENCES departments (id),
    specialty        varchar(100)   NOT NULL,
    license_number   varchar(50)    NOT NULL UNIQUE,
    consultation_fee numeric(10, 2) NOT NULL CHECK (consultation_fee >= 0),
    active           boolean        NOT NULL DEFAULT true
);
CREATE TABLE doctor_schedules (
    id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    doctor_id    uuid     NOT NULL REFERENCES doctors (id),
    day_of_week  smallint NOT NULL CHECK (day_of_week BETWEEN 1 AND 7),
    start_time   time     NOT NULL,
    end_time     time     NOT NULL,
    slot_minutes smallint NOT NULL CHECK (slot_minutes BETWEEN 5 AND 120),
    CHECK (end_time > start_time),
    UNIQUE (doctor_id, day_of_week, start_time)
);
CREATE TABLE doctor_leaves (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    doctor_id  uuid NOT NULL REFERENCES doctors (id),
    leave_date date NOT NULL,
    UNIQUE (doctor_id, leave_date)
);
