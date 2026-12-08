/** Ticket/carrito como funciones puras: lo usan el POS y la tienda, y es fácil de probar. */
export interface CartLine {
  key: string // productId (POS) o sku (tienda)
  name: string
  unitPrice: number
  quantity: number
  /** Máximo vendible según el stock visible; null = sin límite conocido. */
  max: number | null
}

export type CartAction =
  | { type: 'add'; line: Omit<CartLine, 'quantity'> }
  | { type: 'set'; key: string; quantity: number }
  | { type: 'remove'; key: string }
  | { type: 'clear' }

export function cartReducer(lines: CartLine[], action: CartAction): CartLine[] {
  switch (action.type) {
    case 'add': {
      const existing = lines.find((l) => l.key === action.line.key)
      if (existing) {
        return lines.map((l) => (l.key === existing.key ? { ...l, ...action.line, quantity: clamp(l.quantity + 1, action.line.max) } : l))
      }
      if (action.line.max !== null && action.line.max <= 0) return lines
      return [...lines, { ...action.line, quantity: 1 }]
    }
    case 'set': {
      if (action.quantity <= 0) return lines.filter((l) => l.key !== action.key)
      return lines.map((l) => (l.key === action.key ? { ...l, quantity: clamp(action.quantity, l.max) } : l))
    }
    case 'remove':
      return lines.filter((l) => l.key !== action.key)
    case 'clear':
      return []
  }
}

function clamp(quantity: number, max: number | null): number {
  const q = Math.max(1, Math.floor(quantity))
  return max === null ? q : Math.min(q, Math.max(max, 1))
}

/** Total en céntimos enteros para evitar errores de coma flotante; PEN tiene 2 decimales. */
export function cartTotal(lines: CartLine[]): number {
  const cents = lines.reduce((sum, l) => sum + Math.round(l.unitPrice * 100) * l.quantity, 0)
  return cents / 100
}

export const cartUnits = (lines: CartLine[]) => lines.reduce((sum, l) => sum + l.quantity, 0)
