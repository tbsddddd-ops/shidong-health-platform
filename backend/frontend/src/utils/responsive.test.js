import { describe, expect, it } from 'vitest'
import { isNarrowViewport, resolveDialogWidth } from './responsive'

describe('responsive utilities', () => {
  it('detects narrow viewports at the 700px breakpoint', () => {
    expect(isNarrowViewport(390)).toBe(true)
    expect(isNarrowViewport(700)).toBe(true)
    expect(isNarrowViewport(701)).toBe(false)
    expect(isNarrowViewport('1440')).toBe(false)
  })

  it('keeps the designed width on wide screens', () => {
    expect(resolveDialogWidth('520px', false)).toBe('520px')
    expect(resolveDialogWidth(600, false)).toBe('600px')
  })

  it('clamps dialog width to the viewport on narrow screens', () => {
    expect(resolveDialogWidth('520px', true)).toBe('min(520px, 92vw)')
    expect(resolveDialogWidth('600px', true, 0.9)).toBe('min(600px, 90vw)')
  })

  it('falls back to the default dialog width when none is provided', () => {
    expect(resolveDialogWidth(undefined, false)).toBe('520px')
    expect(resolveDialogWidth('', true)).toBe('min(520px, 92vw)')
  })
})
