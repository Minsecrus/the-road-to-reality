<script setup>
import { itemOf } from '../data.js'
import ItemImage from './ItemImage.vue'
const props = defineProps({ id: { type: String, required: true } })
const item = itemOf(props.id)
</script>

<template><component :is="item.page ? 'a' : 'span'" class="word" :href="item.page ? `/item/${item.slug}` : null"><ItemImage :item="item" :size="20" />{{ item.name }}</component></template>
