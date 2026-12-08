import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { qs, request } from '../api/http'
import type { AuditEntry, Page } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { ErrorNotice, Loading } from '../components/Status'
import { formatDateTime } from '../lib/format'

const ENTITIES: { value: string; label: string }[] = [
  { value: '', label: 'Todo' },
  { value: 'inventory', label: 'Stock' },
  { value: 'sale', label: 'Ventas' },
  { value: 'order', label: 'Pedidos' },
  { value: 'product', label: 'Productos' },
  { value: 'sync_event', label: 'Reintentos' },
  { value: 'user', label: 'Usuarios y accesos' },
]

const ACTION_LABEL: Record<string, string> = {
  CREATE: 'Creó', UPDATE: 'Modificó', DEACTIVATE: 'Desactivó', LOGIN: 'Inició sesión', LOGIN_FAILED: 'Intento de acceso fallido',
  STOCK_IN: 'Entrada de stock', STOCK_OUT: 'Salida de stock', STOCK_ADJUSTMENT: 'Ajuste de stock',
  ORDER_CONFIRMED: 'Pedido confirmado', ORDER_REJECTED: 'Pedido rechazado', SYNC_RETRY: 'Reintento manual',
}

export function AuditPage() {
  const { merchantId } = useAuth()
  const [entity, setEntity] = useState('')
  const [page, setPage] = useState(0)
  const logs = useQuery({
    queryKey: ['audit', merchantId, entity, page],
    queryFn: () => request<Page<AuditEntry>>(`/api/audit-logs${qs({ merchantId, entity, page, size: 50 })}`),
  })
  return (
    <>
      <header className="page-head">
        <div>
          <h1 className="page-title">Auditoría</h1>
          <p className="page-sub">Quién hizo qué y cuándo. Cada cambio de stock deja un registro que no se puede editar.</p>
        </div>
        <label className="field" style={{ minWidth: '12rem' }}>
          Mostrar
          <select className="input" value={entity} onChange={(e) => { setEntity(e.target.value); setPage(0) }}>
            {ENTITIES.map((x) => <option key={x.value} value={x.value}>{x.label}</option>)}
          </select>
        </label>
      </header>
      <section className="panel">
        <ErrorNotice error={logs.error} />
        {logs.isLoading && <Loading />}
        {logs.data && (
          <>
            <div className="table-wrap">
              <table className="table">
                <thead><tr><th>Fecha</th><th>Usuario</th><th>Acción</th><th>Detalle</th></tr></thead>
                <tbody>
                  {logs.data.content.map((a) => (
                    <tr key={a.id}>
                      <td className="num" style={{ whiteSpace: 'nowrap' }}>{formatDateTime(a.createdAt)}</td>
                      <td>{a.username}</td>
                      <td>
                        <span className={a.action === 'LOGIN_FAILED' ? 'badge badge-bad' : 'badge'}>{ACTION_LABEL[a.action] ?? a.action}</span>
                      </td>
                      <td className="sku" style={{ fontSize: 'var(--t-s)' }}>{a.details ?? `${a.entity} ${a.entityId ?? ''}`}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            {logs.data.content.length === 0 && <p className="empty">No hay registros para este filtro.</p>}
            {logs.data.totalPages > 1 && (
              <div className="form-actions">
                <button className="btn btn-ghost btn-small" disabled={page === 0} onClick={() => setPage(page - 1)}>Más recientes</button>
                <span className="num" style={{ alignSelf: 'center' }}>Página {page + 1} de {logs.data.totalPages}</span>
                <button className="btn btn-ghost btn-small" disabled={page + 1 >= logs.data.totalPages} onClick={() => setPage(page + 1)}>Más antiguos</button>
              </div>
            )}
          </>
        )}
      </section>
    </>
  )
}
