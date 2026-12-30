import { createContentLoader } from 'vitepress'
import { readFileSync } from 'node:fs'

const read = (name) => JSON.parse(readFileSync(new URL(`../data/${name}.json`, import.meta.url), 'utf8'))
const SUB = '₀₁₂₃₄₅₆₇₈₉'

/** Everything the search box finds: items, guides, deposits and reactions. */
export default createContentLoader('guide/*.md', {
  transform(pages) {
    const items = read('items')
    const icon = (id) => ({ slug: items[id].slug, px: items[id].px })
    return [
      ...pages.filter((p) => p.frontmatter.order != null).map((p) => ({ name: p.frontmatter.title, more: '', link: p.url, icon: icon(p.frontmatter.icon) })),
      ...read('pages').map((p) => ({ name: p.name, more: '', link: `/item/${p.slug}`, icon: icon(p.id) })),
      ...read('deposits').map((d) => ({ name: d.name, more: '', link: `/deposits#${d.id}`, icon: icon(d.icon) })),
      ...read('reactions').map((r) => ({ name: r.equation, formula: true, link: `/reactions#${r.id}`,
        more: (r.name + ' ' + r.equation.replace(/[₀-₉]/g, (c) => SUB.indexOf(c))).toLowerCase() })),
    ]
  },
})
