import { useBranding } from '@/lib/branding'
import { cn } from '@/lib/utils'

/** The logo and name from General settings (ADR 0031). `tone` picks the text colours for a light or navy surface. */
export function Brand({ compact = false, tone = 'light', size = 40 }: { compact?: boolean; tone?: 'light' | 'navy'; size?: number }) {
  const { appName, orgLine, logoUrl } = useBranding()
  return (
    <span className="flex min-w-0 items-center gap-3">
      <img src={logoUrl} alt="" width={size} height={size} className="shrink-0 rounded-full object-contain" style={{ width: size, height: size }} />
      {!compact && (
        <span className="grid min-w-0 leading-tight">
          <span className="truncate text-lg font-semibold tracking-tight">{appName}</span>
          <span className={cn('truncate text-[11px] uppercase tracking-wider', tone === 'navy' ? 'text-sidebar-muted' : 'text-muted-foreground')}>{orgLine}</span>
        </span>
      )}
    </span>
  )
}
