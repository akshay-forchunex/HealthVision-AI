import { useEffect, useState } from 'react'
import { fetchHealth, type HealthStatus } from '../../shared/api/health'

const CHECKS = [
  { label: 'Backend process', path: '/actuator/health/liveness' },
  { label: 'Backend and databases', path: '/actuator/health/readiness' },
]

export function SystemStatusPage() {
  const [statuses, setStatuses] = useState<Record<string, HealthStatus>>({})

  useEffect(() => {
    const controller = new AbortController()
    for (const { path } of CHECKS) {
      void fetchHealth(path, controller.signal).then((status) => {
        if (!controller.signal.aborted) setStatuses((previous) => ({ ...previous, [path]: status }))
      })
    }
    return () => controller.abort()
  }, [])

  return (
    <>
      <h1>HealthVision AI</h1>
      <h2>System status</h2>
      <ul>
        {CHECKS.map(({ label, path }) => (
          <li key={path}>
            {label}: <strong>{statuses[path] ?? 'Checking…'}</strong>
          </li>
        ))}
      </ul>
    </>
  )
}
