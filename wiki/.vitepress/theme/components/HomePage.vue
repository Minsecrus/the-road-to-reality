<script setup>
const repository = 'https://github.com/Minsecrus/the-road-to-reality'
</script>

<template>
  <div class="home">
    <section>
      <h1>The Road to Reality</h1>
      <p>Minecraft 1.21.1 的 NeoForge 模组</p>
      <a class="get" :href="`${repository}/releases`">下载</a>
    </section>
    <footer>
      <a href="https://github.com/Minsecrus">Minsecrus</a>
      <a :href="`${repository}/blob/main/LICENSE`">MIT License</a>
    </footer>
  </div>
</template>
