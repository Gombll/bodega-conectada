import { useQuery } from '@tanstack/react-query'
import { NavLink, Outlet } from 'react-router'
import { request } from '../api/http'
import type { Merchant, Role } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { Icon, type IconName } from './Icon'

interface NavItem { to: string; label: string; icon: IconName; roles: Role[] }

export const NAV: NavItem[] = [
  { to: '/vender', label: 'Vender', icon: 'sell', roles: ['VENDEDOR', 'ADMIN_COMERCIO', 'ADMIN_GENERAL'] },
  { to: '/ventas', label: 'Ventas', icon: 'receipt', roles: ['ADMIN_COMERCIO', 'ADMIN_GENERAL', 'OPERADOR_TECNICO'] },
  { to: '/inventario', label: 'Inventario', icon: 'boxes', roles: ['ADMIN_COMERCIO', 'ADMIN_GENERAL'] },
  { to: '/sincronizacion', label: 'Sincronización', icon: 'sync', roles: ['ADMIN_COMERCIO', 'ADMIN_GENERAL', 'OPERADOR_TECNICO'] },
  { to: '/indicadores', label: 'Indicadores', icon: 'chart', roles: ['ADMIN_COMERCIO', 'ADMIN_GENERAL', 'OPERADOR_TECNICO'] },
  { to: '/auditoria', label: 'Auditoría', icon: 'log', roles: ['ADMIN_COMERCIO', 'ADMIN_GENERAL', 'OPERADOR_TECNICO'] },
  { to: '/equipo', label: 'Equipo', icon: 'people', roles: ['ADMIN_COMERCIO', 'ADMIN_GENERAL'] },
]

export function homeFor(roles: Role[]): string {
  return NAV.find((n) => n.roles.some((r) => roles.includes(r)))?.to ?? '/login'
}

function MerchantPicker() {
  const { isGlobal, merchantId, setMerchantId } = useAuth()
  const merchants = useQuery({
    queryKey: ['merchants'],
    queryFn: () => request<Merchant[]>('/api/merchants'),
    enabled: isGlobal,
  })
  if (!isGlobal) return null
  return (
    <label className="merchant-picker">
      Comercio
      <select value={merchantId ?? ''} onChange={(e) => setMerchantId(e.target.value ? Number(e.target.value) : null)}>
        <option value="">Todos los comercios</option>
        {merchants.data?.map((m) => (
          <option key={m.id} value={m.id}>{m.name}</option>
        ))}
      </select>
    </label>
  )
}

export function Shell() {
  const { session, hasRole, logout } = useAuth()
  const items = NAV.filter((n) => hasRole(...n.roles))
  return (
    <div className="shell">
      <aside className="rail">
        <div className="brand">
          <span className="brand-mark" aria-hidden="true"><span /><span /></span>
          Bodega conectada
        </div>
        <nav className="nav" aria-label="Secciones">
          {items.map((n) => (
            <NavLink key={n.to} to={n.to} className="nav-link">
              <Icon name={n.icon} />
              {n.label}
            </NavLink>
          ))}
        </nav>
        <div className="rail-footer">
          <MerchantPicker />
          <div className="rail-user">
            <strong>{session?.username}</strong>
            {session?.roles.map(roleName).join(', ')}
          </div>
          <button className="btn btn-ghost btn-small" style={{ color: '#fff', borderColor: '#3c5045' }} onClick={logout}>
            <Icon name="out" className="nav-icon" /> Cerrar sesión
          </button>
        </div>
      </aside>
      <main className="main">
        <div className="mobile-bar">
          <span>{session?.username} ({session?.roles.map(roleName).join(', ')})</span>
          <button className="btn btn-ghost btn-small" onClick={logout}>Salir</button>
        </div>
        <Outlet />
      </main>
    </div>
  )
}

export function roleName(role: Role): string {
  return {
    ADMIN_GENERAL: 'Administrador general',
    ADMIN_COMERCIO: 'Administrador del comercio',
    VENDEDOR: 'Vendedor',
    CLIENTE: 'Cliente',
    OPERADOR_TECNICO: 'Operador técnico',
    SISTEMA_EXTERNO: 'Sistema externo',
  }[role]
}

/** Aviso cuando un rol global aún no eligió comercio y la pantalla lo necesita. */
export function NeedsMerchant() {
  return (
    <div className="panel empty">
      Elija un comercio en el panel lateral para trabajar con su inventario.
      <MobileMerchantPicker />
    </div>
  )
}

function MobileMerchantPicker() {
  const { setMerchantId } = useAuth()
  const merchants = useQuery({ queryKey: ['merchants'], queryFn: () => request<Merchant[]>('/api/merchants') })
  return (
    <div className="row" style={{ justifyContent: 'center', marginTop: '1rem' }}>
      {merchants.data?.map((m) => (
        <button key={m.id} className="btn btn-ghost" onClick={() => setMerchantId(m.id)}>{m.name}</button>
      ))}
    </div>
  )
}
