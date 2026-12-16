import { describe, expect, it } from 'vitest'
import { formatDateTime, formatNumber, parseJsonList, parseJsonObjects } from './format'

describe('format utilities', () => {
  it('formats numeric values without changing fallback behavior', () => {
    expect(formatNumber(12.34)).toBe('12.3')
    expect(formatNumber('8')).toBe('8.0')
    expect(formatNumber(null)).toBe('0.0')
    expect(formatNumber(0)).toBe('0.0')
  })

  it('formats date-time values like the existing views', () => {
    expect(formatDateTime('2026-09-15T08:30:45')).toBe('2026-09-15 08:30')
    expect(formatDateTime('')).toBe('--')
    expect(formatDateTime(null)).toBe('--')
    expect(formatDateTime('', '')).toBe('')
  })

  it('parses lists and object lists with safe fallbacks', () => {
    expect(parseJsonList('[1,2]')).toEqual([1, 2])
    expect(parseJsonList([1, 2])).toEqual([1, 2])
    expect(parseJsonList('bad-json')).toEqual([])
    expect(parseJsonObjects('[{"a":1},null,2]')).toEqual([{ a: 1 }])
  })
})
