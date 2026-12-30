<script setup>
import SlotView from './SlotView.vue'
defineProps({ recipe: { type: Object, required: true }, items: { type: Object, required: true }, result: Boolean })
</script>

<template>
  <div class="recipe">
    <div v-if="recipe.grid" class="cells" :style="{ '--across': recipe.grid[0].length }">
      <SlotView v-for="(ids, n) in recipe.grid.flat()" :key="n" :ids="ids" :items="items" />
    </div>
    <div v-else class="cells" style="--across: 1"><SlotView :ids="recipe.cook" :items="items" /></div>
    <p class="how">
      <template v-if="recipe.cook">篝火 {{ recipe.seconds }} 秒</template>
      <template v-else-if="recipe.loose && recipe.grid.flat().filter((c) => c.length).length > 1">随便摆</template>
      <template v-if="!result && recipe.count > 1">{{ recipe.cook || recipe.loose ? '，' : '' }}一次 {{ recipe.count }} 个</template>
    </p>
    <SlotView v-if="result" class="out" :ids="[recipe.out]" :items="items" :count="recipe.count" />
  </div>
</template>
