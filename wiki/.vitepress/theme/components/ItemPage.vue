<script setup>
import { computed } from 'vue'
import { useData, withBase } from 'vitepress'
import { itemLink } from '../links.js'
import ItemImage from './ItemImage.vue'
import ItemCard from './ItemCard.vue'
import RecipeGrid from './RecipeGrid.vue'
import StepView from './StepView.vue'

const { params } = useData()
const v = computed(() => params.value.view)
const items = computed(() => params.value.items)
// the same kind of work from several entries goes under one heading
const made = computed(() => {
  const kinds = new Map()
  for (const step of v.value.made) {
    if (!kinds.has(step.title)) kinds.set(step.title, { title: step.title, stations: step.stations, steps: [] })
    kinds.get(step.title).steps.push(step)
  }
  const named = new Set() // each device is named once on the page
  return [...kinds.values()].map((kind) => ({ ...kind, stations: kind.stations.filter((s) => !named.has(s) && named.add(s)) }))
})
// '陶窑：烧成、焙烧、退火' on the page of the kiln is '烧成、焙烧、退火'
const titleOf = (title) => (title === v.value.name ? '用它做' : title.replace(`${v.value.name}：`, ''))
// a station that also stands among the cards below is named there
const cards = computed(() => new Set(v.value.uses))
// a deposit called like the ore itself is not named again: its facts stand here
const own = computed(() => v.value.found.filter((d) => d.name === v.value.name))
const others = computed(() => v.value.found.filter((d) => d.name !== v.value.name))
const gained = computed(() => v.value.hand || v.value.drops.length || v.value.trade != null || v.value.found.length || v.value.signs.length)
</script>

<template>
  <article class="item">
    <header class="top">
      <span class="face"><ItemImage :item="items[v.id]" :size="192" /></span>
      <div>
        <h1>{{ v.name }}</h1>
        <p v-for="line in v.about" :key="line">{{ line }}</p>
      </div>
    </header>

    <section v-if="v.stats">
      <h2>数值</h2>
      <p v-if="v.stats.note">{{ v.stats.note }}</p>
      <table>
        <thead><tr><th v-if="v.stats.rows.length > 1"></th><th v-for="c in v.stats.columns" :key="c">{{ c }}</th></tr></thead>
        <tbody><tr v-for="row in v.stats.rows" :key="row[0]"><td v-for="(cell, n) in v.stats.rows.length > 1 ? row : row.slice(1)" :key="n">{{ cell }}</td></tr></tbody>
      </table>
    </section>

    <section v-if="v.recipes.length">
      <h2>合成</h2>
      <div class="recipes"><RecipeGrid v-for="r in v.recipes" :key="r.id" :recipe="r" :items="items" /></div>
    </section>

    <section v-for="kind in made" :key="kind.title">
      <h2>{{ kind.title }}</h2>
      <p v-if="kind.stations.length" class="places">
        <template v-for="s in kind.stations" :key="s"><a v-if="items[s]?.page && !cards.has(s)" :href="itemLink(items[s])">{{ items[s].name }}</a></template>
      </p>
      <div class="steps"><StepView v-for="s in kind.steps.slice(0, 12)" :key="s.n" :step="s" :items="items" :self="v.id" /></div>
    </section>

    <section v-if="gained">
      <h2>{{ v.found.length || v.signs.length || v.drops.length ? '哪里有' : '怎么得到' }}</h2>
      <p v-if="v.hand"><template v-for="(part, n) in v.hand" :key="n"><a v-if="part.item && items[part.item]?.page" :href="itemLink(items[part.item])">{{ items[part.item].name }}</a><template v-else>{{ part.item ? items[part.item]?.name : part }}</template></template></p>
      <p v-if="v.drops.length">挖<template v-for="(d, n) in v.drops" :key="d"><template v-if="n">、</template><a :href="itemLink(items[d])">{{ items[d].name }}</a></template></p>
      <p v-if="v.trade != null">行商会带来<template v-if="v.trade">（文明 {{ v.trade }} 级以后世上才有人做）</template></p>
      <p v-if="v.signs.length">长在矿上面，底下是<template v-for="(d, n) in v.signs" :key="d.id"><template v-if="n">、</template><a :href="withBase(`/deposits#${d.id}`)">{{ d.name }}</a></template></p>
      <dl v-for="d in own" :key="d.id"><template v-for="[what, value] in d.facts" :key="what"><dt>{{ what }}</dt><dd>{{ value }}</dd></template></dl>
      <div v-if="others.length" class="grid small">
        <ItemCard v-for="d in others" :key="d.id" :item="items[d.icon]" :name="d.name" :note="d.facts[0][1]" :href="`/deposits#${d.id}`" />
      </div>
    </section>

    <section v-for="d in v.does" :key="d.key">
      <h2>{{ titleOf(d.title) }}</h2>
      <div class="steps"><StepView v-for="s in d.steps.slice(0, 24)" :key="s.n" :step="s" :items="items" :here="v.name" /></div>
    </section>

    <section v-if="v.uses.length">
      <h2>用来做</h2>
      <div class="grid small"><ItemCard v-for="id in v.uses" :key="id" :item="items[id]" :href="items[id].page ? `/item/${items[id].slug}` : null" /></div>
    </section>
  </article>
</template>
