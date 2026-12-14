import {
  Alert, Box, LinearProgress, Paper, Table, TableBody, TableCell, TableContainer, TableHead, TablePagination, TableRow, Typography,
} from '@mui/material'
import { useQuery } from '@tanstack/react-query'
import { useState, type ReactNode } from 'react'
import { api, type Page } from '../api/http'

export type Column<T> = { header: string; render: (row: T) => ReactNode }

type Props<T> = {
  /** API path returning either a page or a plain array. */
  path: string
  columns: Column<T>[]
  refetchMs?: number
}

export function ResourceTable<T extends { id: string }>({ path, columns, refetchMs }: Props<T>) {
  const [page, setPage] = useState(0)
  const separator = path.includes('?') ? '&' : '?'
  const query = useQuery({
    queryKey: [path, page],
    queryFn: () => api<Page<T> | T[]>(`${path}${separator}page=${page}&size=15`),
    refetchInterval: refetchMs,
  })
  const data = query.data
  const rows = Array.isArray(data) ? data : (data?.content ?? [])

  return (
    <Paper variant="outlined">
      {query.isFetching && <LinearProgress />}
      {query.error && <Alert severity="error">{query.error.message}</Alert>}
      <TableContainer>
        <Table size="small">
          <TableHead>
            <TableRow>{columns.map((c) => <TableCell key={c.header}>{c.header}</TableCell>)}</TableRow>
          </TableHead>
          <TableBody>
            {rows.map((row) => (
              <TableRow key={row.id} hover>
                {columns.map((c) => <TableCell key={c.header}>{c.render(row)}</TableCell>)}
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </TableContainer>
      {!query.isPending && rows.length === 0 && (
        <Box sx={{ p: 3 }}><Typography color="text.secondary">Nothing here yet.</Typography></Box>
      )}
      {data && !Array.isArray(data) && data.totalElements > data.size && (
        <TablePagination component="div" count={data.totalElements} page={page} rowsPerPage={data.size}
          rowsPerPageOptions={[data.size]} onPageChange={(_, next) => setPage(next)} />
      )}
    </Paper>
  )
}
