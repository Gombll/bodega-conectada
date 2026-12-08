import type { SyncStatus } from '../api/types'
import { ApiError } from '../api/http'

const SYNC_LABEL: Record<SyncStatus, { text: string; tone: string }> = {
  PENDING: { text: 'En cola', tone: 'badge-wait' },
  SENT: { text: 'Enviado', tone: 'badge-app' },
  RETRYING: { text: 'Reintentando', tone: 'badge-wait' },
  SYNCED: { text: 'Sincronizado', tone: 'badge-ok' },
  FAILED: { text: 'Falló', tone: 'badge-bad' },
}

export function SyncBadge({ status }: { status: SyncStatus }) {
  const s = SYNC_LABEL[status]
  return <span className={`badge ${s.tone}`}>{s.text}</span>
}

export function ErrorNotice({ error }: { error: unknown }) {
  if (!error) return null
  const message = error instanceof Error ? error.message : 'Ocurrió un error inesperado.'
  return (
    <div className="notice notice-bad" role="alert">
      {error instanceof ApiError && error.status === 403 ? 'Su usuario no tiene permiso para ver esto.' : message}
    </div>
  )
}

export function Loading({ label = 'Cargando…' }: { label?: string }) {
  return (
    <div className="empty row" style={{ justifyContent: 'center' }}>
      <span className="spinner" aria-hidden="true" /> {label}
    </div>
  )
}
