import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { request, setToken, setUnauthorizedHandler } from '../api/http'
import type { Role, TokenResponse } from '../api/types'

const STORAGE_KEY = 'bodega.session'
const MERCHANT_KEY = 'bodega.merchant'

type Session = TokenResponse

interface AuthValue {
  session: Session | null
  /** Comercio en el que se trabaja: el propio, o el elegido por un rol global. */
  merchantId: number | null
  isGlobal: boolean
  setMerchantId: (id: number | null) => void
  hasRole: (...roles: Role[]) => boolean
  login: (username: string, password: string) => Promise<Session>
  logout: () => void
}

const AuthContext = createContext<AuthValue | null>(null)

const GLOBAL_ROLES: Role[] = ['ADMIN_GENERAL', 'OPERADOR_TECNICO', 'SISTEMA_EXTERNO']

function loadSession(): Session | null {
  try {
    const raw = sessionStorage.getItem(STORAGE_KEY)
    if (!raw) return null
    const s = JSON.parse(raw) as Session
    if (new Date(s.expiresAt).getTime() <= Date.now()) return null
    return s
  } catch {
    return null
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [session, setSession] = useState<Session | null>(() => {
    const s = loadSession()
    setToken(s?.accessToken ?? null)
    return s
  })
  const [chosenMerchant, setChosenMerchant] = useState<number | null>(() => {
    const raw = sessionStorage.getItem(MERCHANT_KEY)
    return raw ? Number(raw) : null
  })

  const logout = useCallback(() => {
    sessionStorage.removeItem(STORAGE_KEY)
    sessionStorage.removeItem(MERCHANT_KEY)
    setToken(null)
    setSession(null)
    setChosenMerchant(null)
  }, [])

  useEffect(() => {
    setUnauthorizedHandler(logout)
    return () => setUnauthorizedHandler(null)
  }, [logout])

  const login = useCallback(async (username: string, password: string) => {
    const s = await request<TokenResponse>('/api/auth/login', {
      method: 'POST',
      body: { username, password },
      auth: false,
    })
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify(s))
    setToken(s.accessToken)
    setSession(s)
    return s
  }, [])

  const value = useMemo<AuthValue>(() => {
    const isGlobal = !!session?.roles.some((r) => GLOBAL_ROLES.includes(r))
    return {
      session,
      isGlobal,
      merchantId: isGlobal ? chosenMerchant : (session?.merchantId ?? null),
      setMerchantId: (id) => {
        if (id === null) sessionStorage.removeItem(MERCHANT_KEY)
        else sessionStorage.setItem(MERCHANT_KEY, String(id))
        setChosenMerchant(id)
      },
      hasRole: (...roles) => !!session?.roles.some((r) => roles.includes(r)),
      login,
      logout,
    }
  }, [session, chosenMerchant, login, logout])

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthValue {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth fuera de AuthProvider')
  return ctx
}
