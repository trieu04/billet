import { expenseSearchKey, placeKeyOf, searchTerms, SEARCH_KEY_MAX_LENGTH } from './search'

describe('expenseSearchKey', () => {
  it('joins caption, merchant and location without accents or case', () => {
    expect(
      expenseSearchKey({ caption: 'Phở bò tái', merchant: 'Phở Thìn', location: 'Lò Đúc, Hà Nội' }),
    ).toBe('pho bo tai pho thin lo duc ha noi')
  })

  it('skips empty fields and returns null when nothing is searchable', () => {
    expect(expenseSearchKey({ caption: null, merchant: 'Highlands', location: '' })).toBe(
      'highlands',
    )
    expect(expenseSearchKey({ caption: '  ', merchant: null, location: '!!' })).toBeNull()
  })

  it('fits the column', () => {
    const long = 'a'.repeat(500)
    expect(
      expenseSearchKey({ caption: long, merchant: 'b'.repeat(160), location: 'c'.repeat(240) })
        ?.length,
    ).toBeLessThanOrEqual(SEARCH_KEY_MAX_LENGTH)
  })
})

describe('searchTerms', () => {
  it('finds "Phở" when the user types "pho"', () => {
    expect(searchTerms('Phở')).toEqual(['pho'])
    expect(searchTerms('pho')).toEqual(['pho'])
  })

  it('splits words, drops punctuation and duplicates', () => {
    expect(searchTerms('  Bún chả, bún! ')).toEqual(['bun', 'cha'])
    expect(searchTerms('%_')).toEqual([])
    expect(searchTerms(undefined)).toEqual([])
  })
})

describe('placeKeyOf', () => {
  it('prefers the learning key and falls back to the normalized merchant', () => {
    expect(placeKeyOf('pho thin', 'Phở Thìn Lò Đúc')).toBe('pho thin')
    expect(placeKeyOf(null, 'Cà phê Mộc')).toBe('ca phe moc')
    expect(placeKeyOf(null, null)).toBeNull()
  })
})
