import { Chip, Typography } from '@mui/material'
import { api } from '../../shared/api/http'
import { ActionButton, FormButton } from '../../shared/components/actions'
import { PageHeader } from '../../shared/components/PageHeader'
import { ResourceTable } from '../../shared/components/ResourceTable'
import { dateTime, money } from '../../shared/format'
import { useAuth } from '../auth/AuthContext'

type Order = {
  id: string; patientName: string; testName: string; unit: string | null; status: string
  resultValue: number | null; resultText: string | null; flag: string | null; orderedAt: string
}
type Test = { id: string; name: string; unit: string | null; refLow: number | null; refHigh: number | null; price: number }

export function LabPage() {
  const { hasRole } = useAuth()
  const technician = hasRole('LAB_TECHNICIAN')
  const manager = hasRole('LAB_TECHNICIAN', 'ADMIN')

  return (
    <>
      <PageHeader title="Laboratory">
        {manager && (
          <FormButton label="New test" variant="outlined" title="New lab test"
            fields={[
              { name: 'name', label: 'Name', required: true },
              { name: 'unit', label: 'Unit' },
              { name: 'refLow', label: 'Normal from', type: 'number' },
              { name: 'refHigh', label: 'Normal to', type: 'number' },
              { name: 'criticalLow', label: 'Critical below', type: 'number' },
              { name: 'criticalHigh', label: 'Critical above', type: 'number' },
              { name: 'price', label: 'Price', type: 'number', required: true },
            ]}
            onSubmit={(values) => api('/lab/tests', 'POST', values)} />
        )}
      </PageHeader>
      {!hasRole('ADMIN') && (
        <ResourceTable<Order> path="/lab/orders" columns={[
          { header: 'Ordered', render: (o) => dateTime(o.orderedAt) },
          { header: 'Patient', render: (o) => o.patientName },
          { header: 'Test', render: (o) => o.testName },
          { header: 'Result', render: (o) => `${o.resultValue ?? o.resultText ?? '—'} ${o.resultValue != null ? (o.unit ?? '') : ''}` },
          { header: 'Flag', render: (o) => o.flag && <Chip size="small" color={o.flag === 'NORMAL' ? 'success' : o.flag === 'CRITICAL' ? 'error' : 'warning'} label={o.flag} /> },
          { header: 'Status', render: (o) => o.status },
          { header: '', render: (o) => technician && (
            <>
              {o.status === 'ORDERED' && <ActionButton label="Sample collected" onClick={() => api(`/lab/orders/${o.id}/collect`, 'POST')} />}
              {o.status === 'COLLECTED' && (
                <FormButton label="Enter result" variant="text" title={`${o.testName} for ${o.patientName}`}
                  fields={[{ name: 'resultValue', label: `Value ${o.unit ?? ''}`, type: 'number' }, { name: 'resultText', label: 'Or text result' }]}
                  onSubmit={(values) => api(`/lab/orders/${o.id}/result`, 'POST', values)} />
              )}
              {o.status === 'RESULTED' && <ActionButton label="Verify" onClick={() => api(`/lab/orders/${o.id}/verify`, 'POST')} />}
            </>
          ) },
        ]} />
      )}
      {manager && (
        <>
          <Typography variant="h6" component="h2" sx={{ mt: 3, mb: 1 }}>Test catalogue</Typography>
          <ResourceTable<Test> path="/lab/tests" columns={[
            { header: 'Test', render: (t) => t.name },
            { header: 'Normal range', render: (t) => `${t.refLow ?? '—'} to ${t.refHigh ?? '—'} ${t.unit ?? ''}` },
            { header: 'Price', render: (t) => money(t.price) },
          ]} />
        </>
      )}
    </>
  )
}
