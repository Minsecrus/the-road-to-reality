import Layout from './Layout.vue'
import Item from './components/GuideItem.vue'
import Recipe from './components/GuideRecipe.vue'
import Reaction from './components/GuideReaction.vue'
import Books from './components/GuideBooks.vue'
import '@fontsource-variable/noto-sans-sc'
import './style.css'

export default {
  Layout,
  enhanceApp({ app }) {
    app.component('Item', Item)
    app.component('Recipe', Recipe)
    app.component('Reaction', Reaction)
    app.component('Books', Books)
  },
}
