const money = new Intl.NumberFormat('es-PE', { style: 'currency', currency: 'PEN' })
const dateTime = new Intl.DateTimeFormat('es-PE', { dateStyle: 'short', timeStyle: 'medium' })
const time = new Intl.DateTimeFormat('es-PE', { timeStyle: 'short' })

export const formatMoney = (value: number | null | undefined) => (value == null ? '—' : money.format(value))
export const formatDateTime = (iso: string | null | undefined) => (iso ? dateTime.format(new Date(iso)) : '—')
export const formatTime = (iso: string | null | undefined) => (iso ? time.format(new Date(iso)) : '—')

/** Tiempo relativo corto en español: "hace 5 s", "hace 3 min". */
export function ago(iso: string | null | undefined, now = Date.now()): string {
  if (!iso) return '—'
  const seconds = Math.max(0, Math.round((now - new Date(iso).getTime()) / 1000))
  if (seconds < 60) return `hace ${seconds} s`
  const minutes = Math.round(seconds / 60)
  if (minutes < 60) return `hace ${minutes} min`
  const hours = Math.round(minutes / 60)
  if (hours < 24) return `hace ${hours} h`
  return formatDateTime(iso)
}
