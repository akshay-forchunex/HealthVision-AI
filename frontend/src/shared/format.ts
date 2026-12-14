export const dateTime = (value?: string | null) =>
  value ? new Date(value).toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'short' }) : '—'

export const money = (value?: number | null) =>
  (value ?? 0).toLocaleString(undefined, { minimumFractionDigits: 2, maximumFractionDigits: 2 })

/** Today in the browser's time zone, as yyyy-mm-dd. */
export const today = () => new Date().toLocaleDateString('en-CA')
