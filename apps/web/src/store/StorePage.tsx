import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useMemo, useReducer, useRef, useState } from 'react'
import { Link } from 'react-router'
import { request } from '../api/http'
import type { CatalogItem, StoreOrder } from '../api/types'
import { useToast } from '../components/Toast'
import { cartReducer, cartTotal, cartUnits, type CartLine } from '../lib/cart'
import { formatMoney, formatTime } from '../lib/format'
import './store.css'

/**
 * "al toque": plataforma de delivery FICTICIA que hace el papel de Rappi en el proyecto (rappi-mock-api).
 * Usa las convenciones comunes a las apps de delivery, pero no el nombre, logo ni colores de ninguna marca real.
 * Solo ve el catálogo que le sincroniza el middleware; los pedidos llegan a la bodega por el mismo camino.
 */

// El simulador no conoce los nombres de los comercios; estos son los del seeder demo.
const SHOPS: Record<number, { name: string; kind: string; eta: string }> = {
  1: { name: 'Bodega San Miguel', kind: 'Bodega y abarrotes', eta: '15–25 min' },
  2: { name: 'Minimarket El Sol', kind: 'Minimarket', eta: '20–30 min' },
}
const shopOf = (id: number) => SHOPS[id] ?? { name: `Comercio ${id}`, kind: 'Tienda', eta: '20–30 min' }
const ORDERS_KEY = 'altoque.orders'
const ADDRESS = 'Av. Grau 1050, Piura'

const EMOJI: [RegExp, string][] = [
  [/agua/i, '💧'], [/gaseosa|cola|refresco/i, '🥤'], [/arroz/i, '🍚'], [/leche|yogur/i, '🥛'],
  [/galleta/i, '🍪'], [/pan\b|panet/i, '🍞'], [/huevo/i, '🥚'], [/caf[eé]/i, '☕'], [/chocolate/i, '🍫'],
  [/fideo|tallar|spaghetti/i, '🍝'], [/at[uú]n|pescado/i, '🐟'], [/queso/i, '🧀'], [/cerveza/i, '🍺'],
  [/az[uú]car|caramelo/i, '🍬'], [/aceite/i, '🫒'], [/jab[oó]n|detergente/i, '🧼'], [/papel/i, '🧻'],
]
const TINTS = ['#e3e8fd', '#dff3ea', '#fde9dc', '#f1e4fb', '#dcf0f4', '#fbe3ea']
function tint(sku: string) {
  let h = 0
  for (const c of sku) h = (h * 31 + c.charCodeAt(0)) >>> 0
  return TINTS[h % TINTS.length]
}
const initials = (name: string) => name.split(/\s+/).slice(0, 2).map((w) => w[0]).join('').toUpperCase()
const emojiFor = (name: string) => EMOJI.find(([re]) => re.test(name))?.[1] ?? null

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
  const [search, setSearch] = useState('')
  const [lines, dispatch] = useReducer(cartReducer, [])
  const [orderIds, setOrderIds] = useState<string[]>(loadOrderIds)
  const cartRef = useRef<HTMLElement>(null)
  const [cartVisible, setCartVisible] = useState(false)

  // La barra flotante del carrito solo tiene sentido mientras el carrito no está a la vista.
  useEffect(() => {
    const el = cartRef.current
    if (!el || typeof IntersectionObserver === 'undefined') return
    const io = new IntersectionObserver(([entry]) => setCartVisible(entry.isIntersecting), { threshold: 0.15 })
    io.observe(el)
    return () => io.disconnect()
  }, [])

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
  const all = (catalog.data ?? []).filter((i) => i.merchantId === shop)
  const term = search.trim().toLowerCase()
  const items = term ? all.filter((i) => i.name.toLowerCase().includes(term) || i.sku.toLowerCase().includes(term)) : all
  const units = cartUnits(lines)
  const total = cartTotal(lines)
  const info = shopOf(shop)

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
        toast(`Pedido confirmado por ${info.name}`, 'ok')
        dispatch({ type: 'clear' })
      } else if (o.status === 'REJECTED') {
        toast('La tienda no pudo aceptar el pedido. Revise el detalle en el seguimiento.', 'bad')
      } else {
        toast('No hubo conexión con la tienda. Puede reintentar el pedido.', 'bad')
      }
      queryClient.invalidateQueries({ queryKey: ['store-catalog'] })
    },
    onError: (e) => toast(e instanceof Error ? e.message : 'No se pudo enviar el pedido', 'bad'),
  })

  const changeShop = (id: number) => {
    if (id === shop) return
    setShop(id)
    setSearch('')
    dispatch({ type: 'clear' })
  }

  const inCart = (sku: string) => lines.find((l) => l.key === sku)?.quantity ?? 0

  return (
    <div className="at">
      <div className="at-context">
        <span>
          <strong>Simulación académica.</strong> "al toque" hace el papel de Rappi: lo que ve aquí es el stock que la
          bodega le sincroniza, y cada pedido llega a la bodega por el middleware.
        </span>
        <Link to="/login">Soy del comercio</Link>
      </div>

      <header className="at-top">
        <span className="at-logo">al toque</span>
        <span className="at-address" title="Dirección de entrega (simulada)">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 21s-7-6.2-7-11.5a7 7 0 0 1 14 0C19 14.8 12 21 12 21zm0-9a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5z" /></svg>
          <span><small>Entregar en</small>{ADDRESS}</span>
        </span>
        <label className="at-search">
          <span className="visually-hidden">Buscar productos</span>
          <input type="search" value={search} onChange={(e) => setSearch(e.target.value)}
            placeholder={`Buscar en ${info.name}`} />
        </label>
        <button className="at-cart-btn" onClick={() => cartRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' })}
          aria-label={`Ver mi pedido, ${units} producto(s)`}>
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 8h14l-1.2 11.1a1 1 0 0 1-1 .9H7.2a1 1 0 0 1-1-.9L5 8zm4 2V7a3 3 0 0 1 6 0v3" /></svg>
          {units > 0 && <span className="at-cart-count">{units}</span>}
        </button>
      </header>

      <div className="at-body">
        <main>
          {shops.length > 1 && (
            <section aria-label="Tiendas cerca de ti" className="at-shops">
              <h2 className="at-h2">Tiendas cerca de ti</h2>
              <div className="at-shop-row">
                {shops.map((id) => {
                  const s = shopOf(id)
                  return (
                    <button key={id} className="at-shop-card" aria-pressed={id === shop} onClick={() => changeShop(id)}>
                      <span className="at-shop-avatar" aria-hidden="true">{initials(s.name)}</span>
                      <span className="at-shop-text">
                        <strong>{s.name}</strong>
                        <span>{s.eta}, envío gratis</span>
                      </span>
                    </button>
                  )
                })}
              </div>
            </section>
          )}

          <section className="at-hero" aria-label={info.name}>
            <div className="at-hero-avatar" aria-hidden="true">{initials(info.name)}</div>
            <div>
              <h1>{info.name}</h1>
              <p className="at-hero-kind">{info.kind}</p>
              <ul className="at-facts">
                <li><span className="at-open">Abierto</span></li>
                <li>Llega en {info.eta}</li>
                <li>Envío gratis</li>
                <li>Pago contra entrega</li>
              </ul>
            </div>
          </section>

          {catalog.error && (
            <div className="notice notice-bad">No se pudo cargar el catálogo. ¿Está encendido rappi-mock-api (puerto 8082)?</div>
          )}
          {catalog.isSuccess && all.length === 0 && (
            <p className="empty">Esta tienda aún no publicó productos. Aparecen aquí apenas el comercio los registra.</p>
          )}
          {catalog.isSuccess && all.length > 0 && items.length === 0 && (
            <p className="empty">Ningún producto coincide con "{search}".</p>
          )}

          {items.length > 0 && <h2 className="at-h2">{term ? `Resultados para "${search}"` : 'Productos'}</h2>}
          <div className="at-grid">
            {items.map((i) => {
              const qty = inCart(i.sku)
              const emoji = emojiFor(i.name)
              const add = () => dispatch({ type: 'add', line: { key: i.sku, name: i.name, unitPrice: i.price, max: i.stock } })
              return (
                <article key={i.sku} className={`at-product${i.available ? '' : ' at-soldout'}`}>
                  <div className="at-product-img" style={{ background: tint(i.sku) }}>
                    <span className={emoji ? 'at-emoji' : 'at-initials'} aria-hidden="true">{emoji ?? initials(i.name)}</span>
                    {!i.available ? (
                      <span className="at-tag at-tag-out">Agotado</span>
                    ) : i.stock <= 5 ? (
                      <span className="at-tag">¡Quedan {i.stock}!</span>
                    ) : null}
                    {i.available && (qty === 0 ? (
                      <button className="at-add" onClick={add} aria-label={`Agregar ${i.name}`}><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 5v14M5 12h14" /></svg></button>
                    ) : (
                      <span className="at-stepper">
                        <button onClick={() => dispatch({ type: 'set', key: i.sku, quantity: qty - 1 })}
                          aria-label={`Quitar una unidad de ${i.name}`}><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 12h14" /></svg></button>
                        <output aria-live="polite">{qty}</output>
                        <button onClick={add} disabled={qty >= i.stock} aria-label={`Agregar ${i.name}`}><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 5v14M5 12h14" /></svg></button>
                      </span>
                    ))}
                  </div>
                  <span className="at-price">{formatMoney(i.price)}</span>
                  <span className="at-name">{i.name}</span>
                </article>
              )
            })}
          </div>
        </main>

        <aside className="at-side">
          <section className="at-panel" aria-label="Carrito" ref={cartRef}>
            <h2 className="at-h2" style={{ margin: 0 }}>Tu pedido</h2>
            <p className="at-muted">{info.name}</p>
            {lines.length === 0 ? (
              <p className="at-empty-cart">Toca <strong>+</strong> en un producto para agregarlo.</p>
            ) : (
              <ul className="at-lines">
                {lines.map((l) => <CartRow key={l.key} line={l} dispatch={dispatch} />)}
              </ul>
            )}
            <dl className="at-sum">
              <div><dt>Productos ({units})</dt><dd>{formatMoney(total)}</dd></div>
              <div><dt>Envío</dt><dd className="at-free">Gratis</dd></div>
              <div className="at-sum-total"><dt>Total</dt><dd>{formatMoney(total)}</dd></div>
            </dl>
            <button className="at-checkout" disabled={lines.length === 0 || place.isPending} onClick={() => place.mutate()}>
              {place.isPending ? 'Enviando a la tienda…' : 'Hacer pedido'}
            </button>
            <p className="at-muted at-small">Pago contra entrega. La tienda confirma el pedido contra su stock real.</p>
          </section>

          {orderIds.length > 0 && (
            <section className="at-panel" aria-label="Mis pedidos">
              <h2 className="at-h2" style={{ margin: 0 }}>Mis pedidos</h2>
              <ol className="at-orders">
                {orderIds.slice(0, 6).map((id, n) => <OrderCard key={id} id={id} expanded={n === 0} />)}
              </ol>
            </section>
          )}
        </aside>
      </div>

      {units > 0 && !cartVisible && (
        <button className="at-floating" onClick={() => cartRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' })}>
          <span className="at-floating-count">{units}</span>
          <span>Ver mi pedido</span>
          <strong>{formatMoney(total)}</strong>
        </button>
      )}
    </div>
  )
}

function CartRow({ line: l, dispatch }: { line: CartLine; dispatch: (a: Parameters<typeof cartReducer>[1]) => void }) {
  return (
    <li className="at-line">
      <span className="at-line-qty">
        <button aria-label={`Quitar una unidad de ${l.name} del pedido`} onClick={() => dispatch({ type: 'set', key: l.key, quantity: l.quantity - 1 })}>−</button>
        <output>{l.quantity}</output>
        <button aria-label={`Sumar una unidad de ${l.name}`} disabled={l.max !== null && l.quantity >= l.max}
          onClick={() => dispatch({ type: 'set', key: l.key, quantity: l.quantity + 1 })}>+</button>
      </span>
      <span className="at-line-name">{l.name}</span>
      <span className="at-line-sub">{formatMoney(Math.round(l.unitPrice * 100) * l.quantity / 100)}</span>
    </li>
  )
}

const ORDER_STATUS: Record<StoreOrder['status'], { text: string; tone: string }> = {
  PENDING: { text: 'Enviando', tone: 'badge-app' },
  CONFIRMED: { text: 'Confirmado', tone: 'badge-ok' },
  REJECTED: { text: 'Rechazado', tone: 'badge-bad' },
  ERROR: { text: 'Sin conexión', tone: 'badge-wait' },
}

type Step = { label: string; detail?: string; state: 'done' | 'fail' | 'now' | 'next' }

function stepsFor(o: StoreOrder): Step[] {
  const sent: Step = { label: 'Pedido enviado', detail: formatTime(o.createdAt), state: 'done' }
  const eta = shopOf(o.merchantId).eta
  switch (o.status) {
    case 'CONFIRMED':
      return [sent,
        { label: 'La tienda confirmó tu pedido', detail: 'Revisó su stock y lo descontó', state: 'done' },
        { label: 'Preparando tu pedido', detail: `Llega en ${eta}. El reparto no se simula en este proyecto.`, state: 'now' }]
    case 'REJECTED':
      return [sent, { label: 'La tienda no pudo aceptarlo', detail: o.reason ?? 'No había stock suficiente.', state: 'fail' }]
    case 'ERROR':
      return [sent, { label: 'Sin conexión con la tienda', detail: 'Puede reintentar: el pedido no se duplica.', state: 'fail' }]
    default:
      return [sent, { label: 'Esperando a la tienda', state: 'now' }]
  }
}

function OrderCard({ id, expanded }: { id: string; expanded: boolean }) {
  const queryClient = useQueryClient()
  const order = useQuery({
    queryKey: ['store-order', id],
    queryFn: () => request<StoreOrder>(`/mock/orders/${encodeURIComponent(id)}`, { auth: false }),
    staleTime: 30_000,
  })
  const retry = useMutation({
    mutationFn: () => request<StoreOrder>(`/mock/orders/${encodeURIComponent(id)}/retry`, { method: 'POST', auth: false }),
    onSuccess: (o) => queryClient.setQueryData(['store-order', id], o),
  })
  const o = order.data
  if (!o) return null
  const s = ORDER_STATUS[o.status]
  return (
    <li className="at-order">
      <div className="at-order-head">
        <span>
          <strong>{shopOf(o.merchantId).name}</strong>
          <span className="at-muted at-small">{formatTime(o.createdAt)}{o.total != null ? `, ${formatMoney(o.total)}` : ''}</span>
        </span>
        <span className={`badge ${s.tone}`}>{s.text}</span>
      </div>
      {expanded && (
        <ol className="at-steps" aria-label="Seguimiento del pedido">
          {stepsFor(o).map((st) => (
            <li key={st.label} className={`at-step at-step-${st.state}`}>
              <span className="at-step-dot" aria-hidden="true">{st.state === 'done' ? '✓' : st.state === 'fail' ? '!' : ''}</span>
              <span>
                <span className="at-step-label">{st.label}</span>
                {st.detail && <span className="at-step-detail">{st.detail}</span>}
              </span>
            </li>
          ))}
        </ol>
      )}
      {!expanded && o.reason && <span className="at-muted at-small">{o.reason}</span>}
      {o.status === 'ERROR' && (
        <button className="at-retry" onClick={() => retry.mutate()} disabled={retry.isPending}>Reintentar pedido</button>
      )}
    </li>
  )
}
