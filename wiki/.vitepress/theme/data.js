import items from '../data/items.json'

/** Everything a picture or a link needs to know about an item. */
export const itemOf = (id) => items[id]
export const linkOf = (item) => (item && item.page ? `/item/${item.slug}` : null)
