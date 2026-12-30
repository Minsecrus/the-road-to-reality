<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { data } from '../items.data.js'
import ItemCard from './ItemCard.vue'

const group = ref('')
const shown = computed(() => (group.value ? data.items.filter((i) => i.group === group.value) : data.items))
const many = ref(72)
const end = ref(null)
onMounted(() => {
  const asked = decodeURIComponent(location.hash.slice(1))
  if (data.groups.includes(asked)) group.value = asked
  new IntersectionObserver(([e]) => { if (e.isIntersecting && many.value < shown.value.length) many.value += 72 }, { rootMargin: '1200px' }).observe(end.value)
})
watch(group, (now) => {
  many.value = 72
  window.scrollTo(0, 0)
  history.replaceState(history.state, '', now ? `#${encodeURIComponent(now)}` : location.pathname)
})
</script>

<template>
  <div class="chips" role="group" aria-label="种类">
    <button v-for="g in data.groups" :key="g" type="button" :aria-pressed="g === group" @click="group = g === group ? '' : g">{{ g }}</button>
  </div>
  <div class="grid">
    <ItemCard v-for="i in shown.slice(0, many)" :key="i.slug" :item="i" :href="`/item/${i.slug}`" />
  </div>
  <div ref="end" />
</template>
