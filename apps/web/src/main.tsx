import '@fontsource-variable/archivo/wdth.css'
import './styles.css'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { StrictMode, type ReactNode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router'
import type { Role } from './api/types'
import { AuthProvider, useAuth } from './auth/AuthContext'
import { homeFor, Shell } from './components/Shell'
import { ToastProvider } from './components/Toast'
import { AuditPage } from './pages/AuditPage'
import { SalesPage } from './pages/SalesPage'
import { DashboardPage } from './pages/DashboardPage'
import { InventoryPage } from './pages/InventoryPage'
import { LoginPage } from './pages/LoginPage'
import { PosPage } from './pages/PosPage'
import { SyncPage } from './pages/SyncPage'
import { TeamPage } from './pages/TeamPage'
import { StorePage } from './store/StorePage'

const queryClient = new QueryClient({
  defaultOptions: { queries: { retry: 1, refetchOnWindowFocus: false } },
})

function RequireRole({ roles, children }: { roles: Role[]; children: ReactNode }) {
  const { session, hasRole } = useAuth()
  if (!session) return <Navigate to="/login" replace />
  if (!hasRole(...roles)) return <Navigate to={homeFor(session.roles)} replace />
  return children
}

function Home() {
  const { session } = useAuth()
  return <Navigate to={session ? homeFor(session.roles) : '/login'} replace />
}

const SELL: Role[] = ['VENDEDOR', 'ADMIN_COMERCIO', 'ADMIN_GENERAL']
const MANAGE: Role[] = ['ADMIN_COMERCIO', 'ADMIN_GENERAL']
const WATCH: Role[] = ['ADMIN_COMERCIO', 'ADMIN_GENERAL', 'OPERADOR_TECNICO']

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <ToastProvider>
        <AuthProvider>
          <BrowserRouter>
            <Routes>
              <Route path="/login" element={<LoginPage />} />
              <Route path="/tienda" element={<StorePage />} />
              <Route element={<RequireRole roles={[...SELL, ...WATCH]}><Shell /></RequireRole>}>
                <Route path="/vender" element={<RequireRole roles={SELL}><PosPage /></RequireRole>} />
                <Route path="/ventas" element={<RequireRole roles={WATCH}><SalesPage /></RequireRole>} />
                <Route path="/inventario" element={<RequireRole roles={MANAGE}><InventoryPage /></RequireRole>} />
                <Route path="/sincronizacion" element={<RequireRole roles={WATCH}><SyncPage /></RequireRole>} />
                <Route path="/indicadores" element={<RequireRole roles={WATCH}><DashboardPage /></RequireRole>} />
                <Route path="/auditoria" element={<RequireRole roles={WATCH}><AuditPage /></RequireRole>} />
                <Route path="/equipo" element={<RequireRole roles={MANAGE}><TeamPage /></RequireRole>} />
              </Route>
              <Route path="*" element={<Home />} />
            </Routes>
          </BrowserRouter>
        </AuthProvider>
      </ToastProvider>
    </QueryClientProvider>
  </StrictMode>,
)
