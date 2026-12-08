import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { ApiError, qs, request } from '../api/http'
import type { Category, Movement, MovementType, Page, Product } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { Modal } from '../components/Modal'
import { NeedsMerchant } from '../components/Shell'
import { ErrorNotice, Loading } from '../components/Status'
import { StockPair } from '../components/StockPair'
import { useToast } from '../components/Toast'
import { formatDateTime, formatMoney } from '../lib/format'
import { useAppCatalog } from '../lib/useCatalog'

type Dialog = { kind: 'new' } | { kind: 'edit'; product: Product } | { kind: 'move'; product: Product } | { kind: 'history'; product: Product } | null

export function InventoryPage() {
  const { merchantId } = useAuth()
  const queryClient = useQueryClient()
  const toast = useToast()
  const [dialog, setDialog] = useState<Dialog>(null)
  const [showInactive, setShowInactive] = useState(false)

  const products = useQuery({
    queryKey: ['products', merchantId, showInactive],
    queryFn: () => request<Page<Product>>(`/api/products${qs({ merchantId, size: 200, includeInactive: showInactive })}`),
    enabled: merchantId !== null,
  })
  const catalog = useAppCatalog(merchantId, 4000)

  const deactivate = useMutation({
    mutationFn: (p: Product) => request<void>(`/api/products/${p.id}`, { method: 'DELETE' }),
    onSuccess: (_, p) => {
      toast(`${p.name} desactivado. Ya no aparece en la app.`, 'ok')
      queryClient.invalidateQueries({ queryKey: ['products'] })
    },
    onError: (e) => toast(e instanceof Error ? e.message : 'No se pudo desactivar', 'bad'),
  })

  if (merchantId === null) return <NeedsMerchant />

  const close = () => setDialog(null)
  const saved = (message: string) => {
    toast(message, 'ok')
    close()
    queryClient.invalidateQueries({ queryKey: ['products'] })
    queryClient.invalidateQueries({ queryKey: ['app-catalog'] })
  }

  return (
    <>
      <header className="page-head">
        <div>
          <h1 className="page-title">Inventario</h1>
          <p className="page-sub">
            A la izquierda, el stock real de la tienda; a la derecha, lo que ve el cliente en la app.
            Si no coinciden, el cambio está en camino o esperando reintento.
          </p>
        </div>
        <div className="row">
          <label className="row" style={{ fontSize: 'var(--t-s)' }}>
            <input type="checkbox" checked={showInactive} onChange={(e) => setShowInactive(e.target.checked)} />
            Mostrar desactivados
          </label>
          <button className="btn btn-store" onClick={() => setDialog({ kind: 'new' })}>Nuevo producto</button>
        </div>
      </header>

      <section className="panel">
        <ErrorNotice error={products.error} />
        {products.isLoading && <Loading />}
        {products.data && (
          <div className="table-wrap">
            <table className="table table-stack">
              <thead>
                <tr>
                  <th>Producto</th>
                  <th>Categoría</th>
                  <th className="right">Precio</th>
                  <th>Stock</th>
                  <th><span className="visually-hidden">Acciones</span></th>
                </tr>
              </thead>
              <tbody>
                {products.data.content.map((p) => {
                  const app = catalog.data?.get(`${p.merchantId}:${p.sku}`)
                  const low = (p.stock ?? 0) <= p.lowStockThreshold
                  return (
                    <tr key={p.id} style={p.active ? undefined : { opacity: 0.55 }}>
                      <td>
                        <div style={{ fontWeight: 600 }}>{p.name}</div>
                        <div className="sku">{p.sku}</div>
                      </td>
                      <td className="stack-hide">{p.categoryName ?? '—'}</td>
                      <td className="right num">{formatMoney(p.price)}</td>
                      <td className="stack-wide">
                        <div className="row">
                          <StockPair store={p.stock} app={app ? (app.available ? app.stock : 0) : null} />
                          {!p.active && <span className="badge">Desactivado</span>}
                          {p.active && low && <span className="badge badge-wait">Stock bajo (mín. {p.lowStockThreshold})</span>}
                        </div>
                      </td>
                      <td className="right stack-wide">
                        <div className="row" style={{ justifyContent: 'flex-end' }}>
                          {p.active && <button className="btn btn-small" onClick={() => setDialog({ kind: 'move', product: p })}>Mover stock</button>}
                          <button className="btn btn-ghost btn-small" onClick={() => setDialog({ kind: 'history', product: p })}>Historial</button>
                          {p.active && <button className="btn btn-ghost btn-small" onClick={() => setDialog({ kind: 'edit', product: p })}>Editar</button>}
                        </div>
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
            {products.data.content.length === 0 && <p className="empty">Este comercio aún no tiene productos. Cree el primero con “Nuevo producto”.</p>}
          </div>
        )}
      </section>

      <Modal open={dialog?.kind === 'new'} title="Nuevo producto" onClose={close}>
        <ProductForm merchantId={merchantId} onCancel={close} onSaved={(p) => saved(`${p.name} creado`)} />
      </Modal>
      <Modal open={dialog?.kind === 'edit'} title="Editar producto" onClose={close}>
        {dialog?.kind === 'edit' && (
          <ProductForm merchantId={merchantId} product={dialog.product} onCancel={close}
            onSaved={(p) => saved(`${p.name} actualizado`)}
            onDeactivate={() => { deactivate.mutate(dialog.product); close() }} />
        )}
      </Modal>
      <Modal open={dialog?.kind === 'move'} title={dialog?.kind === 'move' ? `Mover stock: ${dialog.product.name}` : ''} onClose={close}>
        {dialog?.kind === 'move' && (
          <MovementForm product={dialog.product} onCancel={close} onSaved={(m) => saved(`Stock actualizado: ${m.quantityBefore} → ${m.quantityAfter}`)} />
        )}
      </Modal>
      <Modal open={dialog?.kind === 'history'} title={dialog?.kind === 'history' ? `Historial: ${dialog.product.name}` : ''} onClose={close}>
        {dialog?.kind === 'history' && <History product={dialog.product} onClose={close} />}
      </Modal>
    </>
  )
}

function ProductForm({ merchantId, product, onSaved, onCancel, onDeactivate }: {
  merchantId: number
  product?: Product
  onSaved: (p: Product) => void
  onCancel: () => void
  onDeactivate?: () => void
}) {
  const categories = useQuery({
    queryKey: ['categories', merchantId],
    queryFn: () => request<Category[]>(`/api/categories${qs({ merchantId })}`),
  })
  const [form, setForm] = useState({
    sku: product?.sku ?? '',
    name: product?.name ?? '',
    price: product ? String(product.price) : '',
    categoryId: product?.categoryId ? String(product.categoryId) : '',
    lowStockThreshold: String(product?.lowStockThreshold ?? 5),
    initialStock: '0',
  })
  const save = useMutation({
    mutationFn: () => {
      const common = {
        name: form.name,
        price: form.price,
        categoryId: form.categoryId ? Number(form.categoryId) : null,
        lowStockThreshold: Number(form.lowStockThreshold),
      }
      return product
        ? request<Product>(`/api/products/${product.id}`, { method: 'PUT', body: common })
        : request<Product>('/api/products', { method: 'POST', body: { ...common, merchantId, sku: form.sku, initialStock: Number(form.initialStock) } })
    },
    onSuccess: onSaved,
  })
  const fields = save.error instanceof ApiError ? save.error.fields ?? {} : {}
  const set = (k: keyof typeof form) => (e: { target: { value: string } }) => setForm({ ...form, [k]: e.target.value })
  const submit = (e: FormEvent) => { e.preventDefault(); save.mutate() }

  return (
    <form onSubmit={submit}>
      <div className="form-grid">
        <label className="field">
          Código (SKU)
          <input className="input" value={form.sku} onChange={set('sku')} disabled={!!product} required placeholder="AGUA-625" />
          {fields.sku && <span className="field-error">{fields.sku}</span>}
        </label>
        <label className="field" style={{ gridColumn: 'span 2' }}>
          Nombre
          <input className="input" value={form.name} onChange={set('name')} required />
          {fields.name && <span className="field-error">{fields.name}</span>}
        </label>
        <label className="field">
          Precio (S/)
          <input className="input num" inputMode="decimal" value={form.price} onChange={set('price')} required placeholder="2.50" />
          {fields.price && <span className="field-error">{fields.price}</span>}
        </label>
        <label className="field">
          Categoría
          <select className="input" value={form.categoryId} onChange={set('categoryId')}>
            <option value="">Sin categoría</option>
            {categories.data?.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
          </select>
        </label>
        <label className="field">
          Avisar con stock de
          <input className="input num" type="number" min={0} value={form.lowStockThreshold} onChange={set('lowStockThreshold')} />
        </label>
        {!product && (
          <label className="field">
            Stock inicial
            <input className="input num" type="number" min={0} value={form.initialStock} onChange={set('initialStock')} />
          </label>
        )}
      </div>
      {save.error && !Object.keys(fields).length && <div style={{ marginTop: '1rem' }}><ErrorNotice error={save.error} /></div>}
      <div className="form-actions">
        {onDeactivate && <button type="button" className="btn btn-danger" style={{ marginRight: 'auto' }} onClick={onDeactivate}>Desactivar producto</button>}
        <button type="button" className="btn btn-ghost" onClick={onCancel}>Cancelar</button>
        <button className="btn btn-store" disabled={save.isPending}>{product ? 'Guardar cambios' : 'Crear producto'}</button>
      </div>
    </form>
  )
}

const MOVEMENT_LABEL: Record<MovementType, string> = { IN: 'Entrada', OUT: 'Salida', ADJUSTMENT: 'Conteo físico' }

function MovementForm({ product, onSaved, onCancel }: { product: Product; onSaved: (m: Movement) => void; onCancel: () => void }) {
  const [type, setType] = useState<MovementType>('IN')
  const [quantity, setQuantity] = useState('')
  const [reason, setReason] = useState('')
  const save = useMutation({
    mutationFn: () => request<Movement>('/api/inventory/movements', {
      method: 'POST',
      body: { productId: product.id, type, quantity: Number(quantity), reason: reason || null },
    }),
    onSuccess: onSaved,
  })
  const q = Number(quantity)
  const after = quantity === '' ? null : type === 'IN' ? (product.stock ?? 0) + q : type === 'OUT' ? (product.stock ?? 0) - q : q
  return (
    <form onSubmit={(e) => { e.preventDefault(); save.mutate() }}>
      <div className="segmented" role="group" aria-label="Tipo de movimiento" style={{ marginBottom: '1rem' }}>
        {(Object.keys(MOVEMENT_LABEL) as MovementType[]).map((t) => (
          <button key={t} type="button" aria-pressed={type === t} onClick={() => setType(t)}>{MOVEMENT_LABEL[t]}</button>
        ))}
      </div>
      <div className="form-grid">
        <label className="field">
          {type === 'ADJUSTMENT' ? 'Cantidad contada' : 'Cantidad'}
          <input className="input num" type="number" min={type === 'ADJUSTMENT' ? 0 : 1} value={quantity} autoFocus
            onChange={(e) => setQuantity(e.target.value)} required />
        </label>
        <label className="field" style={{ gridColumn: 'span 2' }}>
          Motivo
          <input className="input" value={reason} onChange={(e) => setReason(e.target.value)}
            placeholder={type === 'IN' ? 'Llegó pedido del proveedor' : type === 'OUT' ? 'Producto vencido' : 'Conteo de fin de mes'} />
        </label>
      </div>
      <p className="page-sub num">
        Stock actual: <strong>{product.stock}</strong>
        {after !== null && <>. Quedará en <strong style={{ color: after < 0 ? 'var(--danger)' : undefined }}>{after}</strong></>}
      </p>
      {after !== null && after < 0 && <div className="notice notice-bad">No puede quedar stock negativo.</div>}
      <ErrorNotice error={save.error} />
      <div className="form-actions">
        <button type="button" className="btn btn-ghost" onClick={onCancel}>Cancelar</button>
        <button className="btn btn-store" disabled={save.isPending || quantity === '' || (after ?? 0) < 0}>Registrar {MOVEMENT_LABEL[type].toLowerCase()}</button>
      </div>
    </form>
  )
}

function History({ product, onClose }: { product: Product; onClose: () => void }) {
  const movements = useQuery({
    queryKey: ['movements', product.id],
    queryFn: () => request<Page<Movement>>(`/api/inventory/movements${qs({ productId: product.id, size: 30 })}`),
  })
  return (
    <>
      {movements.isLoading && <Loading />}
      <ErrorNotice error={movements.error} />
      {movements.data && (
        <div className="table-wrap" style={{ maxHeight: '55vh' }}>
          <table className="table">
            <thead>
              <tr><th>Fecha</th><th>Tipo</th><th className="right">Cambio</th><th className="right">Queda</th><th>Por</th></tr>
            </thead>
            <tbody>
              {movements.data.content.map((m) => (
                <tr key={m.id}>
                  <td className="num">{formatDateTime(m.createdAt)}</td>
                  <td>{m.reason ?? MOVEMENT_LABEL[m.type]}</td>
                  <td className="right num" style={{ color: m.quantity < 0 ? 'var(--danger)' : 'var(--store)', fontWeight: 700 }}>
                    {m.quantity > 0 ? `+${m.quantity}` : m.quantity}
                  </td>
                  <td className="right num">{m.quantityAfter}</td>
                  <td>{m.username}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <div className="form-actions"><button className="btn btn-ghost" onClick={onClose}>Cerrar</button></div>
    </>
  )
}
