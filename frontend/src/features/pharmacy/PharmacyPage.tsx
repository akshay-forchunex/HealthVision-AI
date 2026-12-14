import { Chip, Typography } from '@mui/material'
import { api } from '../../shared/api/http'
import { ActionButton, FormButton } from '../../shared/components/actions'
import { PageHeader } from '../../shared/components/PageHeader'
import { ResourceTable } from '../../shared/components/ResourceTable'
import { dateTime, money } from '../../shared/format'
import { useOptions } from '../../shared/hooks'
import { useAuth } from '../auth/AuthContext'

type Medicine = { id: string; name: string; unitPrice: number; stock: number; lowStock: boolean; nextExpiry: string | null }
type Waiting = { id: string; patientName: string; mrn: string; createdAt: string; medicines: string }

export function PharmacyPage() {
  const { hasRole } = useAuth()
  const medicines = useOptions<Medicine>('/pharmacy/medicines', (m) => m.name)

  return (
    <>
      <PageHeader title="Pharmacy">
        <FormButton label="New medicine" variant="outlined" title="New medicine"
          fields={[
            { name: 'name', label: 'Name and strength', required: true },
            { name: 'unitPrice', label: 'Price per unit', type: 'number', required: true },
            { name: 'reorderLevel', label: 'Warn when stock falls to', type: 'number', required: true },
          ]}
          onSubmit={(values) => api('/pharmacy/medicines', 'POST', values)} />
        <FormButton label="Receive stock" title="Receive a batch"
          fields={[
            { name: 'medicineId', label: 'Medicine', type: 'select', options: medicines, required: true },
            { name: 'batchNo', label: 'Batch number', required: true },
            { name: 'expiryDate', label: 'Expiry date', type: 'date', required: true },
            { name: 'quantity', label: 'Quantity', type: 'number', required: true },
          ]}
          onSubmit={(values) => api('/pharmacy/batches', 'POST', values)} />
      </PageHeader>

      <Typography variant="h6" component="h2" sx={{ mb: 1 }}>Waiting to be dispensed</Typography>
      <ResourceTable<Waiting> path="/pharmacy/queue" refetchMs={15000} columns={[
        { header: 'Prescribed', render: (w) => dateTime(w.createdAt) },
        { header: 'Patient', render: (w) => `${w.patientName} (${w.mrn})` },
        { header: 'Medicines', render: (w) => w.medicines },
        { header: '', render: (w) => hasRole('PHARMACIST') && (
          <ActionButton label="Dispense" onClick={() => api(`/pharmacy/prescriptions/${w.id}/dispense`, 'POST')} />
        ) },
      ]} />

      <Typography variant="h6" component="h2" sx={{ mt: 3, mb: 1 }}>Stock</Typography>
      <ResourceTable<Medicine> path="/pharmacy/medicines" columns={[
        { header: 'Medicine', render: (m) => m.name },
        { header: 'Price', render: (m) => money(m.unitPrice) },
        { header: 'In stock', render: (m) => <>{m.stock} {m.lowStock && <Chip size="small" color="warning" label="Low" />}</> },
        { header: 'Next expiry', render: (m) => m.nextExpiry ?? '—' },
      ]} />
    </>
  )
}
