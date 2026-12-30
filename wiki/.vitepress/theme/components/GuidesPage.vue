<script setup>
import { data } from '../guides.data.js'
import ItemCard from './ItemCard.vue'
</script>

<template>
  <div class="grid wide">
    <ItemCard v-for="g in data" :key="g.url" :item="g.icon" :name="g.title" :href="g.url" />
  </div>
</template>
