import { useQuery } from '@tanstack/react-query'
import { api, type Page } from './api/http'
import type { Option } from './components/FormDialog'

/** Loads a list or page endpoint as select options. */
export function useOptions<T extends { id: string }>(path: string, label: (row: T) => string, enabled = true): Option[] {
  const query = useQuery({
    queryKey: ['options', path],
    queryFn: () => api<T[] | Page<T>>(`${path}${path.includes('?') ? '&' : '?'}size=100`),
    enabled,
  })
  const data = query.data
  const rows = Array.isArray(data) ? data : (data?.content ?? [])
  return rows.map((row) => ({ value: row.id, label: label(row) }))
}
