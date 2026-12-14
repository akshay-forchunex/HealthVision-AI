import { Chip, Stack, Typography } from '@mui/material'
import { api } from '../../shared/api/http'
import { ActionButton, FormButton } from '../../shared/components/actions'
import { PageHeader } from '../../shared/components/PageHeader'
import { ResourceTable } from '../../shared/components/ResourceTable'
import { dateTime } from '../../shared/format'
import { useOptions } from '../../shared/hooks'
import { useAuth } from '../auth/AuthContext'

type Bed = { id: string; ward: string; bedNumber: string; status: string; patientName: string | null }
type Admission = {
  id: string; patientName: string; mrn: string; doctorName: string; bedLabel: string; status: string
  reason: string; admittedAt: string
}

export function WardsPage() {
  const { hasRole } = useAuth()
  const admin = hasRole('ADMIN')
  const admitter = hasRole('ADMIN', 'DOCTOR', 'RECEPTIONIST')
  const wards = useOptions<{ id: string; name: string }>('/wards', (w) => w.name, admin)
  const doctors = useOptions<{ id: string; fullName: string }>('/doctors', (d) => d.fullName, admitter)
  const freeBeds = useOptions<Bed>('/beds', (b) => `${b.ward} / ${b.bedNumber} — ${b.status}`, admitter)
    .filter((b) => b.label.endsWith('AVAILABLE'))
  const bedField = { name: 'bedId', label: 'Free bed', type: 'select' as const, options: freeBeds, required: true }

  return (
    <>
      <PageHeader title="Wards and beds">
        {admin && (
          <>
            <FormButton label="New ward" variant="outlined" title="New ward"
              fields={[{ name: 'name', label: 'Name', required: true }, { name: 'dailyRate', label: 'Rate per day', type: 'number', required: true }]}
              onSubmit={(values) => api('/wards', 'POST', values)} />
            <FormButton label="New bed" variant="outlined" title="New bed"
              fields={[{ name: 'wardId', label: 'Ward', type: 'select', options: wards, required: true }, { name: 'bedNumber', label: 'Bed number', required: true }]}
              onSubmit={(values) => api('/beds', 'POST', values)} />
          </>
        )}
        {admitter && (
          <FormButton label="Admit patient" title="Admit patient"
            fields={[
              { name: 'patientId', label: 'Patient', type: 'patient', required: true },
              { name: 'doctorId', label: 'Doctor', type: 'select', options: doctors, required: true },
              bedField,
              { name: 'reason', label: 'Reason', required: true },
            ]}
            onSubmit={(values) => api('/admissions', 'POST', values)} />
        )}
      </PageHeader>

      <Typography variant="h6" component="h2" sx={{ mb: 1 }}>Admissions</Typography>
      <ResourceTable<Admission> path="/admissions" columns={[
        { header: 'Admitted', render: (a) => dateTime(a.admittedAt) },
        { header: 'Patient', render: (a) => `${a.patientName} (${a.mrn})` },
        { header: 'Bed', render: (a) => a.bedLabel },
        { header: 'Doctor', render: (a) => a.doctorName },
        { header: 'Reason', render: (a) => a.reason },
        { header: 'Status', render: (a) => <Chip size="small" label={a.status} /> },
        { header: '', render: (a) => a.status === 'ADMITTED' && (
          <Stack direction="row">
            {admitter && <FormButton label="Transfer" variant="text" title={`Move ${a.patientName}`} fields={[bedField]}
              onSubmit={(values) => api(`/admissions/${a.id}/transfer`, 'POST', values)} />}
            {hasRole('DOCTOR') && <FormButton label="Discharge" variant="text" title={`Discharge ${a.patientName}`}
              fields={[{ name: 'summary', label: 'Discharge summary', type: 'textarea', required: true }]}
              onSubmit={(values) => api(`/admissions/${a.id}/discharge`, 'POST', values)} />}
          </Stack>
        ) },
      ]} />

      <Typography variant="h6" component="h2" sx={{ mt: 3, mb: 1 }}>Beds</Typography>
      <ResourceTable<Bed> path="/beds" columns={[
        { header: 'Ward', render: (b) => b.ward },
        { header: 'Bed', render: (b) => b.bedNumber },
        { header: 'Status', render: (b) => <Chip size="small" color={b.status === 'AVAILABLE' ? 'success' : 'default'} label={b.status} /> },
        { header: 'Patient', render: (b) => b.patientName },
        { header: '', render: (b) => (b.status === 'CLEANING' || b.status === 'MAINTENANCE') && hasRole('ADMIN', 'NURSE') && (
          <ActionButton label="Mark ready" onClick={() => api(`/beds/${b.id}/ready`, 'POST')} />
        ) },
      ]} />
    </>
  )
}
