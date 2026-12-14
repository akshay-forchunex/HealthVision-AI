import { Alert, Button, Snackbar } from '@mui/material'
import { useQueryClient } from '@tanstack/react-query'
import { useState, type ReactNode } from 'react'
import { FormDialog, type Field } from './FormDialog'

type FormButtonProps = {
  label: ReactNode
  title: string
  fields: Field[]
  initial?: Record<string, unknown>
  variant?: 'contained' | 'outlined' | 'text'
  onSubmit: (values: Record<string, unknown>) => Promise<unknown>
}

/** A button that opens a form and refreshes all lists after saving. */
export function FormButton({ label, title, fields, initial, variant = 'contained', onSubmit }: FormButtonProps) {
  const [open, setOpen] = useState(false)
  const client = useQueryClient()
  return (
    <>
      <Button size="small" variant={variant} onClick={() => setOpen(true)}>{label}</Button>
      {open && (
        <FormDialog title={title} fields={fields} initial={initial} onClose={() => setOpen(false)}
          onSubmit={async (values) => {
            await onSubmit(values)
            await client.invalidateQueries()
          }} />
      )}
    </>
  )
}

/** A one-click action such as "check in", with error reporting. */
export function ActionButton({ label, onClick }: { label: string; onClick: () => Promise<unknown> }) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const client = useQueryClient()
  return (
    <>
      <Button size="small" disabled={busy}
        onClick={async () => {
          setBusy(true)
          try {
            await onClick()
            await client.invalidateQueries()
          } catch (failure) {
            setError(failure instanceof Error ? failure.message : 'Something went wrong')
          } finally {
            setBusy(false)
          }
        }}>
        {label}
      </Button>
      <Snackbar open={error !== null} autoHideDuration={6000} onClose={() => setError(null)}>
        <Alert severity="error" onClose={() => setError(null)}>{error}</Alert>
      </Snackbar>
    </>
  )
}
