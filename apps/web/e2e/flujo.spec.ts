import { expect, test, type Page } from '@playwright/test'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'

/** Contraseña demo: variable SEED_PASSWORD o el .env de la raíz del monorepo. */
function seedPassword(): string {
  if (process.env.SEED_PASSWORD) return process.env.SEED_PASSWORD
  const env = readFileSync(resolve(import.meta.dirname, '../../../.env'), 'utf8')
  const line = env.split(/\r?\n/).find((l) => l.startsWith('SEED_PASSWORD='))
  if (!line) throw new Error('Defina SEED_PASSWORD')
  return line.slice('SEED_PASSWORD='.length)
}

async function login(page: Page, username: string) {
  await page.goto('/login')
  await page.getByLabel('Usuario').fill(username)
  await page.getByLabel('Contraseña').fill(seedPassword())
  await page.getByRole('button', { name: 'Entrar' }).click()
  await page.waitForURL((url) => !url.pathname.startsWith('/login'))
}

const tile = (page: Page, name: string) => page.locator('.pos-products .tile', { hasText: name })

const stockOf = async (page: Page, name: string) => {
  const text = await tile(page, name).locator('.tile-stock').innerText()
  return Number(text.match(/\d+/)?.[0] ?? 0)
}

test('CP02: credenciales incorrectas muestran un error', async ({ page }) => {
  await page.goto('/login')
  await page.getByLabel('Usuario').fill('vendedor')
  await page.getByLabel('Contraseña').fill('incorrecta')
  await page.getByRole('button', { name: 'Entrar' }).click()
  await expect(page.getByRole('alert')).toHaveText('Usuario o contraseña incorrectos.')
})

test('CP04: el vendedor cobra un ticket y el stock baja', async ({ page }) => {
  await login(page, 'vendedor')
  await expect(page).toHaveURL(/\/vender/)
  const product = 'Arroz extra 1 kg'
  const before = await stockOf(page, product)

  await tile(page, product).click()
  await tile(page, product).click()
  await expect(page.getByLabel('Cantidad')).toHaveText('2')
  await page.getByRole('button', { name: /^Cobrar/ }).click()

  await expect(page.getByText(/Venta registrada/)).toBeVisible()
  await expect.poll(() => stockOf(page, product)).toBe(before - 2)
})

test('El vendedor solo ve la pantalla de venta', async ({ page }) => {
  await login(page, 'vendedor')
  await expect(page.getByRole('navigation', { name: 'Secciones' }).getByRole('link')).toHaveText(['Vender'])
  await page.goto('/inventario')
  await expect(page).toHaveURL(/\/vender/)
})

test('CP05: un pedido en la tienda simulada se confirma con el stock real', async ({ page }) => {
  await page.goto('/tienda')
  await page.getByRole('button', { name: 'Agregar Galleta de soda x6' }).click()
  await page.getByRole('button', { name: 'Hacer pedido' }).click()
  await expect(page.getByText('Pedido confirmado por Bodega San Miguel')).toBeVisible()
  await expect(page.getByRole('region', { name: 'Mis pedidos' }).getByText('Confirmado').first()).toBeVisible()
})

test('RF09: un pedido de al toque aparece en Ventas con su detalle y el stock descontado', async ({ page }) => {
  await page.goto('/tienda')
  await page.getByRole('button', { name: 'Agregar Leche evaporada 400 g' }).click()
  await page.getByRole('button', { name: 'Agregar Leche evaporada 400 g' }).click()
  await page.getByRole('button', { name: 'Hacer pedido' }).click()
  await expect(page.getByText('Pedido confirmado por Bodega San Miguel')).toBeVisible()

  await login(page, 'admin.bodega')
  await page.goto('/ventas?canal=APP')
  await page.locator('.sale-row', { hasText: '2 × Leche evaporada 400 g' }).first().click()
  const receipt = page.locator('.sale-aside .receipt')
  await expect(receipt.getByText('Pedido por al toque')).toBeVisible()
  await expect(receipt.getByText('Leche evaporada 400 g')).toBeVisible()
  await expect(receipt.locator('.receipt-qty')).toHaveText('−2')
  await expect(receipt.locator('.receipt-stock')).toHaveText(/Stock (\d+) → (\d+)/)
  const [, before, after] = (await receipt.locator('.receipt-stock').innerText()).match(/(\d+) → (\d+)/) ?? []
  expect(Number(before) - Number(after)).toBe(2)
})

test.describe('caída simulada', () => {
  // La caída es un estado global del simulador: se deja siempre apagada.
  test.beforeEach(async ({ request }) => { await request.post('/mock/admin/outage', { data: { enabled: false } }) })
  test.afterEach(async ({ request }) => { await request.post('/mock/admin/outage', { data: { enabled: false } }) })

test('CP09/CP10: con la app caída queda pendiente y al reconectar se sincroniza', async ({ page, request }) => {
  await login(page, 'admin.bodega')
  await page.goto('/sincronizacion')
  await page.getByRole('button', { name: 'Simular caída de la app' }).click()
  await expect(page.getByText('App sin conexión (simulada)')).toBeVisible()

  // venta hecha por otra caja mientras la app está caída
  const auth = await request.post('/api/auth/login', { data: { username: 'vendedor', password: seedPassword() } })
  const token = (await auth.json()).accessToken
  const sale = await request.post('/api/sales', {
    headers: { Authorization: `Bearer ${token}`, 'Idempotency-Key': crypto.randomUUID() },
    data: { items: [{ productId: 5, quantity: 1 }] },
  })
  expect(sale.status()).toBe(201)

  await expect(page.getByText(/producto\(s\) con diferencias/)).toBeVisible({ timeout: 15_000 })
  await expect(page.getByText('Reintentando').first()).toBeVisible()

  await page.getByRole('button', { name: 'Reconectar la app' }).click()
  await expect(page.getByText('Todo coincide con la app')).toBeVisible({ timeout: 30_000 })
})
})
