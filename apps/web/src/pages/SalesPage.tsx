import { useQuery } from '@tanstack/react-query'
import { useSearchParams } from 'react-router'
import { qs, request } from '../api/http'
import type { Ticket, TicketChannel, TicketsDay } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { ErrorNotice, Loading } from '../components/Status'
import { formatMoney, formatTime } from '../lib/format'

const limaDay = new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Lima' })
const longDay = new Intl.DateTimeFormat('es-PE', { weekday: 'long', day: 'numeric', month: 'long', timeZone: 'UTC' })
const today = () => limaDay.format(new Date())

function shiftDay(day: string, delta: number) {
  const d = new Date(`${day}T00:00:00Z`)
  d.setUTCDate(d.getUTCDate() + delta)
  return d.toISOString().slice(0, 10)
}

const CHANNELS: { label: string; value: TicketChannel | null }[] = [
  { label: 'Todo', value: null },
  { label: 'Mostrador', value: 'STORE' },
  { label: 'App de delivery', value: 'APP' },
]

const channelName = (c: TicketChannel) => (c === 'STORE' ? 'Mostrador' : 'al toque')

function statusBadge(t: Ticket) {
  if (t.status === 'REJECTED') return <span className="badge badge-bad">Rechazado</span>
  if (t.status === 'PENDING') return <span className="badge badge-wait">Procesando</span>
  return null
}

const sentence = (text: string) => (/[.!?]$/.test(text.trim()) ? text.trim() : `${text.trim()}.`)

const itemsSummary = (t: Ticket) =>
  t.lines.map((l) => `${l.quantity} × ${l.productName ?? l.sku}`).join(', ')

export function SalesPage() {
  const { merchantId } = useAuth()
  const [params, setParams] = useSearchParams()
  const day = params.get('dia') ?? today()
  const channel = (params.get('canal') as TicketChannel | null) ?? null
  const selectedId = params.get('ticket')

  const update = (changes: Record<string, string | null>) => {
    const next = new URLSearchParams(params)
    for (const [k, v] of Object.entries(changes)) {
      if (v === null) next.delete(k)
      else next.set(k, v)
    }
    setParams(next, { replace: true })
  }

  const data = useQuery({
    queryKey: ['tickets', merchantId, day, channel],
    queryFn: () => request<TicketsDay>(`/api/tickets${qs({ merchantId, date: day, channel })}`),
    refetchInterval: day === today() ? 5000 : false,
  })

  const tickets = data.data?.tickets ?? []
  const selected = tickets.find((t) => t.id === selectedId) ?? null
  const s = data.data?.summary
  const isToday = day === today()

  return (
    <>
      <header className="page-head">
        <div>
          <h1 className="page-title">Ventas</h1>
          <p className="page-sub">
            Cada venta del mostrador y cada pedido de la app: qué se llevó, cuánto pagó y cómo quedó el stock.
          </p>
        </div>
        <div className="day-picker">
          <button className="btn btn-ghost btn-small" onClick={() => update({ dia: shiftDay(day, -1), ticket: null })} aria-label="Día anterior">‹</button>
          <input className="input" type="date" value={day} max={today()} aria-label="Día"
            onChange={(e) => e.target.value && update({ dia: e.target.value, ticket: null })} />
          <button className="btn btn-ghost btn-small" disabled={isToday} onClick={() => update({ dia: shiftDay(day, 1), ticket: null })} aria-label="Día siguiente">›</button>
        </div>
      </header>

      <ErrorNotice error={data.error} />
      {data.isLoading && <Loading />}

      {s && (
        <div className="figures" style={{ marginBottom: '1.25rem' }}>
          <div className="figure">
            <span className="figure-value" style={{ color: 'var(--store)' }}>{formatMoney(s.storeTotal)}</span>
            <span className="figure-label">en el mostrador, {s.storeTickets} venta(s)</span>
          </div>
          <div className="figure">
            <span className="figure-value" style={{ color: 'var(--app)' }}>{formatMoney(s.appTotal)}</span>
            <span className="figure-label">por la app, {s.appTickets} pedido(s) confirmados</span>
          </div>
          <div className="figure">
            <span className="figure-value num">{s.unitsOut}</span>
            <span className="figure-label">unidades descontadas del stock</span>
          </div>
          <div className="figure">
            <span className="figure-value num" style={{ color: s.rejectedTickets ? 'var(--danger)' : undefined }}>{s.rejectedTickets}</span>
            <span className="figure-label">pedidos rechazados por falta de stock</span>
          </div>
        </div>
      )}

      {data.data && (
        <div className="sales-layout">
          <section className="panel">
            <div className="row" style={{ justifyContent: 'space-between', marginBottom: '0.75rem' }}>
              <h2 className="panel-title" style={{ margin: 0, textTransform: 'capitalize' }}>
                {isToday ? 'Hoy' : longDay.format(new Date(`${day}T00:00:00Z`))}
              </h2>
              <div className="segmented" role="group" aria-label="Filtrar por canal">
                {CHANNELS.map((c) => (
                  <button key={c.label} aria-pressed={channel === c.value}
                    onClick={() => update({ canal: c.value, ticket: null })}>{c.label}</button>
                ))}
              </div>
            </div>

            {tickets.length === 0 ? (
              <p className="empty">
                {channel === 'APP' ? 'No hubo pedidos por la app este día.'
                  : channel === 'STORE' ? 'No hubo ventas en el mostrador este día.'
                    : 'No hubo ventas este día.'}
              </p>
            ) : (
              <ul className="sale-list">
                {tickets.map((t) => (
                  <li key={t.id}>
                    <button className={`sale-row sale-${t.channel.toLowerCase()}${t.status === 'REJECTED' ? ' sale-rejected' : ''}`}
                      aria-pressed={t.id === selectedId} onClick={() => update({ ticket: t.id === selectedId ? null : t.id })}>
                      <span className="sale-time num">{formatTime(t.createdAt)}</span>
                      <span className="sale-main">
                        <span className="sale-channel">{channelName(t.channel)}{t.soldBy ? `, ${t.soldBy}` : ''}</span>
                        <span className="sale-items">{itemsSummary(t)}</span>
                      </span>
                      <span className="sale-end">
                        <strong className="num">{formatMoney(t.total)}</strong>
                        {statusBadge(t)}
                      </span>
                    </button>
                    {t.id === selectedId && <div className="sale-inline"><Receipt ticket={t} /></div>}
                  </li>
                ))}
              </ul>
            )}
          </section>

          <aside className="sale-aside">
            {selected ? <Receipt ticket={selected} /> : (
              <div className="receipt receipt-empty">
                <p>Elija una venta de la lista para ver su ticket: cada producto, la cantidad y cuánto stock quedó.</p>
              </div>
            )}
          </aside>
        </div>
      )}
    </>
  )
}

function Receipt({ ticket: t }: { ticket: Ticket }) {
  const rejected = t.status === 'REJECTED'
  return (
    <article className={`receipt receipt-${t.channel.toLowerCase()}`} aria-label={`${t.channel === 'STORE' ? 'Venta' : 'Pedido'} n.º ${t.sourceId}`}>
      <header className="receipt-head">
        <span className="receipt-channel">{t.channel === 'STORE' ? 'Venta en mostrador' : 'Pedido por al toque'}</span>
        <h3 className="receipt-ref">{t.channel === 'STORE' ? 'Venta' : 'Pedido'} n.º {t.sourceId}</h3>
        <span className="receipt-meta">
          {new Date(t.createdAt).toLocaleString('es-PE', { dateStyle: 'medium', timeStyle: 'short' })}
          {t.soldBy ? `, atendió ${t.soldBy}` : ''}
        </span>
        {t.channel === 'APP' && <span className="receipt-meta receipt-code" title={t.reference}>Código en la app: {t.reference}</span>}
      </header>

      {rejected && (
        <div className="notice notice-bad" style={{ margin: '0 0 0.75rem' }}>
          <span>
            <strong>Pedido rechazado: no se descontó stock ni se cobró.</strong>{' '}
            {sentence(t.rejectReason ?? 'No había stock suficiente')}
          </span>
        </div>
      )}

      <table className="receipt-lines">
        <thead>
          <tr>
            <th>Producto</th>
            <th className="right">Cant.</th>
            <th className="right">Importe</th>
          </tr>
        </thead>
        <tbody>
          {t.lines.map((l, i) => (
            <tr key={i}>
              <td>
                <span className="receipt-name">{l.productName ?? l.sku}</span>
                <span className="receipt-sub">{formatMoney(l.unitPrice)} c/u</span>
                {l.stockBefore !== null && l.stockAfter !== null && (
                  <span className="receipt-stock" title="Stock de la tienda antes y después de esta venta">
                    Stock {l.stockBefore} → <strong>{l.stockAfter}</strong>
                  </span>
                )}
              </td>
              <td className="right num receipt-qty">{rejected ? l.quantity : `−${l.quantity}`}</td>
              <td className="right num">{formatMoney(l.subtotal)}</td>
            </tr>
          ))}
        </tbody>
      </table>

      <footer className={`receipt-total${rejected ? ' receipt-void' : ''}`}>
        <span>{rejected ? `${t.units} unidad(es) solicitadas, no cobrado` : `${t.units} unidad(es) descontadas`}</span>
        <strong className="num">{formatMoney(t.total)}</strong>
      </footer>
    </article>
  )
}
