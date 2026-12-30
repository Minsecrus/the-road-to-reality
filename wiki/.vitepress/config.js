import { existsSync, readFileSync, readdirSync } from 'node:fs'
import { defineConfig } from 'vitepress'

const file = (path) => new URL(path, import.meta.url)
if (!existsSync(file('./data/pages.json'))) {
  throw new Error('没有数据：先在仓库根目录运行 ./gradlew.bat runGameTestServer，再在 wiki 里运行 npm run data')
}
const data = (name) => JSON.parse(readFileSync(file(`./data/${name}.json`), 'utf8'))

// Guides name items, recipes and reactions by id; a wrong id stops the build and says where it is.
const known = { Item: data('items'), Recipe: data('recipes'), Reaction: Object.fromEntries(data('reactions').map((r) => [r.id, r])) }
const wrong = []
function checkIds(source, where) {
  for (const [, tag, id] of source.matchAll(/<(Item|Recipe|Reaction)\s+id="([^"]+)"/g)) {
    const key = tag === 'Recipe' ? id.replace(/^trtr:/, '') : id
    if (!known[tag][key]) wrong.push(`${where}: <${tag} id="${id}" /> 不存在`)
  }
  const icon = source.match(/^icon:\s*(\S+)/m)
  if (icon && !known.Item[icon[1]]) wrong.push(`${where}: icon ${icon[1]} 不存在`)
}
for (const name of readdirSync(file('../guide')).filter((f) => f.endsWith('.md') && f !== 'index.md')) {
  checkIds(readFileSync(file(`../guide/${name}`), 'utf8'), `guide/${name}`)
}
if (wrong.length) throw new Error(`攻略里有写错的 id：\n${wrong.join('\n')}`)

const base = process.env.WIKI_BASE || '/' // GitHub Pages serves the site under /<repository>/

export default defineConfig({
  base,
  lang: 'zh-CN',
  title: '现实之路',
  titleTemplate: ':title · 现实之路',
  cleanUrls: true,
  // item pages are made from one file: each takes its item's name as its title
  transformPageData: (page) => (page.params?.title ? { title: page.params.title } : undefined),
  appearance: true,
  head: [
    ['link', { rel: 'icon', href: `${base}i/bloomery_door.png` }],
    ['meta', { name: 'viewport', content: 'width=device-width, initial-scale=1, viewport-fit=cover' }],
  ],
  markdown: { headers: false, anchor: { permalink: false } },
  vite: { build: { chunkSizeWarningLimit: 1500 } },
})
