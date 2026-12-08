import { describe, expect, it } from 'vitest'
import { cartReducer, cartTotal, cartUnits, type CartLine } from './cart'

const agua = { key: '1', name: 'Agua', unitPrice: 1.5, max: 3 }

describe('cartReducer', () => {
  it('agrega y acumula sin pasar el stock visible', () => {
    let lines: CartLine[] = []
    for (let i = 0; i < 5; i++) lines = cartReducer(lines, { type: 'add', line: agua })
    expect(lines).toHaveLength(1)
    expect(lines[0].quantity).toBe(3)
  })

  it('no agrega productos sin stock', () => {
    expect(cartReducer([], { type: 'add', line: { ...agua, max: 0 } })).toEqual([])
  })

  it('fijar cantidad 0 elimina la línea', () => {
    const lines = cartReducer([], { type: 'add', line: agua })
    expect(cartReducer(lines, { type: 'set', key: '1', quantity: 0 })).toEqual([])
  })

  it('total exacto en soles (sin errores de coma flotante)', () => {
    let lines: CartLine[] = []
    lines = cartReducer(lines, { type: 'add', line: { key: 'a', name: 'A', unitPrice: 0.1, max: null } })
    lines = cartReducer(lines, { type: 'add', line: { key: 'b', name: 'B', unitPrice: 0.2, max: null } })
    expect(cartTotal(lines)).toBe(0.3)
    lines = cartReducer(lines, { type: 'set', key: 'a', quantity: 3 })
    expect(cartTotal(lines)).toBe(0.5)
    expect(cartUnits(lines)).toBe(4)
  })
})
