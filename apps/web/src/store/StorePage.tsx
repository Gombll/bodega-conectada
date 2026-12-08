import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useMemo, useReducer, useState } from 'react'
import { Link } from 'react-router'
import { qs, request } from '../api/http'
import type { CatalogItem, StoreOrder } from '../api/types'
import { useToast } from '../components/Toast'
import { cartReducer, cartTotal, cartUnits } from '../lib/cart'
import { formatMoney, formatTime } from '../lib/format'

/**
 * "Al Toque": plataforma de delivery FICTICIA que hace de sistema externo (rappi-mock-api).
 * No usa marca ni datos de Rappi. Solo ve el catálogo que le sincroniza el middleware.
 */

// El simulador no conoce los nombres de los comercios; estos son los del seeder demo.
const SHOP_NAMES: Record<number, string> = { 1: 'Bodega San Miguel', 2: 'Minimarket El Sol' }
const shopName = (id: number) => SHOP_NAMES[id] ?? `Comercio ${id}`
const ORDERS_KEY = 'altoque.orders'

const SWATCHES = ['#2F4FD8', '#0F6B4F', '#7A3FC4', '#C2582B', '#1F7A8C', '#9C2F5B']
function swatch(sku: string) {
  let h = 0
  for (const c of sku) h = (h * 31 + c.charCodeAt(0)) >>> 0
  return SWATCHES[h % SWATCHES.length]
}
const initials = (name: string) => name.split(/\s+/).slice(0, 2).map((w) => w[0]).join('').toUpperCase()

function loadOrderIds(): string[] {
  try {
    return JSON.parse(localStorage.getItem(ORDERS_KEY) ?? '[]')
  } catch {
    return []
  }
}

export function StorePage() {
  const toast = useToast()
  const queryClient = useQueryClient()
  const [shop, setShop] = useState<number>(1)
  const [lines, dispatch] = useReducer(cartReducer, [])
  const [orderIds, setOrderIds] = useState<string[]>(loadOrderIds)

  useEffect(() => localStorage.setItem(ORDERS_KEY, JSON.stringify(orderIds.slice(0, 20))), [orderIds])
  useEffect(() => {
    const previous = document.title
    document.title = 'al toque (delivery simulado)'
    return () => { document.title = previous }
  }, [])

  const catalog = useQuery({
    queryKey: ['store-catalog'],
    queryFn: () => request<CatalogItem[]>('/mock/catalog', { auth: false }),
    refetchInterval: 4000,
  })
  const shops = useMemo(() => [...new Set((catalog.data ?? []).map((i) => i.merchantId))].sort(), [catalog.data])
  const items = (catalog.data ?? []).filter((i) => i.merchantId === shop)

  const place = useMutation({
    mutationFn: () => request<StoreOrder>('/mock/orders', {
      method: 'POST',
      auth: false,
      body: { merchantId: shop, items: lines.map((l) => ({ sku: l.key, quantity: l.quantity })) },
    }),
    onSuccess: (o) => {
      setOrderIds((ids) => [o.externalOrderId, ...ids])
      queryClient.setQueryData(['store-order', o.externalOrderId], o)
      if (o.status === 'CONFIRMED') {
        toast(`Pedido confirmado por ${shopName(shop)}`, 'ok')
        dispatch({ type: 'clear' })
      } else if (o.status === 'REJECTED') {
        toast('La tienda no pudo aceptar el pedido. Revise el detalle en “Mis pedidos”.', 'bad')
      } else {
        toast('No hubo conexión con la tienda. Puede reintentar el pedido.', 'bad')
      }
      queryClient.invalidateQueries({ queryKey: ['store-catalog'] })
    },
    onError: (e) => toast(e instanceof Error ? e.message : 'No se pudo enviar el pedido', 'bad'),
  })

  const changeShop = (id: number) => {
    setShop(id)
    dispatch({ type: 'clear' })
  }

  return (
    <div className="store">
      <header className="store-top">
        <span className="store-logo">al toque</span>
        <span style={{ fontSize: 'var(--t-s)', opacity: 0.85 }}>Delivery simulado para el proyecto</span>
        <Link to="/login" style={{ color: '#fff', fontSize: 'var(--t-s)', fontWeight: 600 }}>Soy del comercio</Link>
      </header>

      <div className="store-body">
        <main>
          <div className="store-shop">
            <h1>{shopName(shop)}</h1>
            {shops.length > 1 && (
              <div className="segmented" role="group" aria-label="Elegir tienda">
                {shops.map((id) => (
                  <button key={id} aria-pressed={id === shop} onClick={() => changeShop(id)}>{shopName(id)}</button>
                ))}
              </div>
            )}
          </div>
          {catalog.error && (
            <div className="notice notice-bad">No se pudo cargar el catálogo. ¿Está encendido rappi-mock-api (puerto 8082)?</div>
          )}
          {catalog.isSuccess && items.length === 0 && (
            <p className="empty">Esta tienda aún no publicó productos. Aparecen aquí apenas el comercio los registra.</p>
          )}
          <div className="store-grid">
            {items.map((i) => {
              const inCart = lines.find((l) => l.key === i.sku)?.quantity ?? 0
              return (
                <article key={i.sku} className="product-card" style={i.available ? undefined : { opacity: 0.55 }}>
                  <div className="product-swatch" style={{ background: swatch(i.sku) }} aria-hidden="true">{initials(i.name)}</div>
                  <div className="product-name">{i.name}</div>
                  <div className="product-left">{i.available ? (i.stock <= 5 ? `¡Quedan ${i.stock}!` : 'Disponible') : 'Agotado'}</div>
                  <div className="product-foot">
                    <span className="product-price">{formatMoney(i.price)}</span>
                    <button className="btn btn-app btn-small" disabled={!i.available || inCart >= i.stock}
                      onClick={() => dispatch({ type: 'add', line: { key: i.sku, name: i.name, unitPrice: i.price, max: i.stock } })}
                      aria-label={`Agregar ${i.name}`}>
                      {inCart > 0 ? `Agregar (${inCart})` : 'Agregar'}
                    </button>
                  </div>
                </article>
              )
            })}
          </div>
        </main>

        <aside className="stack">
          <section className="cart" aria-label="Carrito">
            <h2 className="panel-title" style={{ margin: 0 }}>Tu pedido</h2>
            {lines.length === 0 ? (
              <p className="product-left" style={{ margin: 0 }}>Agrega productos para armar tu pedido.</p>
            ) : (
              <ul className="ticket-lines">
                {lines.map((l) => (
                  <li key={l.key} className="ticket-line">
                    <span className="ticket-line-name">{l.name}</span>
                    <span className="ticket-line-sub">{formatMoney(Math.round(l.unitPrice * 100) * l.quantity / 100)}</span>
                    <span className="qty">
                      <button aria-label={`Quitar una unidad de ${l.name}`} onClick={() => dispatch({ type: 'set', key: l.key, quantity: l.quantity - 1 })}>−</button>
                      <output>{l.quantity}</output>
                      <button aria-label={`Agregar una unidad de ${l.name}`} disabled={l.max !== null && l.quantity >= l.max}
                        onClick={() => dispatch({ type: 'set', key: l.key, quantity: l.quantity + 1 })}>+</button>
                    </span>
                  </li>
                ))}
              </ul>
            )}
            <div className="ticket-total">
              <span>{cartUnits(lines)} producto(s)</span>
              <strong style={{ fontSize: 'var(--t-2xl)' }}>{formatMoney(cartTotal(lines))}</strong>
            </div>
            <button className="btn btn-app btn-big" disabled={lines.length === 0 || place.isPending} onClick={() => place.mutate()}>
              {place.isPending ? 'Enviando a la tienda…' : 'Hacer pedido'}
            </button>
          </section>

          {orderIds.length > 0 && (
            <section className="cart" aria-label="Mis pedidos">
              <h2 className="panel-title" style={{ margin: 0 }}>Mis pedidos</h2>
              <ul className="order-list">
                {orderIds.slice(0, 8).map((id) => <OrderItem key={id} id={id} />)}
              </ul>
            </section>
          )}
        </aside>
      </div>
    </div>
  )
}

const ORDER_STATUS: Record<StoreOrder['status'], { text: string; tone: string }> = {
  PENDING: { text: 'Enviando', tone: 'badge-app' },
  CONFIRMED: { text: 'Confirmado', tone: 'badge-ok' },
  REJECTED: { text: 'Rechazado', tone: 'badge-bad' },
  ERROR: { text: 'Sin conexión', tone: 'badge-wait' },
}

function OrderItem({ id }: { id: string }) {
  const queryClient = useQueryClient()
  const order = useQuery({
    queryKey: ['store-order', id],
    queryFn: () => request<StoreOrder>(`/mock/orders/${encodeURIComponent(id)}`, { auth: false }),
    staleTime: 30_000,
  })
  const retry = useMutation({
    mutationFn: () => request<StoreOrder>(`/mock/orders/${encodeURIComponent(id)}/retry${qs({})}`, { method: 'POST', auth: false }),
    onSuccess: (o) => queryClient.setQueryData(['store-order', id], o),
  })
  const o = order.data
  if (!o) return null
  const s = ORDER_STATUS[o.status]
  return (
    <li className="order-item">
      <span>
        <strong>{shopName(o.merchantId)}</strong>
        <br />
        <span className="product-left">{formatTime(o.createdAt)}{o.total != null ? `, ${formatMoney(o.total)}` : ''}</span>
        {o.reason && <><br /><span className="product-left">{o.reason}</span></>}
      </span>
      {o.status === 'ERROR' ? (
        <button className="btn btn-app btn-small" onClick={() => retry.mutate()} disabled={retry.isPending}>Reintentar</button>
      ) : (
        <span className={`badge ${s.tone}`}>{s.text}</span>
      )}
    </li>
  )
}
