export type Role =
  | 'ADMIN_GENERAL'
  | 'ADMIN_COMERCIO'
  | 'VENDEDOR'
  | 'CLIENTE'
  | 'OPERADOR_TECNICO'
  | 'SISTEMA_EXTERNO'

export interface Page<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export interface TokenResponse {
  accessToken: string
  expiresAt: string
  username: string
  roles: Role[]
  merchantId: number | null
}

export interface Merchant {
  id: number
  name: string
  ruc: string
  address: string | null
  phone: string | null
  active: boolean
}

export interface Category {
  id: number
  merchantId: number
  name: string
  active: boolean
}

export interface Product {
  id: number
  merchantId: number
  categoryId: number | null
  categoryName: string | null
  sku: string
  name: string
  description: string | null
  price: number
  currency: string
  lowStockThreshold: number
  active: boolean
  stock: number | null
}

export interface InventoryRow {
  productId: number
  merchantId: number
  sku: string
  productName: string
  quantity: number
  lowStockThreshold: number
  lowStock: boolean
  version: number
  updatedAt: string
}

export type MovementType = 'IN' | 'OUT' | 'ADJUSTMENT'

export interface Movement {
  id: number
  productId: number
  type: MovementType
  quantity: number
  quantityBefore: number
  quantityAfter: number
  reason: string | null
  referenceType: string | null
  referenceId: number | null
  username: string
  createdAt: string
}

export interface Sale {
  id: number
  total: number
  currency: string
  createdAt: string
  details: { productId: number; quantity: number; unitPrice: number; subtotal: number }[]
}

export type SyncStatus = 'PENDING' | 'SENT' | 'RETRYING' | 'SYNCED' | 'FAILED'

export interface SyncEvent {
  id: string
  merchantId: number
  eventType: string
  sku: string
  status: SyncStatus
  attempts: number
  nextAttemptAt: string | null
  lastError: string | null
  createdAt: string
  updatedAt: string
  syncedAt: string | null
}

export interface SyncEventDetail {
  event: SyncEvent
  errors: { id: number; stage: string; attempt: number; message: string; createdAt: string }[]
}

export interface Dashboard {
  merchantId: number | null
  activeProducts: number
  totalUnits: number
  lowStockProducts: number
  salesToday: number
  salesAmountToday: number
  currency: string
  ordersConfirmedToday: number
  ordersRejectedToday: number
  sync: {
    pending: number
    sent: number
    retrying: number
    synced: number
    failed: number
    successRatePercent: number | null
  }
  generatedAt: string
}

export interface AuditEntry {
  id: number
  merchantId: number | null
  username: string
  action: string
  entity: string
  entityId: string | null
  details: string | null
  createdAt: string
}

export interface UserRow {
  id: number
  username: string
  fullName: string
  merchantId: number | null
  active: boolean
  roles: Role[]
}

export interface CatalogItem {
  merchantId: number
  sku: string
  name: string
  price: number
  currency: string
  stock: number
  available: boolean
  stockVersion: number
  updatedAt: string
}

export interface StoreOrder {
  externalOrderId: string
  merchantId: number
  status: 'PENDING' | 'CONFIRMED' | 'REJECTED' | 'ERROR'
  total: number | null
  posOrderId: number | null
  reason: string | null
  items: string
  createdAt: string
}

export type TicketChannel = 'STORE' | 'APP'

export interface TicketLine {
  productId: number | null
  sku: string | null
  productName: string | null
  quantity: number
  unitPrice: number
  subtotal: number
  stockBefore: number | null
  stockAfter: number | null
}

export interface Ticket {
  id: string
  sourceId: number
  channel: TicketChannel
  reference: string
  status: 'CONFIRMED' | 'REJECTED' | 'PENDING'
  total: number
  createdAt: string
  soldBy: string | null
  rejectReason: string | null
  units: number
  lines: TicketLine[]
}

export interface TicketsDay {
  date: string
  summary: {
    storeTickets: number
    storeTotal: number
    appTickets: number
    appTotal: number
    rejectedTickets: number
    unitsOut: number
  }
  tickets: Ticket[]
}
