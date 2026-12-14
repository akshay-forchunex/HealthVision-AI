import { Alert, Grid, Paper, Typography } from '@mui/material'
import { useQuery } from '@tanstack/react-query'
import { api } from '../../shared/api/http'
import { PageHeader } from '../../shared/components/PageHeader'
import { ResourceTable } from '../../shared/components/ResourceTable'
import { dateTime, money } from '../../shared/format'

type Dashboard = {
  totals: {
    patients: number; appointmentsToday: number; admitted: number; beds: number; occupiedBeds: number
    pendingLab: number; pendingPrescriptions: number; outstanding: number; collected: number; openAlerts: number
  }
  appointmentsByStatus: { label: string; value: number }[]
  revenue: { day: string; amount: number }[]
}

export function DashboardPage() {
  const query = useQuery({ queryKey: ['dashboard'], queryFn: () => api<Dashboard>('/reports/dashboard'), refetchInterval: 30000 })
  if (query.error) return <Alert severity="error">{query.error.message}</Alert>
  if (!query.data) return null
  const { totals, appointmentsByStatus, revenue } = query.data
  const tiles: [string, string | number][] = [
    ['Patients', totals.patients],
    ['Appointments today', totals.appointmentsToday],
    ['Admitted now', totals.admitted],
    ['Beds occupied', `${totals.occupiedBeds} / ${totals.beds}`],
    ['Lab orders pending', totals.pendingLab],
    ['Prescriptions pending', totals.pendingPrescriptions],
    ['Collected, last 30 days', money(totals.collected)],
    ['Outstanding', money(totals.outstanding)],
    ['Open alerts', totals.openAlerts],
  ]
  return (
    <>
      <PageHeader title="Dashboard" />
      <Grid container spacing={2}>
        {tiles.map(([label, value]) => (
          <Grid key={label} size={{ xs: 12, sm: 6, lg: 4 }}>
            <Paper variant="outlined" sx={{ p: 2 }}>
              <Typography variant="body2" color="text.secondary">{label}</Typography>
              <Typography variant="h4" component="p">{value}</Typography>
            </Paper>
          </Grid>
        ))}
      </Grid>
      <Typography variant="h6" component="h2" sx={{ mt: 3 }}>Appointments by status</Typography>
      {appointmentsByStatus.map((row) => <Typography key={row.label}>{row.label.replace('_', ' ')}: {row.value}</Typography>)}
      <Typography variant="h6" component="h2" sx={{ mt: 3 }}>Daily collections</Typography>
      {revenue.length === 0 && <Typography color="text.secondary">No payments yet.</Typography>}
      {revenue.map((row) => <Typography key={row.day}>{row.day}: {money(row.amount)}</Typography>)}
    </>
  )
}

export function AuditPage() {
  return (
    <>
      <PageHeader title="Audit log" />
      <ResourceTable<{ id: string; at: string; actor: string | null; action: string; entity: string; entityId: string | null }>
        path="/audit" columns={[
          { header: 'When', render: (a) => dateTime(a.at) },
          { header: 'Who', render: (a) => a.actor ?? 'System' },
          { header: 'Action', render: (a) => a.action },
          { header: 'Record', render: (a) => `${a.entity} ${a.entityId?.slice(0, 8) ?? ''}` },
        ]} />
    </>
  )
}
