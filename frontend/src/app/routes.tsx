import type { ReactElement } from 'react'
import { AuditPage, DashboardPage } from '../features/admin/AdminPages'
import { AppointmentsPage } from '../features/appointments/AppointmentsPage'
import { AssistantPage } from '../features/assistant/AssistantPage'
import { BillingPage } from '../features/billing/BillingPage'
import { DoctorsPage } from '../features/doctors/DoctorsPage'
import { LabPage } from '../features/lab/LabPage'
import { MonitoringPage } from '../features/monitoring/MonitoringPage'
import { NursingPage } from '../features/nursing/NursingPage'
import { PatientsPage } from '../features/patients/PatientsPage'
import { PharmacyPage } from '../features/pharmacy/PharmacyPage'
import { RecordDetailPage, RecordsPage } from '../features/records/RecordsPages'
import { SystemStatusPage } from '../features/system-status/SystemStatusPage'
import { UsersPage } from '../features/users/UsersPage'
import { WardsPage } from '../features/wards/WardsPage'
import type { Field } from '../shared/components/FormDialog'

export type AppRoute = { path: string; label: string; element: ReactElement; roles?: string[]; hidden?: boolean }

const STAFF = ['ADMIN', 'DOCTOR', 'NURSE', 'RECEPTIONIST', 'LAB_TECHNICIAN', 'PHARMACIST', 'BILLING_STAFF']

/** The menu and the router are both built from this list. The server enforces the same roles. */
export const routes: AppRoute[] = [
  { path: '/dashboard', label: 'Dashboard', element: <DashboardPage />, roles: ['ADMIN'] },
  { path: '/patients', label: 'Patients', element: <PatientsPage />, roles: STAFF },
  { path: '/appointments', label: 'Appointments', element: <AppointmentsPage />, roles: ['ADMIN', 'RECEPTIONIST', 'NURSE', 'DOCTOR', 'PATIENT'] },
  { path: '/records', label: 'Medical records', element: <RecordsPage />, roles: ['DOCTOR', 'NURSE', 'PATIENT'] },
  { path: '/records/:id', label: 'Visit', element: <RecordDetailPage />, roles: ['DOCTOR', 'NURSE', 'PATIENT'], hidden: true },
  { path: '/lab', label: 'Laboratory', element: <LabPage />, roles: ['ADMIN', 'LAB_TECHNICIAN', 'DOCTOR', 'NURSE', 'PATIENT'] },
  { path: '/pharmacy', label: 'Pharmacy', element: <PharmacyPage />, roles: ['ADMIN', 'PHARMACIST'] },
  { path: '/billing', label: 'Billing', element: <BillingPage />, roles: ['ADMIN', 'BILLING_STAFF', 'PATIENT'] },
  { path: '/wards', label: 'Wards and beds', element: <WardsPage />, roles: ['ADMIN', 'DOCTOR', 'NURSE', 'RECEPTIONIST'] },
  { path: '/nursing', label: 'Nursing', element: <NursingPage />, roles: ['NURSE', 'DOCTOR'] },
  { path: '/monitoring', label: 'Monitoring', element: <MonitoringPage />, roles: ['NURSE', 'DOCTOR', 'ADMIN'] },
  { path: '/assistant', label: 'AI assistant', element: <AssistantPage />, roles: ['DOCTOR', 'NURSE'] },
  { path: '/doctors', label: 'Doctors', element: <DoctorsPage />, roles: STAFF },
  { path: '/users', label: 'Users', element: <UsersPage />, roles: ['ADMIN'] },
  { path: '/audit', label: 'Audit log', element: <AuditPage />, roles: ['ADMIN'] },
  { path: '/status', label: 'System status', element: <SystemStatusPage /> },
]

export const PASSWORD_FIELDS: Field[] = [
  { name: 'currentPassword', label: 'Current password', type: 'password', required: true },
  { name: 'newPassword', label: 'New password (12+ characters)', type: 'password', required: true },
]
