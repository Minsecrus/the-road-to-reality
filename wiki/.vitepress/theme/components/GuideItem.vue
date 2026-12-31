<script setup>
import { itemOf } from '../data.js'
import { itemLink } from '../links.js'
import ItemImage from './ItemImage.vue'
// name and look: one item goes by several names when the metal it is made of differs (an iron sword of spring steel)
const props = defineProps({ id: { type: String, required: true }, name: { type: String, default: '' }, look: { type: String, default: '' } })
const item = itemOf(props.id)
const shown = props.look ? { ...item, slug: `look-${props.look}` } : item
</script>

<template><component :is="item.page ? 'a' : 'span'" class="word" :href="itemLink(item)"><ItemImage :item="shown" :size="20" />{{ name || item.name }}</component></template>
