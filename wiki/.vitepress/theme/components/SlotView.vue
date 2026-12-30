<script setup>
import { onMounted, onUnmounted, ref } from 'vue'
import { itemLink } from '../links.js'
import ItemImage from './ItemImage.vue'

const props = defineProps({ ids: { type: Array, required: true }, items: { type: Object, required: true }, count: { type: Number, default: 1 } })
const turn = ref(0)
let timer
onMounted(() => { if (props.ids.length > 1) timer = setInterval(() => { turn.value = (turn.value + 1) % props.ids.length }, 1600) })
onUnmounted(() => clearInterval(timer))
</script>

<template>
  <span v-if="!ids.length" class="slot" />
  <component :is="items[ids[turn]].page ? 'a' : 'span'" v-else class="slot" :href="itemLink(items[ids[turn]])" :title="items[ids[turn]].name">
    <ItemImage :item="items[ids[turn]]" :size="40" :alt="items[ids[turn]].name" />
    <span v-if="count > 1" class="count">{{ count }}</span>
  </component>
</template>
