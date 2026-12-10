import { readFile, writeFile } from 'node:fs/promises'
import { resolve } from 'node:path'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'
import { defineConfig, type Plugin } from 'vite'

function inlineBuildAssets(): Plugin {
  let outputDirectory = ''

  return {
    name: 'inline-build-assets',
    apply: 'build',
    configResolved(config) {
      outputDirectory = resolve(config.root, config.build.outDir)
    },
    async writeBundle() {
      const indexPath = resolve(outputDirectory, 'index.html')
      let html = await readFile(indexPath, 'utf8')
      const readAsset = (reference: string) => readFile(resolve(outputDirectory, decodeURIComponent(reference.replace(/^\.\//, ''))), 'utf8')

      const scripts = [...html.matchAll(/<script\b[^>]*src=["']([^"']+\.js)["'][^>]*>\s*<\/script>/gi)]
      for (const [tag, reference] of scripts) {
        const source = await readAsset(reference)
        const replacement = `<script type="module">${source.replace(/<\/script/gi, '<\\/script')}</script>`
        html = html.replace(tag, () => replacement)
      }

      const styles = [...html.matchAll(/<link\b[^>]*href=["']([^"']+\.css)["'][^>]*>/gi)]
      for (const [tag, reference] of styles) {
        const css = await readAsset(reference)
        const replacement = `<style>${css.replace(/<\/style/gi, '<\\/style')}</style>`
        html = html.replace(tag, () => replacement)
      }

      await writeFile(indexPath, html)
    },
  }
}

const injectReactEntry: Plugin = {
  name: 'inject-react-entry',
  transformIndexHtml: {
    order: 'pre',
    handler() {
      return [{ tag: 'script', attrs: { type: 'module', src: '/src/main.tsx' }, injectTo: 'body' }]
    },
  },
}

// https://vite.dev/config/
export default defineConfig({
  base: './',
  plugins: [injectReactEntry, react(), tailwindcss(), inlineBuildAssets()],
})
