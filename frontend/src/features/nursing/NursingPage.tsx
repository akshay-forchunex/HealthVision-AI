import { MenuItem, Paper, Stack, TextField, Typography } from '@mui/material'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { api } from '../../shared/api/http'
import { ActionButton, FormButton } from '../../shared/components/actions'
import { PageHeader } from '../../shared/components/PageHeader'
import { dateTime } from '../../shared/format'
import { useAuth } from '../auth/AuthContext'

export type Admission = { id: string; patientName: string; bedLabel: string; status: string }

type Chart = {
  tasks: { id: string; title: string; dueAt: string; doneAt: string | null; doneBy: string | null }[]
  medications: { id: string; medicineName: string; dosage: string; frequency: string }[]
  administrations: { id: string; medicineName: string; dosage: string; givenBy: string; givenAt: string; note: string | null }[]
  notes: { id: string; author: string; text: string; createdAt: string }[]
}

export function AdmissionSelect({ value, onChange }: { value: string; onChange: (id: string) => void }) {
  const query = useQuery({ queryKey: ['/admissions'], queryFn: () => api<Admission[]>('/admissions') })
  return (
    <TextField select size="small" label="Admitted patient" value={value} onChange={(e) => onChange(e.target.value)} sx={{ minWidth: 300 }}>
      {(query.data ?? []).filter((a) => a.status === 'ADMITTED').map((a) => (
        <MenuItem key={a.id} value={a.id}>{a.bedLabel} — {a.patientName}</MenuItem>
      ))}
    </TextField>
  )
}

export function NursingPage() {
  const { hasRole } = useAuth()
  const nurse = hasRole('NURSE')
  const [id, setId] = useState('')
  const base = `/nursing/admissions/${id}`
  const chart = useQuery({ queryKey: ['chart', id], queryFn: () => api<Chart>(`${base}/chart`), enabled: Boolean(id) })

  return (
    <>
      <PageHeader title="Nursing"><AdmissionSelect value={id} onChange={setId} /></PageHeader>
      {chart.data && (
        <Stack spacing={2}>
          <Paper variant="outlined" sx={{ p: 2 }}>
            <Typography variant="h6" component="h2">Tasks</Typography>
            {chart.data.tasks.map((t) => (
              <Stack key={t.id} direction="row" spacing={2} sx={{ alignItems: 'center' }}>
                <Typography variant="body2">{dateTime(t.dueAt)} — {t.title}{t.doneAt && ` (done by ${t.doneBy})`}</Typography>
                {!t.doneAt && nurse && <ActionButton label="Done" onClick={() => api(`/nursing/tasks/${t.id}/complete`, 'POST')} />}
              </Stack>
            ))}
            <FormButton label="Add task" title="Nursing task"
              fields={[{ name: 'title', label: 'Task', required: true }, { name: 'dueAt', label: 'Due', type: 'datetime-local', required: true }]}
              onSubmit={(values) => api(`${base}/tasks`, 'POST', values)} />
          </Paper>
          <Paper variant="outlined" sx={{ p: 2 }}>
            <Typography variant="h6" component="h2">Medication</Typography>
            {chart.data.administrations.map((m) => (
              <Typography key={m.id} variant="body2">{dateTime(m.givenAt)} — {m.medicineName} {m.dosage}, given by {m.givenBy} {m.note}</Typography>
            ))}
            {nurse && (
              <FormButton label="Record dose given" title="Medication given"
                fields={[
                  { name: 'prescriptionItemId', label: 'Prescribed medicine', type: 'select', required: true,
                    options: chart.data.medications.map((m) => ({ value: m.id, label: `${m.medicineName} ${m.dosage}, ${m.frequency}` })) },
                  { name: 'note', label: 'Note' },
                ]}
                onSubmit={(values) => api(`${base}/medications`, 'POST', values)} />
            )}
          </Paper>
          <Paper variant="outlined" sx={{ p: 2 }}>
            <Typography variant="h6" component="h2">Notes and handover</Typography>
            {chart.data.notes.map((n) => (
              <Typography key={n.id} variant="body2">{dateTime(n.createdAt)} — {n.author}: {n.text}</Typography>
            ))}
            <FormButton label="Add note" title="Nursing note" fields={[{ name: 'text', label: 'Note', type: 'textarea', required: true }]}
              onSubmit={(values) => api(`${base}/notes`, 'POST', values)} />
          </Paper>
        </Stack>
      )}
    </>
  )
}
