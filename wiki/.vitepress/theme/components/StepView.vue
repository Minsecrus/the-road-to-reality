<script setup>
import SlotView from './SlotView.vue'
defineProps({ step: { type: Object, required: true }, items: { type: Object, required: true }, self: { type: String, default: null }, here: { type: String, default: null } })
const lines = (step, here) => step.lines.filter((line) => line !== here).map((line) => (here && line.startsWith(here) ? line.slice(here.length) : line))
const others = (slots, self) => slots.filter((s) => !s.items.includes(self))
</script>

<template>
  <div class="step">
    <div v-if="step.in.length || others(step.out, self).length" class="flow">
      <SlotView v-for="(s, n) in step.in" :key="`i${n}`" :ids="s.items" :items="items" :count="s.count" />
      <template v-if="others(step.out, self).length">
        <svg v-if="step.in.length" class="arrow" viewBox="0 0 24 12" aria-hidden="true"><path d="M1 6h21M17 1l5 5-5 5" /></svg>
        <SlotView v-for="(s, n) in others(step.out, self)" :key="`o${n}`" :ids="s.items" :items="items" :count="s.count" />
      </template>
    </div>
    <ul v-if="lines(step, here).length"><li v-for="line in lines(step, here)" :key="line">{{ line }}</li></ul>
  </div>
</template>
