<script setup>
import books from '../../data/books.json'
</script>

<template>
  <table>
    <thead><tr><th>书</th><th>你做成过</th><th>一级一级要几架书</th><th>最高一级抄几天</th><th>学堂里谁照着学</th></tr></thead>
    <tbody>
      <tr v-for="book in books" :key="book.name">
        <td>{{ book.name }}</td><td>{{ book.deeds.join('；') }}</td><td>{{ book.shelves.join('、') }}</td><td>{{ book.days }}</td><td>{{ book.readBy.join('、') }}</td>
      </tr>
    </tbody>
  </table>
</template>
