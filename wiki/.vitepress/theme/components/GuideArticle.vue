<script setup>
import { computed } from 'vue'
import { useData, useRoute } from 'vitepress'
import { data } from '../guides.data.js'

const { frontmatter } = useData()
const route = useRoute()
const here = computed(() => data.findIndex((g) => g.url === route.path.replace(/\.html$/, '')))
const next = computed(() => (here.value >= 0 ? data[here.value + 1] : null))
</script>

<template>
  <article class="guide">
    <h1>{{ frontmatter.title }}</h1>
    <Content />
    <a v-if="next" class="next" :href="next.url">{{ next.title }}<svg class="arrow" viewBox="0 0 24 12" aria-hidden="true"><path d="M1 6h21M17 1l5 5-5 5" /></svg></a>
  </article>
</template>
