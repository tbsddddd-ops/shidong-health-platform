import test from 'node:test'
import assert from 'node:assert/strict'

import {
  bodyFatText,
  formatDateTime,
  formatNumber,
  parseJsonList,
  parseJsonObjects,
  percent,
  shortDate
} from '../utils/format.js'

test('formatNumber handles numeric strings and empty values', () => {
  assert.equal(formatNumber('12.34'), '12.3')
  assert.equal(formatNumber(null), '0.0')
})

test('bodyFatText treats zero as missing and formats positive values', () => {
  assert.equal(bodyFatText(0), '未填写')
  assert.equal(bodyFatText(18.25), '18.3%')
})

test('JSON helpers tolerate invalid input and filter objects', () => {
  assert.deepEqual(parseJsonList('not-json'), [])
  assert.deepEqual(parseJsonObjects('[1,{"id":2},null]'), [{ id: 2 }])
})

test('percent clamps to 0-100 and handles zero targets', () => {
  assert.equal(percent(120, 100), 100)
  assert.equal(percent(-1, 100), 0)
  assert.equal(percent(10, 0), 0)
})

test('date helpers preserve API date strings', () => {
  assert.equal(formatDateTime('2026-12-14T08:30:00', '--'), '2026-12-14 08:30')
  assert.equal(shortDate('2026-12-14'), '12-14')
})
