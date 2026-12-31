import { createContentLoader } from 'vitepress'
import { readFileSync } from 'node:fs'

const items = JSON.parse(readFileSync(new URL('../data/items.json', import.meta.url), 'utf8'))
// The hundreds of a page's `order` name its chapter.
const chapters = ['石器到铁器', '矿山与运输', '动力与钢铁', '化工与石油', '电力', '电子', '放射性与核能', '生活与安全']
export default createContentLoader('guide/*.md', {
  transform: (pages) => {
    const guides = pages.filter((p) => p.frontmatter.order != null).sort((a, b) => a.frontmatter.order - b.frontmatter.order)
    return chapters.map((title, i) => ({
      title,
      guides: guides.filter((p) => Math.floor(p.frontmatter.order / 100) === i)
        .map((p) => ({ url: p.url, title: p.frontmatter.title, icon: items[p.frontmatter.icon] })),
    }))
  },
})
