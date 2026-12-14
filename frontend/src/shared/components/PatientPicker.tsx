import { Autocomplete, TextField } from '@mui/material'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { api, type Page } from '../api/http'

export type PatientOption = { id: string; mrn: string; firstName: string; lastName: string }

type Props = { label?: string; error?: string; onChange: (patientId: string) => void }

/** Server-side search by name, MRN or phone. */
export function PatientPicker({ label = 'Patient', error, onChange }: Props) {
  const [search, setSearch] = useState('')
  const [selected, setSelected] = useState<PatientOption | null>(null)
  const query = useQuery({
    queryKey: ['patient-picker', search],
    queryFn: () => api<Page<PatientOption>>(`/patients?size=20&q=${encodeURIComponent(search)}`),
  })
  return (
    <Autocomplete
      fullWidth
      options={query.data?.content ?? []}
      value={selected}
      filterOptions={(options) => options}
      getOptionLabel={(p) => `${p.firstName} ${p.lastName} (${p.mrn})`}
      isOptionEqualToValue={(a, b) => a.id === b.id}
      onInputChange={(_, value, reason) => reason === 'input' && setSearch(value)}
      onChange={(_, patient) => {
        setSelected(patient)
        onChange(patient?.id ?? '')
      }}
      renderInput={(params) => <TextField {...params} label={label} error={Boolean(error)} helperText={error} />}
    />
  )
}
