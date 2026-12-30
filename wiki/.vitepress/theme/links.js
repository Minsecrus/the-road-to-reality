import { withBase } from 'vitepress'

/** Address of an item's page, or null when it has none. The site may stand under a folder (WIKI_BASE). */
export const itemLink = (item) => (item?.page ? withBase(`/item/${item.slug}`) : null)

/** The path of a route without that folder and without .html, as the pages are named in the data. */
export function plainPath(route, base) {
  const path = route.path.replace(/\.html$/, '')
  return path.startsWith(base) ? `/${path.slice(base.length)}` : path
}
