import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useMemo, useReducer, useRef, useState } from 'react'
import { qs, request } from '../api/http'
import type { Page, Product, Sale } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { NeedsMerchant } from '../components/Shell'
import { ErrorNotice, Loading } from '../components/Status'
import { useToast } from '../components/Toast'
import { cartReducer, cartTotal, cartUnits } from '../lib/cart'
import { formatMoney } from '../lib/format'

export function PosPage() {
  const { merchantId } = useAuth()
  const toast = useToast()
  const queryClient = useQueryClient()
  const [search, setSearch] = useState('')
  const [lines, dispatch] = useReducer(cartReducer, [])
  // Una clave por ticket: si el cobro falla por red y se reintenta, el servidor no duplica la venta.
  const saleKey = useRef<string>(crypto.randomUUID())
  const searchRef = useRef<HTMLInputElement>(null)

  const products = useQuery({
    queryKey: ['products', merchantId],
    queryFn: () => request<Page<Product>>(`/api/products${qs({ merchantId, size: 200 })}`),
    enabled: merchantId !== null,
  })

  const visible = useMemo(() => {
    const q = search.trim().toLowerCase()
    const list = products.data?.content ?? []
    return q ? list.filter((p) => p.name.toLowerCase().includes(q) || p.sku.toLowerCase().includes(q)) : list
  }, [products.data, search])

  const sell = useMutation({
    mutationFn: () =>
      request<Sale>('/api/sales', {
        method: 'POST',
        headers: { 'Idempotency-Key': saleKey.current },
        body: { merchantId, items: lines.map((l) => ({ productId: Number(l.key), quantity: l.quantity })) },
      }),
    onSuccess: (sale) => {
      toast(`Venta registrada: ${formatMoney(sale.total)}`, 'ok')
      dispatch({ type: 'clear' })
      saleKey.current = crypto.randomUUID()
      queryClient.invalidateQueries({ queryKey: ['products'] })
      searchRef.current?.focus()
    },
    onError: (err) => {
      toast(err instanceof Error ? err.message : 'No se pudo registrar la venta', 'bad')
      queryClient.invalidateQueries({ queryKey: ['products'] })
    },
  })

  if (merchantId === null) return <NeedsMerchant />

  const total = cartTotal(lines)
  const add = (p: Product) => {
    dispatch({ type: 'add', line: { key: String(p.id), name: p.name, unitPrice: p.price, max: p.stock } })
  }

  return (
    <>
      <header className="page-head">
        <div>
          <h1 className="page-title">Vender</h1>
          <p className="page-sub">Toque un producto para sumarlo al ticket. El stock se descuenta al cobrar.</p>
        </div>
      </header>

      <div className="pos">
        <section aria-label="Productos">
          <label className="visually-hidden" htmlFor="pos-search">Buscar producto</label>
          <input id="pos-search" ref={searchRef} className="input input-search" placeholder="Buscar por nombre o código"
            value={search} autoFocus onChange={(e) => setSearch(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter' && visible.length === 1 && (visible[0].stock ?? 0) > 0) {
                add(visible[0])
                setSearch('')
              }
            }} />
          <ErrorNotice error={products.error} />
          {products.isLoading && <Loading />}
          <div className="pos-products">
            {visible.map((p) => {
              const stock = p.stock ?? 0
              const low = stock <= p.lowStockThreshold
              return (
                <button key={p.id} className={low ? 'tile tile-low' : 'tile'} disabled={stock <= 0} onClick={() => add(p)}>
                  <span className="sku">{p.sku}</span>
                  <span className="tile-name">{p.name}</span>
                  <span className="tile-foot">
                    <span className="tile-price">{formatMoney(p.price)}</span>
                    <span className="tile-stock">{stock <= 0 ? 'Agotado' : `${stock} en stock`}</span>
                  </span>
                </button>
              )
            })}
          </div>
          {products.isSuccess && visible.length === 0 && (
            <p className="empty">Ningún producto coincide con “{search}”.</p>
          )}
        </section>

        <aside className="panel ticket" aria-label="Ticket">
          <h2 className="panel-title">Ticket</h2>
          {lines.length === 0 ? (
            <p className="empty">Todavía no hay productos en este ticket.</p>
          ) : (
            <ul className="ticket-lines">
              {lines.map((l) => (
                <li key={l.key} className="ticket-line">
                  <span className="ticket-line-name">{l.name}</span>
                  <span className="ticket-line-sub">{formatMoney(Math.round(l.unitPrice * 100) * l.quantity / 100)}</span>
                  <span className="qty">
                    <button aria-label={`Quitar una unidad de ${l.name}`} onClick={() => dispatch({ type: 'set', key: l.key, quantity: l.quantity - 1 })}>−</button>
                    <output aria-label="Cantidad">{l.quantity}</output>
                    <button aria-label={`Agregar una unidad de ${l.name}`} disabled={l.max !== null && l.quantity >= l.max}
                      onClick={() => dispatch({ type: 'set', key: l.key, quantity: l.quantity + 1 })}>+</button>
                  </span>
                  <span className="sku" style={{ textAlign: 'right' }}>{formatMoney(l.unitPrice)} c/u</span>
                </li>
              ))}
            </ul>
          )}
          <div className="ticket-total">
            <span>Total ({cartUnits(lines)} u.)</span>
            <strong>{formatMoney(total)}</strong>
          </div>
          <button className="btn btn-store btn-big" disabled={lines.length === 0 || sell.isPending} onClick={() => sell.mutate()}>
            {sell.isPending ? 'Registrando…' : `Cobrar ${formatMoney(total)}`}
          </button>
          {lines.length > 0 && (
            <button className="btn btn-ghost" onClick={() => dispatch({ type: 'clear' })}>Vaciar ticket</button>
          )}
        </aside>
      </div>
    </>
  )
}
