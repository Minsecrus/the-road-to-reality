import { createContentLoader } from 'vitepress'
import { readFileSync } from 'node:fs'

const items = JSON.parse(readFileSync(new URL('../data/items.json', import.meta.url), 'utf8'))
export default createContentLoader('guide/*.md', {
  transform: (pages) => pages.filter((p) => p.frontmatter.order != null).sort((a, b) => a.frontmatter.order - b.frontmatter.order)
    .map((p) => ({ url: p.url, title: p.frontmatter.title, icon: items[p.frontmatter.icon] })),
})
