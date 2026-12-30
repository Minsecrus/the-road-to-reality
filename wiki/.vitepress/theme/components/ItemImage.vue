<script setup>
import { withBase } from 'vitepress'
defineProps({ item: { type: Object, required: true }, size: { type: Number, default: 48 }, alt: { type: String, default: '' } })
</script>

<template>
  <img v-if="item.slug" class="pic" :class="{ flat: item.px <= 32 }" :src="withBase(`/i/${item.slug}.png`)" :alt="alt" :width="size" :height="size" loading="lazy" decoding="async">
</template>
