import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { qs, request } from '../api/http'
import type { Page, Product, SyncEvent, SyncEventDetail, SyncStatus } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { ErrorNotice, Loading, SyncBadge } from '../components/Status'
import { StockPair } from '../components/StockPair'
import { useToast } from '../components/Toast'
import { ago, formatDateTime } from '../lib/format'
import { useAppCatalog } from '../lib/useCatalog'

const FILTERS: { label: string; status: SyncStatus | null }[] = [
  { label: 'Todos', status: null },
  { label: 'Reintentando', status: 'RETRYING' },
  { label: 'En cola', status: 'PENDING' },
  { label: 'Fallidos', status: 'FAILED' },
  { label: 'Sincronizados', status: 'SYNCED' },
]

const EVENT_LABEL: Record<string, string> = {
  STOCK_CHANGED: 'Cambio de stock',
  PRODUCT_UPSERTED: 'Datos del producto',
}

export function SyncPage() {
  const { merchantId, hasRole } = useAuth()
  const queryClient = useQueryClient()
  const toast = useToast()
  const [filter, setFilter] = useState<SyncStatus | null>(null)
  const [openId, setOpenId] = useState<string | null>(null)

  const events = useQuery({
    queryKey: ['sync-events', merchantId, filter],
    queryFn: () => request<Page<SyncEvent>>(`/api/sync/events${qs({ merchantId, status: filter, size: 50 })}`),
    refetchInterval: 3000,
  })
  const products = useQuery({
    queryKey: ['products', merchantId],
    queryFn: () => request<Page<Product>>(`/api/products${qs({ merchantId, size: 200 })}`),
    enabled: merchantId !== null && hasRole('ADMIN_COMERCIO', 'ADMIN_GENERAL'),
    refetchInterval: 3000,
  })
  const catalog = useAppCatalog(merchantId, 3000)
  const outage = useQuery({
    queryKey: ['outage'],
    queryFn: () => request<{ enabled: boolean }>('/mock/admin/outage', { auth: false }),
    refetchInterval: 5000,
  })

  const retry = useMutation({
    mutationFn: (id: string) => request<SyncEvent>(`/api/sync/retry/${id}`, { method: 'POST' }),
    onSuccess: (e) => {
      toast(`Reintento de ${e.sku} puesto en cola`, 'ok')
      queryClient.invalidateQueries({ queryKey: ['sync-events'] })
    },
    onError: (e) => toast(e instanceof Error ? e.message : 'No se pudo reintentar', 'bad'),
  })
  const toggleOutage = useMutation({
    mutationFn: (enabled: boolean) =>
      request<{ enabled: boolean }>('/mock/admin/outage', { method: 'POST', body: { enabled }, auth: false }),
    onSuccess: (s) => {
      queryClient.setQueryData(['outage'], s)
      toast(s.enabled ? 'La app simulada dejó de aceptar cambios' : 'La app simulada volvió a estar en línea', s.enabled ? 'bad' : 'ok')
    },
  })

  const list = products.data?.content ?? []
  const mismatched = list.filter((p) => {
    const app = catalog.data?.get(`${p.merchantId}:${p.sku}`)
    return !app || (app.available ? app.stock : 0) !== p.stock
  })
  const down = outage.data?.enabled === true

  return (
    <>
      <header className="page-head">
        <div>
          <h1 className="page-title">Sincronización</h1>
          <p className="page-sub">
            Cada cambio de stock viaja de la tienda a la app. Aquí se ve qué llegó, qué está esperando y qué
            falló, y se puede volver a enviar.
          </p>
        </div>
        <div className="row">
          <span className={down ? 'badge badge-bad' : 'badge badge-ok'}>{down ? 'App sin conexión (simulada)' : 'App en línea'}</span>
          <button className={down ? 'btn btn-app' : 'btn btn-ghost'} onClick={() => toggleOutage.mutate(!down)} disabled={toggleOutage.isPending}>
            {down ? 'Reconectar la app' : 'Simular caída de la app'}
          </button>
        </div>
      </header>

      {down && (
        <div className="notice notice-wait" style={{ marginBottom: '1.25rem' }}>
          Mientras la app está caída, las ventas se siguen registrando en la tienda. Los cambios quedan en
          reintento y se envían solos al reconectar; también puede reenviarlos a mano.
        </div>
      )}

      <div className="stack">
        {merchantId !== null && list.length > 0 && (
          <section className="panel">
            <h2 className="panel-title">
              {mismatched.length === 0 ? 'Todo coincide con la app' : `${mismatched.length} producto(s) con diferencias`}
            </h2>
            <p className="panel-note">Verde: stock de la tienda. Azul: lo que ve el cliente en la app.</p>
            <div className="row" style={{ gap: '1rem 1.5rem', alignItems: 'flex-start' }}>
              {(mismatched.length > 0 ? mismatched : list).map((p) => {
                const app = catalog.data?.get(`${p.merchantId}:${p.sku}`)
                return (
                  <div key={p.id} style={{ display: 'flex', flexDirection: 'column', gap: '0.4rem', maxWidth: '15rem' }}>
                    <StockPair store={p.stock} app={app ? (app.available ? app.stock : 0) : null} big={mismatched.length > 0} />
                    <span style={{ fontSize: 'var(--t-s)', fontWeight: 600, lineHeight: 1.25 }}>{p.name}</span>
                  </div>
                )
              })}
            </div>
          </section>
        )}

        <section className="panel">
          <div className="row" style={{ justifyContent: 'space-between', marginBottom: '0.85rem' }}>
            <h2 className="panel-title" style={{ margin: 0 }}>Envíos a la app</h2>
            <div className="segmented" role="group" aria-label="Filtrar por estado">
              {FILTERS.map((f) => (
                <button key={f.label} aria-pressed={filter === f.status} onClick={() => setFilter(f.status)}>{f.label}</button>
              ))}
            </div>
          </div>
          <ErrorNotice error={events.error} />
          {events.isLoading && <Loading />}
          {events.data && (
            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr>
                    <th>Producto</th>
                    <th>Cambio</th>
                    <th>Estado</th>
                    <th className="right">Intentos</th>
                    <th>Creado</th>
                    <th><span className="visually-hidden">Acciones</span></th>
                  </tr>
                </thead>
                <tbody>
                  {events.data.content.map((e) => (
                    <EventRow key={e.id} event={e} open={openId === e.id}
                      onToggle={() => setOpenId(openId === e.id ? null : e.id)}
                      onRetry={() => retry.mutate(e.id)} retrying={retry.isPending && retry.variables === e.id} />
                  ))}
                </tbody>
              </table>
              {events.data.content.length === 0 && (
                <p className="empty">{filter ? 'No hay envíos con este estado.' : 'Todavía no hay cambios para enviar.'}</p>
              )}
            </div>
          )}
        </section>
      </div>
    </>
  )
}

function EventRow({ event, open, onToggle, onRetry, retrying }: {
  event: SyncEvent
  open: boolean
  onToggle: () => void
  onRetry: () => void
  retrying: boolean
}) {
  const detail = useQuery({
    queryKey: ['sync-event', event.id, event.updatedAt],
    queryFn: () => request<SyncEventDetail>(`/api/sync/events/${event.id}`),
    enabled: open,
  })
  return (
    <>
      <tr>
        <td><span style={{ fontWeight: 600 }}>{event.sku}</span></td>
        <td>{EVENT_LABEL[event.eventType] ?? event.eventType}</td>
        <td>
          <SyncBadge status={event.status} />
          {event.lastError && event.status !== 'SYNCED' && (
            <div className="sku" style={{ marginTop: '0.25rem', maxWidth: '28ch' }}>{event.lastError}</div>
          )}
        </td>
        <td className="right num">{event.attempts}</td>
        <td className="num" title={formatDateTime(event.createdAt)}>{ago(event.createdAt)}</td>
        <td className="right">
          <div className="row" style={{ justifyContent: 'flex-end' }}>
            {event.status !== 'SYNCED' && (
              <button className="btn btn-app btn-small" onClick={onRetry} disabled={retrying}>
                {retrying ? 'Enviando…' : 'Reenviar'}
              </button>
            )}
            <button className="btn btn-ghost btn-small" aria-expanded={open} onClick={onToggle}>
              {open ? 'Ocultar' : 'Detalle'}
            </button>
          </div>
        </td>
      </tr>
      {open && (
        <tr>
          <td colSpan={6} style={{ background: 'var(--wall)' }}>
            {detail.isLoading && <Loading />}
            {detail.data && (
              detail.data.errors.length === 0 ? (
                <p style={{ margin: 0 }}>
                  Sin errores. {event.syncedAt ? `Llegó a la app el ${formatDateTime(event.syncedAt)}.` : 'Esperando confirmación de la app.'}
                </p>
              ) : (
                <ol style={{ margin: 0, paddingLeft: '1.25rem' }}>
                  {detail.data.errors.map((err) => (
                    <li key={err.id}>
                      <span className="num">{formatDateTime(err.createdAt)}</span>, intento {err.attempt},{' '}
                      {err.stage === 'DELIVERY' ? 'no se pudo entregar al middleware' : 'la app rechazó el cambio'}: {err.message}
                    </li>
                  ))}
                </ol>
              )
            )}
          </td>
        </tr>
      )}
    </>
  )
}
