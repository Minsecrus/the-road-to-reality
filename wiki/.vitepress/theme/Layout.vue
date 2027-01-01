<script setup>
import { computed, defineAsyncComponent, onMounted, onUnmounted, ref, watch } from 'vue'
import { useData, useRoute, withBase } from 'vitepress'
import { plainPath } from './links.js'
import SearchBox from './components/SearchBox.vue'
import HomePage from './components/HomePage.vue'
import ItemsPage from './components/ItemsPage.vue'
import ItemPage from './components/ItemPage.vue'
import ReactionsPage from './components/ReactionsPage.vue'
import DepositsPage from './components/DepositsPage.vue'
import GuidesPage from './components/GuidesPage.vue'
import GuideArticle from './components/GuideArticle.vue'

const { frontmatter, isDark, page, site } = useData()
const route = useRoute()
const searching = ref(false)
const TechTree = defineAsyncComponent(() => import('./components/TechTree.vue'))
const sections = [
  { text: '物品', link: '/items', on: (p) => p.startsWith('/item') },
  { text: '反应', link: '/reactions', on: (p) => p.startsWith('/reactions') },
  { text: '矿床', link: '/deposits', on: (p) => p.startsWith('/deposits') },
  { text: '攻略', link: '/guide/', on: (p) => p.startsWith('/guide') },
  { text: '科技树', link: '/tech-tree', on: (p) => p.startsWith('/tech-tree') },
]
const path = computed(() => plainPath(route, site.value.base))
const body = computed(() => ({ home: HomePage, items: ItemsPage, item: ItemPage, reactions: ReactionsPage, deposits: DepositsPage, guides: GuidesPage, tree: TechTree })[frontmatter.value.layout]
  || GuideArticle)

function keys(event) {
  if ((event.key === 'k' && (event.ctrlKey || event.metaKey)) || (event.key === '/' && !/INPUT|TEXTAREA/.test(document.activeElement?.tagName))) {
    event.preventDefault()
    searching.value = true
  }
}
onMounted(() => window.addEventListener('keydown', keys))
onUnmounted(() => window.removeEventListener('keydown', keys))
watch(() => route.path, () => { searching.value = false })
</script>

<template>
  <header class="bar">
    <a class="mark" :href="withBase('/')" aria-label="现实之路">
      <img :src="withBase('/i/bloomery_door.png')" alt="" width="32" height="32">
    </a>
    <nav>
      <a v-for="s in sections" :key="s.link" :href="withBase(s.link)" :class="{ on: s.on(path) }" :aria-current="s.on(path) ? 'page' : undefined">{{ s.text }}</a>
    </nav>
    <div class="tools">
      <button class="find" type="button" aria-label="搜索" @click="searching = true">
        <svg viewBox="0 0 20 20" aria-hidden="true"><circle cx="9" cy="9" r="5.5" /><path d="m13.2 13.2 3.8 3.8" /></svg>
      </button>
      <button class="shade" type="button" :aria-label="isDark ? '浅色' : '深色'" @click="isDark = !isDark">
        <svg viewBox="0 0 20 20" aria-hidden="true"><path class="moon" d="M16 11.6A6.6 6.6 0 0 1 8.4 4a6.6 6.6 0 1 0 7.6 7.6Z" /></svg>
      </button>
    </div>
  </header>
  <main>
    <p v-if="page.isNotFound" class="lost">没有这一页</p>
    <component :is="body" v-else :key="path" />
  </main>
  <SearchBox v-if="searching" @close="searching = false" />
</template>
