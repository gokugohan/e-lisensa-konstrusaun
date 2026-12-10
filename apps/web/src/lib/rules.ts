import { useQuery } from '@tanstack/react-query'
import { api, type ApplicationView } from '@/lib/api'

/**
 * The legal settings of a case (ADR 0016): the version frozen at submission, or the current one for a draft.
 * The server enforces them; screens use them only to offer the right actions.
 */
export function useCaseRules(a: Pick<ApplicationView, 'rulesVersion'>) {
  const v = a.rulesVersion
  return useQuery({
    queryKey: ['rules', v ?? 'current'],
    queryFn: () => (v == null ? api.rules() : api.rulesVersion(v)),
    staleTime: v == null ? 60_000 : Infinity, // a frozen version never changes
  }).data?.settings
}
