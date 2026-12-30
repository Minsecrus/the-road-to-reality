<script setup>
import { withBase } from 'vitepress'
import ItemImage from './ItemImage.vue'
defineProps({ item: { type: Object, required: true }, href: { type: String, default: null }, name: { type: String, default: null }, note: { type: String, default: null } })
</script>

<template>
  <component :is="href ? 'a' : 'div'" class="card" :href="href && withBase(href)">
    <span class="face"><ItemImage :item="item" :size="96" /></span>
    <span class="name">{{ name || item.name }}</span>
    <span v-if="note" class="note">{{ note }}</span>
  </component>
</template>
