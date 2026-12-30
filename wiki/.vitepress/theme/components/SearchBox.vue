<script setup>
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRouter, withBase } from 'vitepress'
import ItemImage from './ItemImage.vue'
import { data as things } from '../search.data.js'

const emit = defineEmits(['close'])
const router = useRouter()
const query = ref('')
const at = ref(0)
const field = ref(null)
const list = ref(null)
const found = computed(() => {
  const q = query.value.trim().toLowerCase()
  if (!q) return []
  const rank = (t) => (t.name === q ? 0 : t.name.startsWith(q) ? 1 : t.name.includes(q) ? 2 : t.more.includes(q) ? 3 : 9)
  return things.map((t) => [rank(t), t]).filter(([r]) => r < 9).sort((a, b) => a[0] - b[0] || a[1].name.length - b[1].name.length).slice(0, 40).map(([, t]) => t)
})
watch(found, () => { at.value = 0 })

function go(thing) {
  if (!thing) return
  router.go(withBase(thing.link))
  emit('close')
}
function keys(event) {
  if (event.key === 'Escape') emit('close')
  if (event.key === 'Enter' && !event.isComposing) go(found.value[at.value])
  const move = { ArrowDown: 1, ArrowUp: -1 }[event.key]
  if (move && found.value.length) {
    event.preventDefault()
    at.value = (at.value + move + found.value.length) % found.value.length
    nextTick(() => list.value?.querySelector('.on')?.scrollIntoView({ block: 'nearest' }))
  }
}
onMounted(() => { field.value.focus(); document.documentElement.classList.add('still'); window.addEventListener('keydown', keys) })
onUnmounted(() => { document.documentElement.classList.remove('still'); window.removeEventListener('keydown', keys) })
</script>

<template>
  <div class="veil" @click.self="emit('close')">
    <div class="sheet" role="dialog" aria-modal="true" aria-label="搜索">
      <input ref="field" v-model="query" type="search" placeholder="搜索" autocomplete="off" spellcheck="false">
      <ul v-if="found.length" ref="list">
        <li v-for="(t, n) in found" :key="t.link">
          <a :href="withBase(t.link)" :class="{ on: n === at }" @click.prevent="go(t)" @mousemove="at = n">
            <ItemImage v-if="t.icon" :item="t.icon" :size="32" />
            <span :class="{ eq: t.formula }">{{ t.name }}</span>
          </a>
        </li>
      </ul>
      <p v-else-if="query.trim()" class="none">没有找到</p>
    </div>
  </div>
</template>
