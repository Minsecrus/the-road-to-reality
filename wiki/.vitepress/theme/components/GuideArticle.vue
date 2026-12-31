<script setup>
import { computed } from 'vue'
import { useData, useRoute, withBase } from 'vitepress'
import { plainPath } from '../links.js'
import { data } from '../guides.data.js'

const { frontmatter, site } = useData()
const route = useRoute()
const guides = data.flatMap((chapter) => chapter.guides)
const here = computed(() => guides.findIndex((g) => g.url === plainPath(route, site.value.base)))
const next = computed(() => (here.value >= 0 ? guides[here.value + 1] : null))
</script>

<template>
  <article class="guide">
    <h1>{{ frontmatter.title }}</h1>
    <Content />
    <a v-if="next" class="next" :href="withBase(next.url)">{{ next.title }}<svg class="arrow" viewBox="0 0 24 12" aria-hidden="true"><path d="M1 6h21M17 1l5 5-5 5" /></svg></a>
  </article>
</template>
