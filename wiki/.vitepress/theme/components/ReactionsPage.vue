<script setup>
import { data } from '../reactions.data.js'
</script>

<template>
  <ul class="reactions">
    <li v-for="r in data" :id="r.id" :key="r.id">
      <p class="eq">{{ r.equation }}</p>
      <p v-if="r.name" class="what">{{ r.name }}</p>
      <p v-for="line in r.lines" :key="line" class="when">{{ line }}</p>
    </li>
  </ul>
</template>
