<script setup>
import { data } from '../guides.data.js'
import ItemCard from './ItemCard.vue'
</script>

<template>
  <section v-for="chapter in data" :key="chapter.title" class="chapter">
    <h2>{{ chapter.title }}</h2>
    <div class="grid wide">
      <ItemCard v-for="g in chapter.guides" :key="g.url" :item="g.icon" :name="g.title" :href="g.url" />
    </div>
  </section>
</template>
