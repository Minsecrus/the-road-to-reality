import { readFileSync, readdirSync } from 'node:fs'

const root = new URL('../../', import.meta.url)
export default {
  watch: ['../../public/tech-tree.mmd', '../../guide/*.md'],
  load() {
    const source = readFileSync(new URL('public/tech-tree.mmd', root), 'utf8')
    const missing = new Set(readdirSync(new URL('guide/', root))
      .filter(f => f.endsWith('.md') && f !== 'index.md').map(f => f.slice(0, -3)))
    const nodes = {}, edges = [], regions = {}
    let guide
    // A Mermaid comment groups nodes by guide and positions it on the zoomable map.
    for (const line of source.split(/\r?\n/).map(s => s.trim())) {
      if (!line || line === 'flowchart LR') continue
      if (line.startsWith('%% ')) {
        const [, name, x, y] = line.split(' ')
        guide = name
        if (!/^\d+$/.test(x) || !/^\d+$/.test(y)) throw Error('缺少位置 ' + line)
        regions[guide] = { x: Number(x), y: Number(y) }
        if (!missing.has(guide)) throw Error('未知或重复攻略 ' + guide)
        continue
      }
      const match = line.match(/^(\w+)\["(.+)"\]$/)
      if (match) {
        const [, id, label] = match
        if (!guide || id in nodes) throw Error('科技树节点错误 ' + line)
        missing.delete(guide)
        nodes[id] = { id, label, guide }
        continue
      }
      const parts = line.split(/ (-->|-\.->) /)
      if (parts.length < 3) throw Error('科技树语法错误 ' + line)
      for (let i = 2; i < parts.length; i += 2) {
        const from = parts[i-2], to = parts[i]
        if (!nodes[from] || !nodes[to]) throw Error('科技树连线错误 ' + line)
        edges.push({ from, to, optional: parts[i-1] === '-.->' })
      }
    }
    const reached = new Set(['start'])
    for (let n = 0; n !== reached.size;) {
      n = reached.size
      for (const e of edges) if (reached.has(e.from)) reached.add(e.to)
    }
    const detached = Object.keys(nodes).filter(k => !reached.has(k))
    if (missing.size || detached.length) throw Error('科技树缺少攻略或路径 ' + [...missing, ...detached].join(', '))
    // Keep the shortest links that connect every region even when long routes are hidden.
    const routes = new Map()
    for (const e of edges) {
      const from = nodes[e.from].guide, to = nodes[e.to].guide
      if (from === to) continue
      const key = [from, to].sort().join('/')
      const a = regions[from], b = regions[to]
      if (!routes.has(key) || !e.optional) {
        routes.set(key, { from, to, optional: e.optional, length: Math.hypot(a.x-b.x, a.y-b.y) })
      }
    }
    const overview = [...routes.values()].sort((a, b) => a.length - b.length)
    const component = Object.fromEntries(Object.keys(regions).map(id => [id, id]))
    for (const route of overview) {
      const a = component[route.from], b = component[route.to]
      route.visible = a !== b || route.length <= 995
      if (a !== b) for (const id in component) if (component[id] === b) component[id] = a
    }
    return { regions, nodes, edges, overview }
  },
}
