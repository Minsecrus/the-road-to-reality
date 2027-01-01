<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { withBase } from 'vitepress'
import { data as chapters } from '../guides.data.js'
import { data } from '../tree.data.js'

const { nodes, edges, regions, overview } = data
const colors = ['#b75f23','#7562bf','#168473','#b54775','#af8514','#3775c4','#649532','#986249']
const groups = {}, points = {}
for (const [i, chapter] of chapters.entries()) {
  for (const g of chapter.guides) {
    const id = g.url.split('/').pop()
    const { x, y } = regions[id]
    const members = Object.values(nodes).filter(n => n.guide === id)
    const group = groups[id] = { ...g, id, label: g.title, color: colors[i],
      x, y }
    // Leave the centre of each region clear for the guide icon.
    members.forEach((n, j) => {
      const a = 2 * Math.PI * j / members.length - Math.PI / 2
      points[n.id] = { ...n, color: group.color, x: group.x + 205*Math.cos(a), y: group.y + 157*Math.sin(a) }
    })
  }
}
const map = ref(), width = ref(1200), height = ref(760)
const cx = ref(3100), cy = ref(1380), k = ref(.21)
const selected = ref(null), hover = ref(null), opened = ref(false), query = ref(''), field = ref()
const detail = computed(() => k.value >= .58)
const matches = computed(() => Object.values(points).filter(n => n.label.includes(query.value.trim()) || groups[n.guide].title.includes(query.value.trim())))
const active = computed(() => hover.value || selected.value)
const links = computed(() => {
  const set = detail.value ? points : groups
  const lines = detail.value ? edges : overview
  return lines.flatMap(e => {
    const a = set[e.from], b = set[e.to]
    const lit = active.value && (a.id === active.value.id || b.id === active.value.id)
    const dx = b.x-a.x, dy = b.y-a.y
    // Long routes are disclosed on hover or selection so they don't cross unrelated labels.
    if (!lit && (detail.value ? a.guide !== b.guide : !e.visible)) return []
    const end = detail.value ? Math.min((b.label.length*8+15)/Math.abs(dx), 21/Math.abs(dy))
      : .98*Math.min(1, 29*iconScale.value/Math.hypot(dx,dy))
    return [{ ...e, lit, color:a.color, path:'M'+a.x+' '+a.y+' L'+(b.x-dx*end)+' '+(b.y-dy*end) }]
  }).sort((a,b) => Number(!!a.lit)-Number(!!b.lit))
})
const related = computed(() => edges.filter(e => e.to === selected.value?.id || e.from === selected.value?.id))
const camera = computed(() => 'translate('+width.value/2+' '+height.value/2+') scale('+k.value+') translate('+-cx.value+' '+-cy.value+')')
const iconScale = computed(() => detail.value ? 1 : Math.min(4.45, 1/k.value))
let observer
function reset() {
  const fit = Math.min(width.value/6160, height.value/2800)
  k.value = width.value < 720 ? .235 : Math.min(.36, Math.max(.165,fit))
  cx.value = width.value < 1010 ? Math.max(groups['stone-age'].x,width.value/2/k.value) : 3100
  cy.value = Math.min(1380, height.value / (2*k.value))
  hover.value = selected.value = null
  opened.value = false
}
function constrain() {
  cx.value = Math.max(0, Math.min(6200, cx.value))
  cy.value = Math.max(0, Math.min(2760, cy.value))
}
function focus(n) {
  cx.value = n.x
  cy.value = n.y
  k.value = n.guide ? 1.12 : Math.max(.72, Math.min(1.15,width.value/630,height.value/510))
  selected.value = n.guide ? n : null
  hover.value = null
  opened.value = false
  query.value = ''
  field.value?.blur()
}
function zoom(amount, x=width.value/2, y=height.value/2) {
  const old = k.value
  const next = Math.max(.13, Math.min(2.5,old*amount))
  cx.value += (x-width.value/2)*(1/old-1/next)
  cy.value += (y-height.value/2)*(1/old-1/next)
  constrain()
  k.value = next
  hover.value = selected.value = null
}
const fingers = new Map()
let moved = false
function down(e) {
  if (e.button) return
  e.preventDefault()
  if (!fingers.size) moved = false
  fingers.set(e.pointerId,e)
  e.target.setPointerCapture(e.pointerId)
  opened.value = false
}
function move(e) {
  const old = fingers.get(e.pointerId)
  if (!old) return
  const other = [...fingers.values()].find(p => p.pointerId !== e.pointerId)
  const dx = e.clientX-old.clientX, dy = e.clientY-old.clientY
  if (!moved && Math.hypot(dx,dy)<4 && !other) return
  moved = true
  if (other) {
    const distance = p => Math.max(1,Math.hypot(p.clientX-other.clientX,p.clientY-other.clientY))
    zoom(distance(e)/distance(old),other.clientX,other.clientY-map.value.getBoundingClientRect().top)
  } else {
    cx.value -= dx/k.value
    cy.value -= dy/k.value
    constrain()
  }
  fingers.set(e.pointerId,e)
}
function up(e) {
  fingers.delete(e.pointerId)
  if (moved || e.type !== 'pointerup') return
  const el = e.target.closest('[data-key]')
  if (el) focus(el.dataset.kind === 'group' ? groups[el.dataset.key] : points[el.dataset.key])
  else selected.value = null
}
function wheel(e) {
  zoom(Math.exp(-e.deltaY*.002),e.clientX,e.clientY-map.value.getBoundingClientRect().top)
}
onMounted(() => {
  observer = new ResizeObserver(() => {
    width.value = map.value.clientWidth
    height.value = map.value.clientHeight
  })
  observer.observe(map.value)
  width.value = map.value.clientWidth
  height.value = map.value.clientHeight
  reset()
})
onUnmounted(() => observer?.disconnect())
</script>

<template>
  <div ref="map" class="map" @keydown.esc="selected = null; opened = false">
    <svg class="world" aria-label="科技树" @wheel.prevent="wheel" @pointerdown="down" @pointermove="move"
      @pointerup="up" @pointercancel="up" @pointerleave="hover=null">
      <defs>
        <marker id="tip" viewBox="0 0 8 8" refX="7" refY="4" markerWidth="6" markerHeight="6" orient="auto">
          <path d="M0 0L8 4L0 8Z" fill="var(--soft)" stroke="none"/>
        </marker>
      </defs>
      <g :transform="camera">
        <path v-for="l in links" :key="l.from+'/'+l.to" :d="l.path" :stroke="l.lit ? l.color : 'var(--soft)'"
          :stroke-width="(l.lit ? 2 : 1.2)/k" :opacity="l.lit ? 1 : active ? .1 : .4"
          :stroke-dasharray="l.optional ? 5/k+' '+4/k : null" marker-end="url(#tip)"/>
        <g v-for="g in groups" :key="g.id" :data-key="g.id" data-kind="group"
          :transform="'translate('+g.x+' '+g.y+') scale('+iconScale+')'"
          tabindex="0" role="button" @keydown.enter="focus(g)" @mouseenter="!detail && (hover=g)" @mouseleave="hover=null">
          <circle r="27" fill="var(--paper)"/>
          <image :href="withBase('/i/'+g.icon.slug+'.png')" x="-21" y="-21" width="42" height="42"
            :style="{imageRendering:g.icon.px<=32 ? 'pixelated' : 'auto'}"/>
          <text y="42" :font-size="g.label.length>8 ? 12.5 : 15">{{ g.label }}</text>
        </g>
        <template v-if="detail">
          <g v-for="n in points" :key="n.id" :data-key="n.id" :transform="'translate('+n.x+' '+n.y+')'"
            tabindex="0" role="button" @keydown.enter="focus(n)" @mouseenter="hover=n" @mouseleave="hover=null">
            <rect :x="-n.label.length*8-11" y="-18" :width="n.label.length*16+22" height="36" rx="12"
              :stroke="n.color" :stroke-width="n.id===active?.id ? 3 : 1.3" fill="var(--paper)"/>
            <text y="5" font-size="15">{{ n.label }}</text>
          </g>
        </template>
      </g>
    </svg>
    <div v-if="selected" class="info">
      <a :href="withBase(groups[selected.guide].url)">{{ selected.label }} ↗</a>
      <button v-for="e in related" :key="e.from+e.to" @click="focus(points[e.from===selected.id ? e.to : e.from])">
        {{ e.from===selected.id ? '→ '+points[e.to].label : '← '+points[e.from].label }}
      </button>
    </div>
    <div class="tools">
      <button v-if="detail || selected" aria-label="返回全图" title="返回全图" @click="reset">↖</button>
      <button aria-label="科技树选项" @click="opened=!opened">•••</button>
      <div v-if="opened" class="menu">
        <input ref="field" v-model="query" type="search" placeholder="查找工艺" @keydown.enter="!$event.isComposing && query && matches.length && focus(matches[0])">
        <template v-if="query">
          <button v-for="n in matches" :key="n.id" @click="focus(n)">{{ n.label }}</button>
          <span v-if="!matches.length">没有匹配的工艺</span>
        </template>
        <template v-else>
          <button @click="reset">重置视图</button>
          <button @click="zoom(1.4)">放大</button>
          <button @click="zoom(1/1.4)">缩小</button>
          <a :href="withBase('/tech-tree.mmd')" download>下载 Mermaid</a>
        </template>
      </div>
    </div>
  </div>
</template>

<style scoped>
.map { position:fixed; inset:var(--bar) 0 0; background:var(--paper) }
.world { width:100%; height:100%; touch-action:none; user-select:none; cursor:grab; display:block; stroke:none }
.world:active { cursor:grabbing }
[data-key] { cursor:pointer }
[data-key]:focus:not(:focus-visible) { outline:none }
text { fill:var(--ink); text-anchor:middle; font-weight:550; stroke:var(--paper); stroke-width:5px; paint-order:stroke }
[data-key]:hover text { font-weight:750 }
.tools { position:absolute; right:16px; bottom:12px; gap:6px }
.tools>button { font-size:17px; background:var(--face); width:38px; height:38px; border-radius:50% }
.menu,.info { position:absolute; background:var(--paper); border-radius:14px; padding:10px; box-shadow:0 3px 24px #0002; font-size:14px; max-height:40dvh; overflow:auto }
.menu { right:0; bottom:46px; width:195px }
.menu>* { display:block; width:100%; padding:6px 10px; text-align:left }
.menu input { background:var(--face); border-radius:8px; margin-bottom:4px }
.info { bottom:14px; left:14px; max-width:min(460px,100% - 120px); display:flex; align-items:center; flex-wrap:wrap; gap:4px }
.info a { padding:2px 8px; font-weight:650 }
.info button { padding:2px 8px; color:var(--soft) }
button:hover,a:hover { background:var(--face-over); border-radius:8px }
@media(max-width:720px) {
  .map { bottom:calc(60px + env(safe-area-inset-bottom)) }
}
</style>
