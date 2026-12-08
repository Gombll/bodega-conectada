import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { ApiError, qs, request } from '../api/http'
import type { Merchant, Page, Role, UserRow } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { roleName } from '../components/Shell'
import { ErrorNotice, Loading } from '../components/Status'
import { useToast } from '../components/Toast'

export function TeamPage() {
  const { merchantId, hasRole } = useAuth()
  const isAdmin = hasRole('ADMIN_GENERAL')
  const queryClient = useQueryClient()
  const toast = useToast()

  const users = useQuery({
    queryKey: ['users', merchantId],
    queryFn: () => request<Page<UserRow>>(`/api/users${qs({ merchantId, size: 200 })}`),
  })
  const merchants = useQuery({ queryKey: ['merchants'], queryFn: () => request<Merchant[]>('/api/merchants') })
  const merchantName = (id: number | null) => (id === null ? 'Todos' : merchants.data?.find((m) => m.id === id)?.name ?? `#${id}`)

  const toggle = useMutation({
    mutationFn: (u: UserRow) => request<UserRow>(`/api/users/${u.id}`, { method: 'PUT', body: { fullName: u.fullName, active: !u.active } }),
    onSuccess: (u) => {
      toast(u.active ? `${u.username} puede volver a entrar` : `${u.username} ya no puede entrar`, 'ok')
      queryClient.invalidateQueries({ queryKey: ['users'] })
    },
    onError: (e) => toast(e instanceof Error ? e.message : 'No se pudo cambiar el acceso', 'bad'),
  })

  return (
    <>
      <header className="page-head">
        <div>
          <h1 className="page-title">{isAdmin ? 'Comercios y usuarios' : 'Equipo'}</h1>
          <p className="page-sub">Cada persona entra con su propio usuario; así la auditoría sabe quién registró cada venta.</p>
        </div>
      </header>
      <div className="grid-2">
        <section className="panel">
          <h2 className="panel-title">Usuarios</h2>
          <ErrorNotice error={users.error} />
          {users.isLoading && <Loading />}
          {users.data && (
            <div className="table-wrap">
              <table className="table">
                <thead><tr><th>Usuario</th><th>Rol</th>{isAdmin && <th>Comercio</th>}<th><span className="visually-hidden">Acceso</span></th></tr></thead>
                <tbody>
                  {users.data.content.map((u) => (
                    <tr key={u.id}>
                      <td><div style={{ fontWeight: 600 }}>{u.fullName}</div><div className="sku">{u.username}</div></td>
                      <td>{u.roles.map(roleName).join(', ')}</td>
                      {isAdmin && <td>{merchantName(u.merchantId)}</td>}
                      <td className="right">
                        {!u.roles.includes('SISTEMA_EXTERNO') && (
                          <button className="btn btn-ghost btn-small" onClick={() => toggle.mutate(u)}>
                            {u.active ? 'Quitar acceso' : 'Dar acceso'}
                          </button>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
        <div className="stack">
          <NewUser merchants={merchants.data ?? []} />
          {isAdmin && <Merchants merchants={merchants.data ?? []} />}
        </div>
      </div>
    </>
  )
}

function NewUser({ merchants }: { merchants: Merchant[] }) {
  const { merchantId, hasRole } = useAuth()
  const isAdmin = hasRole('ADMIN_GENERAL')
  const queryClient = useQueryClient()
  const toast = useToast()
  const blank = { username: '', fullName: '', password: '', role: 'VENDEDOR' as Role, merchantId: merchantId ? String(merchantId) : '' }
  const [form, setForm] = useState(blank)
  const roles: Role[] = isAdmin ? ['VENDEDOR', 'ADMIN_COMERCIO', 'OPERADOR_TECNICO', 'ADMIN_GENERAL'] : ['VENDEDOR', 'ADMIN_COMERCIO']
  const needsMerchant = form.role === 'VENDEDOR' || form.role === 'ADMIN_COMERCIO'

  const create = useMutation({
    mutationFn: () => request<UserRow>('/api/users', {
      method: 'POST',
      body: {
        username: form.username, fullName: form.fullName, password: form.password, roles: [form.role],
        merchantId: needsMerchant && form.merchantId ? Number(form.merchantId) : null,
      },
    }),
    onSuccess: (u) => {
      toast(`Usuario ${u.username} creado`, 'ok')
      setForm(blank)
      queryClient.invalidateQueries({ queryKey: ['users'] })
    },
  })
  const fields = create.error instanceof ApiError ? create.error.fields ?? {} : {}
  const set = (k: keyof typeof form) => (e: { target: { value: string } }) => setForm({ ...form, [k]: e.target.value })

  return (
    <form className="panel" onSubmit={(e: FormEvent) => { e.preventDefault(); create.mutate() }}>
      <h2 className="panel-title">Agregar usuario</h2>
      <div className="form-grid">
        <label className="field">Nombre completo<input className="input" value={form.fullName} onChange={set('fullName')} required /></label>
        <label className="field">
          Usuario<input className="input" value={form.username} onChange={set('username')} required autoComplete="off" />
          {fields.username && <span className="field-error">Solo letras, números, punto, guion o guion bajo</span>}
        </label>
        <label className="field">
          Contraseña<input className="input" type="password" value={form.password} onChange={set('password')} required autoComplete="new-password" />
          <span className={fields.password ? 'field-error' : 'field-hint'}>Mínimo 8 caracteres</span>
        </label>
        <label className="field">
          Rol
          <select className="input" value={form.role} onChange={set('role')}>
            {roles.map((r) => <option key={r} value={r}>{roleName(r)}</option>)}
          </select>
        </label>
        {isAdmin && needsMerchant && (
          <label className="field">
            Comercio
            <select className="input" value={form.merchantId} onChange={set('merchantId')} required>
              <option value="">Elegir…</option>
              {merchants.map((m) => <option key={m.id} value={m.id}>{m.name}</option>)}
            </select>
          </label>
        )}
      </div>
      {create.error && !Object.keys(fields).length && <div style={{ marginTop: '1rem' }}><ErrorNotice error={create.error} /></div>}
      <div className="form-actions"><button className="btn btn-store" disabled={create.isPending}>Crear usuario</button></div>
    </form>
  )
}

function Merchants({ merchants }: { merchants: Merchant[] }) {
  const queryClient = useQueryClient()
  const toast = useToast()
  const [form, setForm] = useState({ name: '', ruc: '', address: '' })
  const create = useMutation({
    mutationFn: () => request<Merchant>('/api/merchants', { method: 'POST', body: form }),
    onSuccess: (m) => {
      toast(`${m.name} registrado`, 'ok')
      setForm({ name: '', ruc: '', address: '' })
      queryClient.invalidateQueries({ queryKey: ['merchants'] })
    },
  })
  const fields = create.error instanceof ApiError ? create.error.fields ?? {} : {}
  return (
    <section className="panel">
      <h2 className="panel-title">Comercios aliados</h2>
      <ul style={{ margin: '0 0 1rem', paddingLeft: '1.1rem' }}>
        {merchants.map((m) => <li key={m.id}><strong>{m.name}</strong> <span className="sku">RUC {m.ruc}</span></li>)}
      </ul>
      <form onSubmit={(e) => { e.preventDefault(); create.mutate() }}>
        <div className="form-grid">
          <label className="field">Nombre<input className="input" value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} required /></label>
          <label className="field">
            RUC<input className="input num" inputMode="numeric" maxLength={11} value={form.ruc} onChange={(e) => setForm({ ...form, ruc: e.target.value })} required />
            {fields.ruc && <span className="field-error">{fields.ruc}</span>}
          </label>
          <label className="field">Dirección<input className="input" value={form.address} onChange={(e) => setForm({ ...form, address: e.target.value })} /></label>
        </div>
        {create.error && !Object.keys(fields).length && <div style={{ marginTop: '1rem' }}><ErrorNotice error={create.error} /></div>}
        <div className="form-actions"><button className="btn btn-store" disabled={create.isPending}>Registrar comercio</button></div>
      </form>
    </section>
  )
}
