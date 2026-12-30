<script setup>
import { itemOf } from '../data.js'
import { itemLink } from '../links.js'
import ItemImage from './ItemImage.vue'
const props = defineProps({ id: { type: String, required: true } })
const item = itemOf(props.id)
</script>

<template><component :is="item.page ? 'a' : 'span'" class="word" :href="itemLink(item)"><ItemImage :item="item" :size="20" />{{ item.name }}</component></template>
