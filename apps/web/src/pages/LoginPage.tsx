import { useState, type FormEvent } from 'react'
import { Link, Navigate, useNavigate } from 'react-router'
import { useAuth } from '../auth/AuthContext'
import { homeFor } from '../components/Shell'
import { StockPair } from '../components/StockPair'

export function LoginPage() {
  const { session, login } = useAuth()
  const navigate = useNavigate()
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  if (session) return <Navigate to={homeFor(session.roles)} replace />

  async function submit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      const s = await login(username.trim(), password)
      navigate(homeFor(s.roles), { replace: true })
    } catch (err) {
      setError(err instanceof Error && 'status' in err && (err as { status: number }).status === 401
        ? 'Usuario o contraseña incorrectos.'
        : err instanceof Error ? err.message : 'No se pudo iniciar sesión.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="login">
      <section className="login-side">
        <div className="brand">
          <span className="brand-mark" aria-hidden="true"><span /><span /></span>
          Bodega conectada
        </div>
        <div>
          <h1 className="login-claim">Lo que vendes en el mostrador, al toque en la app.</h1>
          <p className="login-explain">
            Cada venta descuenta el stock de la tienda y lo envía a la plataforma de delivery.
            Si la conexión se cae, la venta queda guardada y se sincroniza al volver.
          </p>
        </div>
        <div className="login-demo" aria-hidden="true">
          <StockPair store={17} app={17} big />
        </div>
      </section>

      <form className="login-form" onSubmit={submit} noValidate>
        <h2 className="page-title">Iniciar sesión</h2>
        <label className="field">
          Usuario
          <input className="input" autoComplete="username" autoFocus value={username}
            onChange={(e) => setUsername(e.target.value)} required />
        </label>
        <label className="field">
          Contraseña
          <input className="input" type="password" autoComplete="current-password" value={password}
            onChange={(e) => setPassword(e.target.value)} required />
        </label>
        {error && <div className="notice notice-bad" role="alert">{error}</div>}
        <button className="btn btn-store btn-big" disabled={busy || !username || !password}>
          {busy ? 'Entrando…' : 'Entrar'}
        </button>
        <Link className="login-store-link" to="/tienda">Abrir la tienda en línea simulada (clientes)</Link>
      </form>
    </div>
  )
}
