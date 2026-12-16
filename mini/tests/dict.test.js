import test from 'node:test'
import assert from 'node:assert/strict'

import { ACTIVITY_LEVELS, FITNESS_GOALS, MEALS, WEEKDAYS, intensityText } from '../utils/dict.js'

test('dictionary enums remain aligned with backend contracts', () => {
  assert.deepEqual(MEALS, ['早餐', '午餐', '晚餐', '加餐'])
  assert.deepEqual(FITNESS_GOALS, ['增肌', '减脂', '维持'])
  assert.equal(ACTIVITY_LEVELS.length, 5)
  assert.equal(WEEKDAYS.length, 7)
})

test('intensityText maps valid levels and keeps unknown input readable', () => {
  assert.equal(intensityText(3), '适中')
  assert.equal(intensityText(99), '99 级')
})
