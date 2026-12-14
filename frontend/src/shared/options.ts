import type { Option } from './components/FormDialog'

export const ROLES = ['ADMIN', 'DOCTOR', 'NURSE', 'RECEPTIONIST', 'LAB_TECHNICIAN', 'PHARMACIST', 'BILLING_STAFF', 'PATIENT']

const title = (value: string) => value.charAt(0) + value.slice(1).toLowerCase().replaceAll('_', ' ')

export const options = (values: string[]): Option[] => values.map((value) => ({ value, label: title(value) }))
