import { readFileSync } from 'node:fs'

const read = (name) => JSON.parse(readFileSync(new URL(`../data/${name}.json`, import.meta.url), 'utf8'))
const GROUPS = ['工具', '武器与盔甲', '机器', '零件', '容器与管道', '矿石与岩石', '材料', '建材', '种植与食物', '聚落', '植物与地貌']

/** The cards of the front page: names, pictures and groups, nothing else. */
export default {
  watch: ['../data/pages.json'],
  load() {
    const items = read('items')
    const collator = new Intl.Collator('zh-CN')
    const list = read('pages').map((p) => ({ slug: p.slug, name: p.name, group: p.group, px: items[p.id].px }))
    list.sort((a, b) => GROUPS.indexOf(a.group) - GROUPS.indexOf(b.group) || collator.compare(a.name, b.name))
    return { groups: GROUPS.filter((g) => list.some((i) => i.group === g)), items: list }
  },
}
