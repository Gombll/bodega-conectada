import { useQuery } from '@tanstack/react-query'
import { qs, request } from '../api/http'
import type { CatalogItem } from '../api/types'

/** Catálogo que ve el cliente en la plataforma externa, indexado por SKU. */
export function useAppCatalog(merchantId: number | null, refetchInterval: number | false = false) {
  return useQuery({
    queryKey: ['app-catalog', merchantId],
    queryFn: async () => {
      const items = await request<CatalogItem[]>(`/mock/catalog${qs({ merchantId })}`, { auth: false })
      return new Map(items.map((i) => [`${i.merchantId}:${i.sku}`, i]))
    },
    enabled: merchantId !== null,
    refetchInterval,
  })
}
