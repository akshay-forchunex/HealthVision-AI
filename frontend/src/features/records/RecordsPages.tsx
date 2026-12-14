import { Alert, Chip, Paper, Stack, Typography } from '@mui/material'
import { useQuery } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api } from '../../shared/api/http'
import { ActionButton, FormButton } from '../../shared/components/actions'
import { PageHeader } from '../../shared/components/PageHeader'
import { ResourceTable } from '../../shared/components/ResourceTable'
import { dateTime } from '../../shared/format'
import { useOptions } from '../../shared/hooks'
import { useAuth } from '../auth/AuthContext'

type Encounter = {
  id: string; patientName: string; mrn: string; doctorName: string; status: string
  chiefComplaint: string | null; openedAt: string
}
type Detail = {
  encounter: Encounter
  vitals: { id: string; temperatureC?: number; pulse?: number; systolic?: number; diastolic?: number; spo2?: number; weightKg?: number; recordedAt: string }[]
  diagnoses: { id: string; icdCode: string | null; description: string }[]
  prescriptions: { id: string; status: string; items: { id: string; medicineName: string; dosage: string; frequency: string; durationDays: number; quantity: number }[] }[]
  notes: { id: string; author: string; mine: boolean; text: string; createdAt: string; signedAt: string | null; addenda: { author: string; text: string; at: string }[] }[]
}

export function RecordsPage() {
  const { hasRole } = useAuth()
  return (
    <>
      <PageHeader title="Medical records">
        {hasRole('DOCTOR') && (
          <FormButton label="New visit" title="Start a visit without an appointment"
            fields={[
              { name: 'patientId', label: 'Patient', type: 'patient', required: true },
              { name: 'chiefComplaint', label: 'Main complaint', type: 'textarea' },
            ]}
            onSubmit={(values) => api('/encounters', 'POST', values)} />
        )}
      </PageHeader>
      <ResourceTable<Encounter> path="/encounters" columns={[
        { header: 'Opened', render: (e) => dateTime(e.openedAt) },
        { header: 'Patient', render: (e) => `${e.patientName} (${e.mrn})` },
        { header: 'Doctor', render: (e) => e.doctorName },
        { header: 'Complaint', render: (e) => e.chiefComplaint },
        { header: 'Status', render: (e) => <Chip size="small" label={e.status} /> },
        { header: '', render: (e) => <Link to={`/records/${e.id}`}>Open</Link> },
      ]} />
    </>
  )
}

function Section({ title, action, children }: { title: string; action?: ReactNode; children: ReactNode }) {
  return (
    <Paper variant="outlined" sx={{ p: 2 }}>
      <Stack direction="row" sx={{ justifyContent: 'space-between', mb: 1 }}>
        <Typography variant="subtitle1" component="h2" sx={{ fontWeight: 600 }}>{title}</Typography>
        {action}
      </Stack>
      {children}
    </Paper>
  )
}

export function RecordDetailPage() {
  const { id } = useParams()
  const { hasRole } = useAuth()
  const doctor = hasRole('DOCTOR')
  const clinician = hasRole('DOCTOR', 'NURSE')
  const query = useQuery({ queryKey: ['encounter', id], queryFn: () => api<Detail>(`/encounters/${id}`) })
  const medicines = useOptions<{ id: string; name: string; stock: number }>('/pharmacy/medicines', (m) => `${m.name} (stock ${m.stock})`, doctor)
  const tests = useOptions<{ id: string; name: string }>('/lab/tests', (t) => t.name, doctor)

  if (query.error) return <Alert severity="error">{query.error.message}</Alert>
  if (!query.data) return null
  const { encounter, vitals, diagnoses, prescriptions, notes } = query.data
  const open = encounter.status === 'OPEN'
  const base = `/encounters/${id}`

  return (
    <Stack spacing={2}>
      <PageHeader title={`${encounter.patientName} (${encounter.mrn})`}>
        <Chip label={encounter.status} />
        {open && doctor && <ActionButton label="Close visit" onClick={() => api(`${base}/close`, 'POST')} />}
      </PageHeader>
      <Typography color="text.secondary">
        {dateTime(encounter.openedAt)} · {encounter.doctorName} · {encounter.chiefComplaint ?? 'No complaint recorded'}
      </Typography>

      <Section title="Vitals" action={open && clinician && (
        <FormButton label="Record vitals" title="Record vitals"
          fields={[
            { name: 'temperatureC', label: 'Temperature °C', type: 'number' },
            { name: 'pulse', label: 'Pulse', type: 'number' },
            { name: 'systolic', label: 'Systolic BP', type: 'number' },
            { name: 'diastolic', label: 'Diastolic BP', type: 'number' },
            { name: 'spo2', label: 'SpO2 %', type: 'number' },
            { name: 'weightKg', label: 'Weight kg', type: 'number' },
          ]}
          onSubmit={(values) => api(`${base}/vitals`, 'POST', values)} />
      )}>
        {vitals.map((v) => (
          <Typography key={v.id} variant="body2">
            {dateTime(v.recordedAt)}: {[v.temperatureC && `${v.temperatureC} °C`, v.pulse && `pulse ${v.pulse}`,
              v.systolic && `BP ${v.systolic}/${v.diastolic ?? '?'}`, v.spo2 && `SpO2 ${v.spo2}%`, v.weightKg && `${v.weightKg} kg`]
              .filter(Boolean).join(' · ')}
          </Typography>
        ))}
      </Section>

      <Section title="Diagnoses" action={open && doctor && (
        <FormButton label="Add diagnosis" title="Add diagnosis"
          fields={[{ name: 'description', label: 'Diagnosis', required: true }, { name: 'icdCode', label: 'ICD-10 code' }]}
          onSubmit={(values) => api(`${base}/diagnoses`, 'POST', values)} />
      )}>
        {diagnoses.map((d) => <Typography key={d.id} variant="body2">{d.description} {d.icdCode && `(${d.icdCode})`}</Typography>)}
      </Section>

      <Section title="Prescriptions" action={open && doctor && (
        <FormButton label="Prescribe" title="Prescribe a medicine"
          fields={[
            { name: 'medicineId', label: 'From pharmacy stock', type: 'select', options: medicines },
            { name: 'medicineName', label: 'Or medicine not stocked' },
            { name: 'dosage', label: 'Dose (e.g. 500 mg)', required: true },
            { name: 'frequency', label: 'How often', required: true },
            { name: 'durationDays', label: 'Days', type: 'number', required: true },
            { name: 'quantity', label: 'Quantity to dispense', type: 'number', required: true },
            { name: 'overrideAllergy', label: 'Override allergy warning', type: 'checkbox' },
          ]}
          onSubmit={({ overrideAllergy, ...item }) => {
            const stocked = medicines.find((m) => m.value === item.medicineId)?.label.replace(/ \(stock -?\d+\)$/, '')
            return api(`${base}/prescriptions`, 'POST', {
              overrideAllergy,
              items: [{ ...item, medicineName: stocked ?? item.medicineName }],
            })
          }} />
      )}>
        {prescriptions.map((p) => p.items.map((i) => (
          <Typography key={i.id} variant="body2">
            {i.medicineName}: {i.dosage}, {i.frequency}, {i.durationDays} days, qty {i.quantity} — {p.status}
          </Typography>
        )))}
      </Section>

      {open && doctor && (
        <Section title="Laboratory" action={
          <FormButton label="Order test" title="Order a lab test"
            fields={[{ name: 'testId', label: 'Test', type: 'select', options: tests, required: true }]}
            onSubmit={(values) => api('/lab/orders', 'POST', { ...values, encounterId: id })} />
        }>
          <Typography variant="body2" color="text.secondary">Results appear on the Laboratory page.</Typography>
        </Section>
      )}

      <Section title="Clinical notes" action={open && clinician && (
        <FormButton label="Write note" title="Clinical note" fields={[{ name: 'text', label: 'Note', type: 'textarea', required: true }]}
          onSubmit={(values) => api(`${base}/notes`, 'POST', values)} />
      )}>
        {notes.map((n) => (
          <Paper key={n.id} variant="outlined" sx={{ p: 1.5, mb: 1 }}>
            <Typography variant="caption" color="text.secondary">
              {n.author} · {dateTime(n.createdAt)} · {n.signedAt ? 'Signed' : 'Draft'}
            </Typography>
            <Typography sx={{ whiteSpace: 'pre-wrap' }}>{n.text}</Typography>
            {n.addenda.map((a) => (
              <Typography key={a.at} variant="body2" sx={{ mt: 1 }}>Addendum by {a.author}, {dateTime(a.at)}: {a.text}</Typography>
            ))}
            {clinician && !n.signedAt && n.mine && <ActionButton label="Sign" onClick={() => api(`/notes/${n.id}/sign`, 'POST')} />}
            {clinician && n.signedAt && (
              <FormButton label="Add addendum" variant="text" title="Addendum"
                fields={[{ name: 'text', label: 'Text', type: 'textarea', required: true }]}
                onSubmit={(values) => api(`/notes/${n.id}/addenda`, 'POST', values)} />
            )}
          </Paper>
        ))}
      </Section>
    </Stack>
  )
}
