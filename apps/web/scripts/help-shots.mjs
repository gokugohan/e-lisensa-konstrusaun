// Copies the screenshots taken by the browser test (npm run e2e) to the API's help folder, where the role manuals
// (help pages and their PDFs) use them.
// Run after the e2e test: npm run help:shots. The screenshots show demo data only (dev stack, SPECIMEN documents).
import fs from 'node:fs'
import path from 'node:path'

const from = path.resolve('test-results/journey')
const to = path.resolve('../../services/api/src/main/resources/help/img')
if (!fs.existsSync(from)) {
  console.error('No screenshots: run `npm run e2e` first (full stack running).')
  process.exit(1)
}
fs.mkdirSync(to, { recursive: true })
let n = 0
for (const f of fs.readdirSync(from)) {
  if (!f.endsWith('.png')) continue
  fs.copyFileSync(path.join(from, f), path.join(to, f))
  n++
}
console.log(`${n} screenshots copied to ${to} (rebuild the API to use them)`)
