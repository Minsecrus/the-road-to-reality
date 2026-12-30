import { readFileSync } from 'node:fs'

const read = (name) => JSON.parse(readFileSync(new URL(`../data/${name}.json`, import.meta.url), 'utf8'))
export default {
  watch: ['../data/deposits.json'],
  load() {
    const items = read('items')
    const names = {}
    const deposits = read('deposits')
    for (const [, id] of JSON.stringify(deposits).matchAll(/"((?:trtr|minecraft):[a-z0-9_]+)"/g)) names[id] = items[id]
    return { deposits, items: names }
  },
}
