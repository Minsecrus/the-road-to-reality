<script setup>
import { data } from '../reactions.data.js'
const props = defineProps({ id: { type: String, required: true } })
const reaction = data.find((r) => r.id === props.id)
</script>

<template><span class="eq line">{{ reaction.equation }}</span></template>
