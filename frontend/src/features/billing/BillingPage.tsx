import { Button, Chip, Dialog, DialogActions, DialogContent, DialogTitle, Stack, Typography } from '@mui/material'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { api } from '../../shared/api/http'
import { ActionButton, FormButton } from '../../shared/components/actions'
import { PageHeader } from '../../shared/components/PageHeader'
import { ResourceTable } from '../../shared/components/ResourceTable'
import { dateTime, money } from '../../shared/format'
import { options } from '../../shared/options'
import { useAuth } from '../auth/AuthContext'

type Unbilled = { id: string; patientName: string; mrn: string; items: number; amount: number }
type Invoice = { id: string; number: string; patientName: string; status: string; total: number; paid: number; createdAt: string }

/** The key stays the same while a payment is retried, so it can never be taken twice. */
function PayButton({ invoice }: { invoice: Invoice }) {
  const [key, setKey] = useState(() => crypto.randomUUID())
  return (
    <FormButton label="Take payment" variant="text" title={`${invoice.number}: balance ${money(invoice.total - invoice.paid)}`}
      initial={{ amount: (invoice.total - invoice.paid).toFixed(2) }}
      fields={[
        { name: 'amount', label: 'Amount', type: 'number', required: true },
        { name: 'method', label: 'Method', type: 'select', options: options(['CASH', 'CARD', 'UPI', 'INSURANCE']), required: true },
      ]}
      onSubmit={async (values) => {
        await api(`/billing/invoices/${invoice.id}/payments`, 'POST', values, { 'Idempotency-Key': key })
        setKey(crypto.randomUUID())
      }} />
  )
}

export function BillingPage() {
  const { hasRole } = useAuth()
  const cashier = hasRole('ADMIN', 'BILLING_STAFF')
  const [viewing, setViewing] = useState<Invoice | null>(null)

  return (
    <>
      <PageHeader title="Billing" />
      {cashier && (
        <>
          <Typography variant="h6" component="h2" sx={{ mb: 1 }}>Ready to invoice</Typography>
          <ResourceTable<Unbilled> path="/billing/unbilled" columns={[
            { header: 'Patient', render: (u) => `${u.patientName} (${u.mrn})` },
            { header: 'Charges', render: (u) => u.items },
            { header: 'Amount', render: (u) => money(u.amount) },
            { header: '', render: (u) => <ActionButton label="Create invoice" onClick={() => api('/billing/invoices', 'POST', { patientId: u.id })} /> },
          ]} />
        </>
      )}
      <Typography variant="h6" component="h2" sx={{ mt: 3, mb: 1 }}>Invoices</Typography>
      <Typography variant="caption" color="text.secondary">Payments are recorded only; no real money is moved.</Typography>
      <ResourceTable<Invoice> path="/billing/invoices" columns={[
        { header: 'Number', render: (i) => i.number },
        { header: 'Date', render: (i) => dateTime(i.createdAt) },
        { header: 'Patient', render: (i) => i.patientName },
        { header: 'Total', render: (i) => money(i.total) },
        { header: 'Paid', render: (i) => money(i.paid) },
        { header: 'Status', render: (i) => <Chip size="small" color={i.status === 'PAID' ? 'success' : 'default'} label={i.status} /> },
        { header: '', render: (i) => (
          <Stack direction="row">
            <Button size="small" onClick={() => setViewing(i)}>Items</Button>
            {cashier && (i.status === 'ISSUED' || i.status === 'PARTIALLY_PAID') && <PayButton invoice={i} />}
            {cashier && i.status === 'ISSUED' && <ActionButton label="Void" onClick={() => api(`/billing/invoices/${i.id}/void`, 'POST')} />}
          </Stack>
        ) },
      ]} />
      {viewing && <Lines invoice={viewing} onClose={() => setViewing(null)} />}
    </>
  )
}

function Lines({ invoice, onClose }: { invoice: Invoice; onClose: () => void }) {
  const query = useQuery({
    queryKey: ['lines', invoice.id],
    queryFn: () => api<{ id: string; description: string; amount: number }[]>(`/billing/invoices/${invoice.id}/lines`),
  })
  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="sm">
      <DialogTitle>{invoice.number}</DialogTitle>
      <DialogContent>
        {query.data?.map((line) => (
          <Stack key={line.id} direction="row" sx={{ justifyContent: 'space-between' }}>
            <Typography>{line.description}</Typography>
            <Typography>{money(line.amount)}</Typography>
          </Stack>
        ))}
      </DialogContent>
      <DialogActions><Button onClick={onClose}>Close</Button></DialogActions>
    </Dialog>
  )
}
