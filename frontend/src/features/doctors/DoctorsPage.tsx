import { Stack } from '@mui/material'
import { api } from '../../shared/api/http'
import { FormButton } from '../../shared/components/actions'
import { PageHeader } from '../../shared/components/PageHeader'
import { ResourceTable } from '../../shared/components/ResourceTable'
import { money } from '../../shared/format'
import { useOptions } from '../../shared/hooks'
import { useAuth } from '../auth/AuthContext'

type Doctor = { id: string; fullName: string; department: string; specialty: string; consultationFee: number }

const DAYS = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday']

export function DoctorsPage() {
  const { hasRole } = useAuth()
  const admin = hasRole('ADMIN')
  const departments = useOptions<{ id: string; name: string }>('/departments', (d) => d.name, admin)
  const accounts = useOptions<{ id: string; fullName: string }>('/doctors/unprofiled-users', (u) => u.fullName, admin)

  return (
    <>
      <PageHeader title="Doctors">
        {admin && (
          <>
            <FormButton label="New department" variant="outlined" title="New department"
              fields={[{ name: 'name', label: 'Name', required: true }]}
              onSubmit={(values) => api('/departments', 'POST', values)} />
            <FormButton label="Add doctor" title="Add doctor profile (create the DOCTOR user first)"
              fields={[
                { name: 'userId', label: 'Account', type: 'select', options: accounts, required: true },
                { name: 'departmentId', label: 'Department', type: 'select', options: departments, required: true },
                { name: 'specialty', label: 'Specialty', required: true },
                { name: 'licenseNumber', label: 'Licence number', required: true },
                { name: 'consultationFee', label: 'Consultation fee', type: 'number', required: true },
              ]}
              onSubmit={(values) => api('/doctors', 'POST', values)} />
          </>
        )}
      </PageHeader>
      <ResourceTable<Doctor> path="/doctors" columns={[
        { header: 'Name', render: (d) => d.fullName },
        { header: 'Department', render: (d) => d.department },
        { header: 'Specialty', render: (d) => d.specialty },
        { header: 'Fee', render: (d) => money(d.consultationFee) },
        { header: '', render: (d) => admin && (
          <Stack direction="row" spacing={1}>
            <FormButton label="Add shift" variant="text" title={`Weekly shift for ${d.fullName}`}
              fields={[
                { name: 'dayOfWeek', label: 'Day', type: 'select', required: true, options: DAYS.map((label, i) => ({ value: String(i + 1), label })) },
                { name: 'startTime', label: 'From', type: 'time', required: true },
                { name: 'endTime', label: 'To', type: 'time', required: true },
                { name: 'slotMinutes', label: 'Minutes per appointment', type: 'number', required: true },
              ]}
              onSubmit={(values) => api(`/doctors/${d.id}/schedule`, 'POST', values)} />
            <FormButton label="Add leave" variant="text" title={`Leave for ${d.fullName}`}
              fields={[{ name: 'leaveDate', label: 'Date', type: 'date', required: true }]}
              onSubmit={(values) => api(`/doctors/${d.id}/leaves`, 'POST', values)} />
          </Stack>
        ) },
      ]} />
    </>
  )
}
