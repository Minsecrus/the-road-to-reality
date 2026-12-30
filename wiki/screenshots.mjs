// Pictures of the built site in a headless browser, for checking it by eye (docs/briefs/wiki.md). No window opens.
//   npm run build && node screenshots.mjs [folder]
import { spawn } from 'node:child_process'
import { mkdirSync } from 'node:fs'
import { chromium } from 'playwright-core'

const out = process.argv[2] || '../run/wiki-shots'
mkdirSync(out, { recursive: true })
const PORT = 4179
const server = spawn(process.execPath, ['node_modules/vitepress/bin/vitepress.js', 'preview', '--port', String(PORT)], { stdio: 'ignore' })
const base = `http://localhost:${PORT}`
for (let i = 0; i < 60; i++) {
  try { await fetch(base); break } catch { await new Promise((r) => setTimeout(r, 250)) }
}
const browser = await chromium.launch({ channel: 'msedge', headless: true })
const problems = []
try {
  for (const [size, width, height] of [['desk', 1440, 900], ['tab', 1024, 768], ['phone', 390, 844]]) {
    for (const scheme of size === 'tab' ? ['light'] : ['light', 'dark']) {
      const context = await browser.newContext({ viewport: { width, height }, colorScheme: scheme, deviceScaleFactor: 1 })
      const page = await context.newPage()
      page.on('pageerror', (e) => problems.push(`${size} ${page.url()}: ${e.message}`))
      page.on('response', (r) => { if (r.status() >= 400) problems.push(`${r.status()} ${r.url()}`) })
      const shot = async (name, path, act) => {
        await page.goto(base + path, { waitUntil: 'networkidle' })
        if (act) await act()
        await page.waitForTimeout(250)
        const wide = await page.evaluate(() => document.documentElement.scrollWidth - innerWidth)
        if (wide > 0) problems.push(`${size} ${path}: ${wide}px too wide`)
        await page.screenshot({ path: `${out}/${name}-${size}-${scheme}.png` })
      }
      await shot('home', '/')
      await shot('items', '/items')
      await shot('filter', '/items', () => page.getByRole('button', { name: '机器', exact: true }).click())
      await shot('search', '/', async () => { await page.getByRole('button', { name: '搜索' }).click(); await page.keyboard.type('铜') })
      await shot('item', '/item/wrought_iron_bar')
      await shot('item2', '/item/wrought_iron_bar', () => page.mouse.wheel(0, 900))
      await shot('machine', '/item/kiln')
      await shot('ore', '/item/malachite_ore')
      await shot('reactions', '/reactions')
      await shot('deposits', '/deposits')
      await shot('guides', '/guide/')
      await shot('guide', '/guide/copper')
      await shot('guide2', '/guide/copper', () => page.mouse.wheel(0, 1200))
      await context.close()
    }
  }
} finally {
  await browser.close()
  server.kill()
}
console.log(problems.length ? [...new Set(problems)].join('\n') : 'no script errors, no missing files, nothing wider than the screen')
