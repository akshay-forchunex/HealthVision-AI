import { Stack, Typography } from '@mui/material'
import type { ReactNode } from 'react'

export function PageHeader({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <Stack direction="row" sx={{ mb: 2, justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 1 }}>
      <Typography variant="h5" component="h1">{title}</Typography>
      <Stack direction="row" spacing={1}>{children}</Stack>
    </Stack>
  )
}
