const COMBINING_MARKS = /\p{M}+/gu

/** Lowercase, Vietnamese diacritics removed (including `đ` to `d`). Keeps punctuation. */
export function stripDiacritics(value: string): string {
  return value.normalize('NFD').replace(COMBINING_MARKS, '').replace(/đ/gi, 'd').toLowerCase()
}

/** Text without diacritics, lowercase, punctuation and whitespace collapsed to one space. */
export function normalizeText(value: string): string {
  return stripDiacritics(value)
    .replace(/[^\p{L}\p{N}]+/gu, ' ')
    .trim()
}
