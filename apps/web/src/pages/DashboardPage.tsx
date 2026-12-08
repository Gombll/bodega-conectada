import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { qs, request } from '../api/http'
import type { Dashboard, InventoryRow } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { ErrorNotice, Loading } from '../components/Status'
import { formatMoney, formatTime } from '../lib/format'

export function DashboardPage() {
  const { merchantId, hasRole } = useAuth()
  const dash = useQuery({
    queryKey: ['dashboard', merchantId],
    queryFn: () => request<Dashboard>(`/api/dashboard${qs({ merchantId })}`),
    refetchInterval: 5000,
  })
  const low = useQuery({
    queryKey: ['low-stock', merchantId],
    queryFn: () => request<InventoryRow[]>(`/api/alerts/low-stock${qs({ merchantId })}`),
    refetchInterval: 5000,
  })

  const d = dash.data
  const s = d?.sync
  const total = s ? s.pending + s.sent + s.retrying + s.synced + s.failed : 0
  const pct = (n: number) => `${total ? (n / total) * 100 : 0}%`

  return (
    <>
      <header className="page-head">
        <div>
          <h1 className="page-title">Indicadores de hoy</h1>
          <p className="page-sub">
            {merchantId === null ? 'Todos los comercios. ' : ''}Se actualiza cada 5 segundos{d ? ` (último dato: ${formatTime(d.generatedAt)})` : ''}
          </p>
        </div>
      </header>
      <ErrorNotice error={dash.error} />
      {dash.isLoading && <Loading />}
      {d && s && (
        <div className="stack">
          <div className="figures">
            <div className="figure"><span className="figure-value">{formatMoney(d.salesAmountToday)}</span><span className="figure-label">vendido en {d.salesToday} venta(s) presenciales</span></div>
            <div className="figure"><span className="figure-value num">{d.ordersConfirmedToday}</span><span className="figure-label">pedidos de la app confirmados</span></div>
            <div className="figure"><span className="figure-value num">{d.ordersRejectedToday}</span><span className="figure-label">pedidos rechazados por falta de stock</span></div>
            <div className="figure"><span className="figure-value num">{d.totalUnits}</span><span className="figure-label">unidades en {d.activeProducts} productos</span></div>
            <div className="figure"><span className="figure-value num" style={{ color: d.lowStockProducts ? '#8a5d05' : undefined }}>{d.lowStockProducts}</span><span className="figure-label">productos con stock bajo</span></div>
          </div>

          <div className="grid-2">
            <section className="panel">
              <h2 className="panel-title">
                {s.successRatePercent === null ? 'Sin envíos terminados todavía' : `${s.successRatePercent}% de los envíos llegaron a la app`}
              </h2>
              <p className="panel-note">Meta del proyecto: al menos 99 % (RNF08).</p>
              <div className="meter" role="img" aria-label={`${s.synced} sincronizados, ${s.retrying + s.pending + s.sent} en curso, ${s.failed} fallidos`}>
                <span style={{ width: pct(s.synced), background: 'var(--store)' }} />
                <span style={{ width: pct(s.pending + s.sent), background: 'var(--app)' }} />
                <span style={{ width: pct(s.retrying), background: 'var(--pending)' }} />
                <span style={{ width: pct(s.failed), background: 'var(--danger)' }} />
              </div>
              <div className="legend">
                <span><i style={{ background: 'var(--store)' }} />{s.synced} sincronizados</span>
                <span><i style={{ background: 'var(--app)' }} />{s.pending + s.sent} en camino</span>
                <span><i style={{ background: 'var(--pending)' }} />{s.retrying} reintentando</span>
                <span><i style={{ background: 'var(--danger)' }} />{s.failed} fallidos</span>
              </div>
              {(s.failed > 0 || s.retrying > 0) && (
                <p style={{ marginBottom: 0 }}><Link to="/sincronizacion">Revisar envíos pendientes</Link></p>
              )}
            </section>

            <section className="panel">
              <h2 className="panel-title">Por reponer</h2>
              <ErrorNotice error={low.error} />
              {low.data && low.data.length === 0 && <p className="empty">Ningún producto está por debajo de su mínimo.</p>}
              {low.data && low.data.length > 0 && (
                <table className="table">
                  <thead><tr><th>Producto</th><th className="right">Quedan</th><th className="right">Mínimo</th></tr></thead>
                  <tbody>
                    {low.data.map((r) => (
                      <tr key={r.productId}>
                        <td><div style={{ fontWeight: 600 }}>{r.productName}</div><div className="sku">{r.sku}</div></td>
                        <td className="right num" style={{ fontWeight: 800, color: r.quantity === 0 ? 'var(--danger)' : '#8a5d05' }}>{r.quantity}</td>
                        <td className="right num">{r.lowStockThreshold}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
              {hasRole('ADMIN_COMERCIO', 'ADMIN_GENERAL') && low.data && low.data.length > 0 && (
                <p style={{ marginBottom: 0 }}><Link to="/inventario">Registrar una entrada de mercadería</Link></p>
              )}
            </section>
          </div>
        </div>
      )}
    </>
  )
}
