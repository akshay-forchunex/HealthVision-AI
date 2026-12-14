import {
  Alert, Button, Checkbox, Dialog, DialogActions, DialogContent, DialogTitle, FormControlLabel, MenuItem, Stack, TextField,
} from '@mui/material'
import { useState } from 'react'
import { Controller, useForm } from 'react-hook-form'
import { ApiError } from '../api/http'
import { PatientPicker } from './PatientPicker'

export type Option = { value: string; label: string }

export type Field = {
  name: string
  label: string
  type?: 'text' | 'email' | 'password' | 'number' | 'date' | 'time' | 'datetime-local' | 'textarea' | 'select' | 'multiselect' | 'checkbox' | 'patient'
  options?: Option[]
  required?: boolean
}

type Values = Record<string, unknown>

type Props = {
  title: string
  fields: Field[]
  initial?: Values
  submitLabel?: string
  onClose: () => void
  onSubmit: (values: Values) => Promise<unknown>
}

/** Turns form strings into the JSON the API expects: blanks become null, numbers and instants are converted. */
function toPayload(fields: Field[], values: Values): Values {
  return Object.fromEntries(
    fields.map(({ name, type }) => {
      const value = values[name]
      if (type === 'checkbox') return [name, Boolean(value)]
      if (value === '' || value === undefined) return [name, null]
      if (type === 'number') return [name, Number(value)]
      if (type === 'datetime-local') return [name, new Date(value as string).toISOString()]
      return [name, value]
    }),
  )
}

export function FormDialog({ title, fields, initial, submitLabel = 'Save', onClose, onSubmit }: Props) {
  const [error, setError] = useState<string | null>(null)
  const defaults = Object.fromEntries(
    fields.map((f) => [f.name, initial?.[f.name] ?? (f.type === 'multiselect' ? [] : f.type === 'checkbox' ? false : '')]),
  )
  const form = useForm<Values>({ defaultValues: defaults })

  const submit = form.handleSubmit(async (values) => {
    setError(null)
    try {
      await onSubmit(toPayload(fields, values))
      onClose()
    } catch (failure) {
      if (failure instanceof ApiError) {
        failure.problem.errors?.forEach((e) => form.setError(e.field, { message: e.message }))
      }
      setError(failure instanceof Error ? failure.message : 'Something went wrong')
    }
  })

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="sm">
      <form onSubmit={submit} noValidate>
        <DialogTitle>{title}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ pt: 1 }}>
            {error && <Alert severity="error">{error}</Alert>}
            {fields.map((field) => (
              <Controller
                key={field.name}
                name={field.name}
                control={form.control}
                rules={{
                  validate: (v) =>
                    !field.required || (Array.isArray(v) ? v.length > 0 : v !== '' && v != null) || `${field.label} is required`,
                }}
                render={({ field: input, fieldState }) => {
                  if (field.type === 'checkbox') {
                    return (
                      <FormControlLabel
                        label={field.label}
                        control={<Checkbox checked={Boolean(input.value)} onChange={(e) => input.onChange(e.target.checked)} />}
                      />
                    )
                  }
                  if (field.type === 'patient') {
                    return <PatientPicker label={field.label} onChange={input.onChange} error={fieldState.error?.message} />
                  }
                  const isSelect = field.type === 'select' || field.type === 'multiselect'
                  return (
                    <TextField
                      {...input}
                      label={field.label}
                      required={field.required}
                      select={isSelect}
                      type={isSelect || field.type === 'textarea' ? undefined : (field.type ?? 'text')}
                      multiline={field.type === 'textarea'}
                      minRows={field.type === 'textarea' ? 3 : undefined}
                      error={Boolean(fieldState.error)}
                      helperText={fieldState.error?.message}
                      slotProps={{
                        select: { multiple: field.type === 'multiselect' },
                        inputLabel: field.type && ['date', 'time', 'datetime-local'].includes(field.type) ? { shrink: true } : {},
                      }}
                    >
                      {isSelect && !field.required && field.type === 'select' && <MenuItem value="">None</MenuItem>}
                      {field.options?.map((o) => (
                        <MenuItem key={o.value} value={o.value}>{o.label}</MenuItem>
                      ))}
                    </TextField>
                  )
                }}
              />
            ))}
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={onClose}>Cancel</Button>
          <Button type="submit" variant="contained" disabled={form.formState.isSubmitting}>{submitLabel}</Button>
        </DialogActions>
      </form>
    </Dialog>
  )
}
