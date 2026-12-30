import { readFileSync } from 'node:fs'

const read = (name) => JSON.parse(readFileSync(new URL(`../.vitepress/data/${name}.json`, import.meta.url), 'utf8'))

/** One page per item, with only the data that page shows. */
export default {
  paths() {
    const items = read('items'), recipes = read('recipes'), steps = read('steps'), categories = read('categories')
    const deposits = Object.fromEntries(read('deposits').map((d) => [d.id, d]))
    return read('pages').map((page) => {
      const step = (n) => ({ ...steps[n], title: categories[steps[n].category].title, stations: categories[steps[n].category].stations.filter((s) => s !== page.id) })
      const uses = [...new Set([...page.used_recipes.map((r) => recipes[r].out), ...page.used.flatMap((n) => steps[n].out.flatMap((slot) => slot.items.slice(0, 1)))])]
        .filter((id) => id !== page.id)
      const view = {
        ...page,
        recipes: page.recipes.map((r) => recipes[r]),
        made: page.made.map(step),
        found: page.found.map((d) => ({ id: d, name: deposits[d].name, facts: deposits[d].facts, icon: deposits[d].icon })),
        signs: page.signs.map((d) => ({ id: d, name: deposits[d].name, icon: deposits[d].icon })),
        does: page.does.map((key) => ({ key, title: categories[key].title, steps: steps.filter((s) => s.category === key).map((s) => s.n) })),
        uses,
      }
      delete view.used; delete view.used_recipes
      // only the items this page names travel with it
      const text = JSON.stringify(view) + view.does.map((d) => JSON.stringify(d.steps.map((n) => steps[n]))).join('')
      view.does = view.does.map((d) => ({ ...d, steps: d.steps.map((n) => steps[n]) }))
      const names = {}
      for (const [, id] of text.matchAll(/"((?:trtr|minecraft):[a-z0-9_/]+)"/g)) if (items[id]) names[id] = items[id]
      names[page.id] = items[page.id]
      return { params: { id: page.slug, title: page.name, view, items: names } }
    })
  },
}
