import { readFileSync } from 'node:fs'

export default {
  watch: ['../data/reactions.json'],
  load: () => JSON.parse(readFileSync(new URL('../data/reactions.json', import.meta.url), 'utf8')),
}
