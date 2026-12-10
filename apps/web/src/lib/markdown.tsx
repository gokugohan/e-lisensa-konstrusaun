import { Fragment, type ReactNode } from 'react'
import { helpImageUrl } from '@/lib/help'

/**
 * A small Markdown renderer for the help pages (headings, paragraphs, lists, notes, tables, images, bold, italic,
 * code, links). It builds React elements only (never raw HTML), so the help files cannot inject markup.
 */
export function Markdown({ source }: { source: string }) {
  return <div className="grid gap-4 text-sm leading-relaxed">{blocks(source)}</div>
}

function inline(text: string, key = 0): ReactNode[] {
  const out: ReactNode[] = []
  const re = /(\*\*([^*]+)\*\*|\*([^*]+)\*|`([^`]+)`|\[([^\]]+)\]\(([^)]+)\))/g
  let last = 0
  let m: RegExpExecArray | null
  let i = 0
  while ((m = re.exec(text))) {
    if (m.index > last) out.push(text.slice(last, m.index))
    const k = `${key}-${i++}`
    if (m[2]) out.push(<strong key={k}>{m[2]}</strong>)
    else if (m[3]) out.push(<em key={k}>{m[3]}</em>)
    else if (m[4]) out.push(<code key={k} className="rounded bg-muted px-1 font-mono text-xs">{m[4]}</code>)
    else if (m[5]) {
      const href = m[6]
      const safe = href.startsWith('/') || href.startsWith('https://') ? href : '#'
      out.push(<a key={k} href={safe} className="underline underline-offset-4">{m[5]}</a>)
    }
    last = m.index + m[0].length
  }
  if (last < text.length) out.push(text.slice(last))
  return out
}

function blocks(source: string): ReactNode[] {
  const lines = source.replace(/\r\n/g, '\n').split('\n')
  const out: ReactNode[] = []
  let i = 0
  let n = 0
  while (i < lines.length) {
    const line = lines[i]
    const k = n++
    if (!line.trim()) { i++; continue }
    const h = /^(#{1,3}) (.*)$/.exec(line)
    if (h) {
      const level = h[1].length
      const cls = level === 1 ? 'text-2xl font-semibold tracking-tight' : level === 2 ? 'mt-2 text-lg font-semibold' : 'font-semibold'
      out.push(level === 1 ? <h1 key={k} className={cls}>{inline(h[2])}</h1>
        : level === 2 ? <h2 key={k} className={cls}>{inline(h[2])}</h2> : <h3 key={k} className={cls}>{inline(h[2])}</h3>)
      i++
      continue
    }
    const img = /^!\[([^\]]*)\]\(([^)]+)\)$/.exec(line.trim())
    if (img) {
      const src = img[2].startsWith('/') || img[2].startsWith('img/') ? helpImageUrl(img[2]) : ''
      out.push(
        <a key={k} href={src} target="_blank" rel="noreferrer" className="block">
          <img src={src} alt={img[1]} loading="lazy" className="max-h-96 w-full rounded-md border object-cover object-top" />
          <span className="mt-1 block text-xs text-muted-foreground">{img[1]}</span>
        </a>,
      )
      i++
      continue
    }
    if (line.startsWith('>')) {
      const body: string[] = []
      while (i < lines.length && lines[i].startsWith('>')) body.push(lines[i++].replace(/^>\s?/, ''))
      out.push(<div key={k} className="rounded-md border-l-4 border-primary bg-muted/50 p-3">{inline(body.join(' '), k)}</div>)
      continue
    }
    if (line.startsWith('|')) {
      const rows: string[][] = []
      while (i < lines.length && lines[i].startsWith('|')) {
        const cells = lines[i++].trim().replace(/^\||\|$/g, '').split('|').map((c) => c.trim())
        if (!cells.every((c) => /^-+$/.test(c))) rows.push(cells)
      }
      const [head, ...body] = rows
      out.push(
        <div key={k} className="overflow-x-auto">
          <table className="w-full border-collapse text-left text-sm">
            <thead><tr>{head.map((c, j) => <th key={j} className="border-b p-2 font-medium">{inline(c, j)}</th>)}</tr></thead>
            <tbody>{body.map((r, ri) => <tr key={ri}>{r.map((c, j) => <td key={j} className="border-b p-2 align-top">{inline(c, j)}</td>)}</tr>)}</tbody>
          </table>
        </div>,
      )
      continue
    }
    const ordered = /^\d+\. /.test(line)
    if (ordered || line.startsWith('- ')) {
      const items: string[] = []
      while (i < lines.length && (ordered ? /^\d+\. /.test(lines[i]) : lines[i].startsWith('- '))) {
        items.push(lines[i++].replace(ordered ? /^\d+\. / : /^- /, ''))
      }
      const li = items.map((t, j) => <li key={j}>{inline(t, j)}</li>)
      out.push(ordered ? <ol key={k} className="grid list-decimal gap-1 pl-6">{li}</ol> : <ul key={k} className="grid list-disc gap-1 pl-6">{li}</ul>)
      continue
    }
    const para: string[] = []
    while (i < lines.length && lines[i].trim() && !/^(#|>|\||- |\d+\. |!\[)/.test(lines[i])) para.push(lines[i++])
    out.push(<p key={k}>{inline(para.join(' '), k).map((x, j) => <Fragment key={j}>{x}</Fragment>)}</p>)
  }
  return out
}
