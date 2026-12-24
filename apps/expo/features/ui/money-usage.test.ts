import { readdirSync, readFileSync, statSync } from 'node:fs'
import { join, relative } from 'node:path'
import { describe, expect, it } from 'vitest'

const ROOT = join(__dirname, '..', '..')

/**
 * Files that may call `formatMoney` directly. Everything else shows amounts through `<Money>` or
 * `useMoneyVisibility().format`, so hiding amounts (F7) reaches every screen.
 */
const ALLOWED = new Set([
  // The formatter itself and the display layer built on it.
  'features/api/format.ts',
  'features/ui/money-display.ts',
  // Compact button text; callers drop the amount when amounts are hidden.
  'features/search/search-model.ts',
  // Entry and edit screens keep showing the digits being typed.
  'features/expense/screens/capture-review-screen.tsx',
  'features/expense/components/expense-edit-form.tsx',
])

function sourceFiles(dir: string): string[] {
  return readdirSync(dir).flatMap((name) => {
    const path = join(dir, name)
    if (statSync(path).isDirectory()) return sourceFiles(path)
    return /\.tsx?$/.test(name) && !/\.test\.tsx?$/.test(name) ? [path] : []
  })
}

describe('amount display', () => {
  it('goes through <Money> or useMoneyVisibility outside the allowed files', () => {
    const offenders = ['app', 'features']
      .flatMap((dir) => sourceFiles(join(ROOT, dir)))
      .map((path) => relative(ROOT, path).split('\\').join('/'))
      .filter((path) => !ALLOWED.has(path))
      .filter((path) => /\bformatMoney\(/.test(readFileSync(join(ROOT, path), 'utf8')))
    expect(offenders).toEqual([])
  })
})
