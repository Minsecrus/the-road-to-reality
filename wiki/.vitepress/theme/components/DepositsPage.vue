<script setup>
import { data } from '../deposits.data.js'
import ItemImage from './ItemImage.vue'
const { deposits, items } = data
// a deposit named like its only ore is named once, by the ore
const same = (d) => d.zones.length === 1 && d.zones[0].items.some((ore) => items[ore].name === d.name)
</script>

<template>
  <div class="deposits">
    <article v-for="d in deposits" :id="d.id" :key="d.id" class="deposit" :class="{ single: same(d) }">
      <h2 v-if="!same(d)">{{ d.name }}</h2>
      <ol class="zones">
        <li v-for="(z, n) in d.zones" :key="n">
          <a v-for="ore in z.items" :key="ore" :href="items[ore].page ? `/item/${items[ore].slug}` : null"><ItemImage :item="items[ore]" :size="40" />{{ items[ore].name }}</a>
          <span v-if="z.depth" class="depth">{{ z.depth }}</span>
        </li>
      </ol>
      <dl>
        <template v-for="[what, value] in d.facts" :key="what"><dt>{{ what }}</dt><dd>{{ value }}</dd></template>
        <template v-if="d.signs.length || d.river">
          <dt>地表</dt>
          <dd>
            <p v-for="s in d.signs" :key="s.item"><a :href="items[s.item].page ? `/item/${items[s.item].slug}` : null">{{ items[s.item].name }}</a>，{{ s.near }}</p>
            <p v-if="d.river">{{ d.river }}</p>
          </dd>
        </template>
        <template v-if="d.beside.length">
          <dt>挨着</dt>
          <dd><template v-for="(b, n) in d.beside" :key="b"><template v-if="n">、</template><a :href="items[b].page ? `/item/${items[b].slug}` : null">{{ items[b].name }}</a></template></dd>
        </template>
      </dl>
    </article>
  </div>
</template>
