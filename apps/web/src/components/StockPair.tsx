/**
 * El par de contadores: stock en la tienda (verde, fuente de verdad) frente al stock que muestra la app.
 * Si no coinciden, el par se marca como desincronizado.
 */
export function StockPair({ store, app, big = false }: { store: number | null; app: number | null; big?: boolean }) {
  const off = store !== null && app !== store
  const label = app === null
    ? `Tienda ${store ?? '—'}; la app aún no tiene este producto`
    : off
      ? `Desincronizado: tienda ${store}, app ${app}`
      : `Sincronizado: ${store} en tienda y en la app`
  return (
    <span className={`pair${off ? ' pair-off' : ''}${big ? ' pair-big' : ''}`} role="img" aria-label={label} title={label}>
      <span className="pair-cell pair-store">
        <b>{store ?? '—'}</b>
        <small>tienda</small>
      </span>
      <span className="pair-cell pair-app">
        <b>{app ?? '—'}</b>
        <small>app</small>
      </span>
    </span>
  )
}
