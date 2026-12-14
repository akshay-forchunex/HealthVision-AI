import { Alert, Box, Button, Chip, Paper, Stack, Typography } from '@mui/material'
import { useEffect, useRef, useState } from 'react'
import { api } from '../../shared/api/http'
import { ActionButton } from '../../shared/components/actions'
import { PageHeader } from '../../shared/components/PageHeader'
import { ResourceTable } from '../../shared/components/ResourceTable'
import { dateTime } from '../../shared/format'
import { useAuth } from '../auth/AuthContext'
import { AdmissionSelect } from '../nursing/NursingPage'

type AlertRow = {
  id: string; type: string; confidence: number; status: string; patientName: string; bedLabel: string
  detectedAt: string; acknowledgedBy: string | null
}
type FrameResult = { people: { posture: string; confidence: number }[]; events: { type: string }[] }

/** Sends one frame a second from this device's camera while running. */
function Camera({ admissionId }: { admissionId: string }) {
  const video = useRef<HTMLVideoElement>(null)
  const [running, setRunning] = useState(false)
  const [status, setStatus] = useState('Camera is off.')
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    if (!running) return
    let stopped = false
    let stream: MediaStream | null = null
    let timer: number | undefined
    const canvas = document.createElement('canvas')

    const sendFrame = async () => {
      const source = video.current
      if (!source || stopped) return
      if (source.videoWidth) {
        canvas.width = 640
        canvas.height = Math.round((640 * source.videoHeight) / source.videoWidth)
        canvas.getContext('2d')!.drawImage(source, 0, 0, canvas.width, canvas.height)
        const frame = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, 'image/jpeg', 0.8))
        try {
          if (frame && !stopped) {
            const result = await api<FrameResult>(`/monitoring/admissions/${admissionId}/frames`, 'POST', frame)
            setError(null)
            setStatus(result.people.length
              ? result.people.map((p) => `${p.posture} (${Math.round(p.confidence * 100)}%)`).join(', ')
              : 'No person in view.')
          }
        } catch (failure) {
          setError(failure instanceof Error ? failure.message : 'Analysis failed')
        }
      }
      // Scheduled after the reply, so slow analysis never piles up requests.
      if (!stopped) timer = window.setTimeout(() => void sendFrame(), 1000)
    }

    navigator.mediaDevices
      .getUserMedia({ video: true })
      .then((media) => {
        if (stopped) return media.getTracks().forEach((t) => t.stop())
        stream = media
        video.current!.srcObject = media
        void video.current!.play()
        setStatus('Starting…')
        void sendFrame()
      })
      .catch(() => {
        setError('The camera could not be opened. Allow camera access in the browser.')
        setRunning(false)
      })

    return () => {
      stopped = true
      window.clearTimeout(timer)
      stream?.getTracks().forEach((t) => t.stop())
      setStatus('Camera is off.')
    }
  }, [running, admissionId])

  return (
    <Paper variant="outlined" sx={{ p: 2, mb: 2 }}>
      <Stack spacing={1}>
        <Box component="video" ref={video} muted playsInline sx={{ width: '100%', maxWidth: 480, bgcolor: '#000', borderRadius: 1 }} />
        {error && <Alert severity="warning">{error}</Alert>}
        <Typography variant="body2">{status}</Typography>
        <Box><Button variant="contained" onClick={() => setRunning(!running)}>{running ? 'Stop camera' : 'Start camera'}</Button></Box>
      </Stack>
    </Paper>
  )
}

export function MonitoringPage() {
  const { hasRole } = useAuth()
  const wardStaff = hasRole('NURSE', 'DOCTOR')
  const [admissionId, setAdmissionId] = useState('')

  return (
    <>
      <PageHeader title="Patient monitoring">
        {wardStaff && <AdmissionSelect value={admissionId} onChange={setAdmissionId} />}
      </PageHeader>
      <Alert severity="info" sx={{ mb: 2 }}>
        Demonstration only, not a medical device. It misses events and raises false alarms. Frames are not stored.
      </Alert>
      {admissionId && <Camera key={admissionId} admissionId={admissionId} />}
      <Typography variant="h6" component="h2" sx={{ mb: 1 }}>Alerts</Typography>
      <ResourceTable<AlertRow> path="/monitoring/alerts" refetchMs={3000} columns={[
        { header: 'Detected', render: (a) => dateTime(a.detectedAt) },
        { header: 'Event', render: (a) => <Chip size="small" color={a.status === 'NEW' ? 'error' : 'default'} label={a.type.replace('_', ' ')} /> },
        { header: 'Bed', render: (a) => a.bedLabel },
        { header: 'Patient', render: (a) => a.patientName },
        { header: 'Status', render: (a) => `${a.status}${a.acknowledgedBy ? ` · ${a.acknowledgedBy}` : ''}` },
        { header: '', render: (a) => wardStaff && a.status !== 'RESOLVED' && (
          <>
            {a.status === 'NEW' && <ActionButton label="Acknowledge" onClick={() => api(`/monitoring/alerts/${a.id}/acknowledge`, 'POST')} />}
            <ActionButton label="Resolve" onClick={() => api(`/monitoring/alerts/${a.id}/resolve`, 'POST')} />
          </>
        ) },
      ]} />
    </>
  )
}
