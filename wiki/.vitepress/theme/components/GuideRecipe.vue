<script setup>
import recipes from '../../data/recipes.json'
import items from '../../data/items.json'
import RecipeGrid from './RecipeGrid.vue'
const props = defineProps({ id: { type: String, required: true } })
const recipe = recipes[props.id.replace(/^trtr:/, '')]
</script>

<template><RecipeGrid :recipe="recipe" :items="items" result /></template>
