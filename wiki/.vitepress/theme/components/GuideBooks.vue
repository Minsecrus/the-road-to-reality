<script setup>
import books from '../../data/books.json'
const LEVELS = ['I', 'II', 'III', 'IV', 'V', 'VI', 'VII', 'VIII', 'IX', 'X']
// Shelves by level; levels that need the same number stand together: "I 1、II 6、III 12、IV V 15".
const shelves = (book) => {
  if (book.shelves.length === 1) return `${book.shelves[0]}`
  const groups = []
  book.shelves.forEach((need, i) => {
    const last = groups[groups.length - 1]
    if (last && last.need === need) last.levels.push(LEVELS[i])
    else groups.push({ need, levels: [LEVELS[i]] })
  })
  return groups.map((g) => `${g.levels.join(' ')}：${g.need}`).join('，')
}
</script>

<template>
  <table>
    <thead><tr><th>书</th><th>你做成过</th><th>要几架书</th><th>最高一级抄几天</th><th>学堂里谁照着学</th></tr></thead>
    <tbody>
      <tr v-for="book in books" :key="book.name">
        <td>{{ book.name }}</td><td>{{ book.deeds.join('；') }}</td><td>{{ shelves(book) }}</td><td>{{ book.days }}</td><td>{{ book.readBy.join('、') }}</td>
      </tr>
    </tbody>
  </table>
</template>
