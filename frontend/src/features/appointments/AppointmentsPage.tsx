import { Alert, Button, Chip, Dialog, DialogActions, DialogContent, DialogTitle, MenuItem, Stack, TextField } from '@mui/material'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { api } from '../../shared/api/http'
import { ActionButton, FormButton } from '../../shared/components/actions'
import { PageHeader } from '../../shared/components/PageHeader'
import { PatientPicker } from '../../shared/components/PatientPicker'
import { ResourceTable } from '../../shared/components/ResourceTable'
import { dateTime, today } from '../../shared/format'
import { useOptions } from '../../shared/hooks'
import { useAuth } from '../auth/AuthContext'

type Appointment = {
  id: string; patientName: string; doctorName: string; startsAt: string; status: string; reason: string | null
}

export function AppointmentsPage() {
  const { hasRole } = useAuth()
  const navigate = useNavigate()
  const [date, setDate] = useState('')
  const [booking, setBooking] = useState(false)
  const desk = hasRole('ADMIN', 'RECEPTIONIST')

  return (
    <>
      <PageHeader title="Appointments">
        <TextField size="small" type="date" label="Day" value={date} onChange={(e) => setDate(e.target.value)}
          slotProps={{ inputLabel: { shrink: true } }} />
        {desk && <Button variant="contained" size="small" onClick={() => setBooking(true)}>Book appointment</Button>}
      </PageHeader>
      <ResourceTable<Appointment> path={date ? `/appointments?date=${date}` : '/appointments'} columns={[
        { header: 'When', render: (a) => dateTime(a.startsAt) },
        { header: 'Patient', render: (a) => a.patientName },
        { header: 'Doctor', render: (a) => a.doctorName },
        { header: 'Reason', render: (a) => a.reason },
        { header: 'Status', render: (a) => <Chip size="small" label={a.status} /> },
        { header: '', render: (a) => (
          <Stack direction="row">
            {a.status === 'BOOKED' && hasRole('ADMIN', 'RECEPTIONIST', 'NURSE') && (
              <ActionButton label="Check in" onClick={() => api(`/appointments/${a.id}/check-in`, 'POST')} />
            )}
            {a.status === 'BOOKED' && desk && (
              <>
                <ActionButton label="Cancel" onClick={() => api(`/appointments/${a.id}/cancel`, 'POST')} />
                <ActionButton label="No show" onClick={() => api(`/appointments/${a.id}/no-show`, 'POST')} />
              </>
            )}
            {a.status === 'CHECKED_IN' && hasRole('DOCTOR', 'NURSE') && (
              <FormButton label="Start visit" variant="text" title={`Visit of ${a.patientName}`}
                fields={[{ name: 'chiefComplaint', label: 'Main complaint', type: 'textarea' }]}
                onSubmit={async (values) => {
                  const created = await api<{ id: string }>('/encounters', 'POST', { ...values, appointmentId: a.id })
                  navigate(`/records/${created.id}`)
                }} />
            )}
          </Stack>
        ) },
      ]} />
      {booking && <Booking onClose={() => setBooking(false)} />}
    </>
  )
}

function Booking({ onClose }: { onClose: () => void }) {
  const client = useQueryClient()
  const [patientId, setPatientId] = useState('')
  const [doctorId, setDoctorId] = useState('')
  const [date, setDate] = useState(today())
  const [startsAt, setStartsAt] = useState('')
  const [reason, setReason] = useState('')
  const [error, setError] = useState<string | null>(null)
  const doctors = useOptions<{ id: string; fullName: string; specialty: string }>('/doctors', (d) => `${d.fullName} — ${d.specialty}`)
  const slots = useQuery({
    queryKey: ['slots', doctorId, date],
    queryFn: () => api<{ startsAt: string }[]>(`/doctors/${doctorId}/slots?date=${date}`),
    enabled: Boolean(doctorId && date),
  })

  const book = async () => {
    try {
      await api('/appointments', 'POST', { patientId, doctorId, startsAt, reason: reason || null })
      await client.invalidateQueries()
      onClose()
    } catch (failure) {
      setError(failure instanceof Error ? failure.message : 'Booking failed')
    }
  }

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="sm">
      <DialogTitle>Book appointment</DialogTitle>
      <DialogContent>
        <Stack spacing={2} sx={{ pt: 1 }}>
          {error && <Alert severity="error">{error}</Alert>}
          <PatientPicker onChange={setPatientId} />
          <TextField select label="Doctor" value={doctorId} onChange={(e) => { setDoctorId(e.target.value); setStartsAt('') }}>
            {doctors.map((d) => <MenuItem key={d.value} value={d.value}>{d.label}</MenuItem>)}
          </TextField>
          <TextField type="date" label="Day" value={date} onChange={(e) => { setDate(e.target.value); setStartsAt('') }}
            slotProps={{ inputLabel: { shrink: true } }} />
          <TextField select label="Free time" value={startsAt} onChange={(e) => setStartsAt(e.target.value)}
            disabled={!slots.data?.length}
            helperText={slots.data?.length === 0 ? 'No free times that day. Check the doctor’s shifts.' : undefined}>
            {(slots.data ?? []).map((s) => <MenuItem key={s.startsAt} value={s.startsAt}>{dateTime(s.startsAt)}</MenuItem>)}
          </TextField>
          <TextField label="Reason" value={reason} onChange={(e) => setReason(e.target.value)} />
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>Cancel</Button>
        <Button variant="contained" disabled={!patientId || !startsAt} onClick={() => void book()}>Book</Button>
      </DialogActions>
    </Dialog>
  )
}
