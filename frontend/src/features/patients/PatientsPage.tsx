import { Button, Chip, Dialog, DialogActions, DialogContent, DialogTitle, Stack, TextField, Typography } from '@mui/material'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { api } from '../../shared/api/http'
import { FormButton } from '../../shared/components/actions'
import type { Field } from '../../shared/components/FormDialog'
import { PageHeader } from '../../shared/components/PageHeader'
import { ResourceTable } from '../../shared/components/ResourceTable'
import { options } from '../../shared/options'
import { useAuth } from '../auth/AuthContext'

type Patient = {
  id: string; mrn: string; firstName: string; lastName: string; dateOfBirth: string; gender: string
  phone: string; monitoringConsent: boolean
}
type Allergy = { id: string; substance: string; severity: string; reaction: string | null }

const FIELDS: Field[] = [
  { name: 'firstName', label: 'First name', required: true },
  { name: 'lastName', label: 'Last name', required: true },
  { name: 'dateOfBirth', label: 'Date of birth', type: 'date', required: true },
  { name: 'gender', label: 'Gender', type: 'select', options: options(['FEMALE', 'MALE', 'OTHER']), required: true },
  { name: 'phone', label: 'Phone', required: true },
  { name: 'email', label: 'Email', type: 'email' },
  { name: 'address', label: 'Address' },
  { name: 'bloodGroup', label: 'Blood group' },
  { name: 'emergencyContactName', label: 'Emergency contact name' },
  { name: 'emergencyContactPhone', label: 'Emergency contact phone' },
  { name: 'insuranceProvider', label: 'Insurance provider' },
  { name: 'insurancePolicyNumber', label: 'Policy number' },
  { name: 'monitoringConsent', label: 'Consents to camera monitoring', type: 'checkbox' },
]

export function PatientsPage() {
  const { hasRole } = useAuth()
  const [search, setSearch] = useState('')
  const [allergiesFor, setAllergiesFor] = useState<Patient | null>(null)
  const registrar = hasRole('ADMIN', 'RECEPTIONIST')

  return (
    <>
      <PageHeader title="Patients">
        <TextField size="small" label="Search name, MRN or phone" value={search} onChange={(e) => setSearch(e.target.value)} />
        {registrar && (
          <FormButton label="Register patient" title="Register patient"
            fields={[...FIELDS, { name: 'allowDuplicate', label: 'Register anyway if a similar patient exists', type: 'checkbox' }]}
            onSubmit={(values) => api('/patients', 'POST', values)} />
        )}
      </PageHeader>
      <ResourceTable<Patient> path={`/patients?q=${encodeURIComponent(search)}`} columns={[
        { header: 'MRN', render: (p) => p.mrn },
        { header: 'Name', render: (p) => `${p.firstName} ${p.lastName}` },
        { header: 'Born', render: (p) => p.dateOfBirth },
        { header: 'Phone', render: (p) => p.phone },
        { header: '', render: (p) => (
          <Stack direction="row" spacing={1}>
            {registrar && (
              <FormButton label="Edit" variant="text" title={`Edit ${p.mrn}`} fields={FIELDS} initial={p}
                onSubmit={(values) => api(`/patients/${p.id}`, 'PUT', { ...values, userId: (p as { userId?: string }).userId })} />
            )}
            <Button size="small" onClick={() => setAllergiesFor(p)}>Allergies</Button>
          </Stack>
        ) },
      ]} />
      {allergiesFor && <Allergies patient={allergiesFor} onClose={() => setAllergiesFor(null)} />}
    </>
  )
}

function Allergies({ patient, onClose }: { patient: Patient; onClose: () => void }) {
  const { hasRole } = useAuth()
  const query = useQuery({
    queryKey: ['allergies', patient.id],
    queryFn: () => api<Allergy[]>(`/patients/${patient.id}/allergies`),
  })
  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="sm">
      <DialogTitle>Allergies of {patient.firstName} {patient.lastName}</DialogTitle>
      <DialogContent>
        <Stack direction="row" spacing={1} sx={{ flexWrap: 'wrap', gap: 1 }}>
          {query.data?.map((a) => <Chip key={a.id} color={a.severity === 'SEVERE' ? 'error' : 'default'} label={`${a.substance} (${a.severity})`} />)}
          {query.data?.length === 0 && <Typography color="text.secondary">None recorded.</Typography>}
        </Stack>
      </DialogContent>
      <DialogActions>
        {hasRole('ADMIN', 'DOCTOR', 'NURSE') && (
          <FormButton label="Add allergy" title="Add allergy"
            fields={[
              { name: 'substance', label: 'Substance', required: true },
              { name: 'severity', label: 'Severity', type: 'select', options: options(['MILD', 'MODERATE', 'SEVERE']), required: true },
              { name: 'reaction', label: 'Reaction' },
            ]}
            onSubmit={(values) => api(`/patients/${patient.id}/allergies`, 'POST', values)} />
        )}
        <Button onClick={onClose}>Close</Button>
      </DialogActions>
    </Dialog>
  )
}
