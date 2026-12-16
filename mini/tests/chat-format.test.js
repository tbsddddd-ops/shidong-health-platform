import test from 'node:test'
import assert from 'node:assert/strict'

import { buildReplyBlocks } from '../utils/chat-format.js'

test('assistant replies support headings, bold, inline code, lists, quotes and code blocks', () => {
  const reply = '## 今日方案\n**重点**：蛋白质 `120g`\n- 早餐：鸡蛋\n1. 午餐：糙米饭\n> 少油烹调\n```js\nconst grams = 120\n```'
  const blocks = buildReplyBlocks(reply, 'assistant')

  const heading = blocks.find(block => block.kind === 'heading')
  assert.equal(heading.level, 2)
  assert.equal(heading.text, '今日方案')

  const paragraph = blocks.find(block => block.kind === 'paragraph' && block.text.includes('重点'))
  assert.equal(paragraph.runs.map(run => run.text).join(''), '重点：蛋白质 120g')
  assert.equal(paragraph.runs[0].bold, true)
  assert.equal(paragraph.runs.find(run => run.code).text, '120g')

  assert.equal(blocks.find(block => block.marker === '•').text, '早餐：鸡蛋')
  assert.equal(blocks.find(block => block.marker === '1.').text, '午餐：糙米饭')
  assert.equal(blocks.find(block => block.kind === 'quote').text, '少油烹调')
  assert.equal(blocks.find(block => block.kind === 'code').text, 'const grams = 120')
})

test('assistant local template splits newlines, semicolons and meal lines', () => {
  const reply = '已记录你的信息：身高 175cm；体重 78kg。\n共 5 道菜：早餐 鸡蛋；午餐 米饭；晚餐 面条；\n全天热量 1800 千卡；蛋白质供能比 20%。\n依据【1】（膳食指南）均衡搭配。\n可以继续说“换成鱼”。'
  const blocks = buildReplyBlocks(reply, 'assistant')

  assert.ok(blocks.length >= 8)
  assert.ok(blocks.some(block => block.kind === 'meal' && block.text.startsWith('午餐')))
  assert.ok(blocks.some(block => block.text.includes('依据【1】')))
  assert.ok(blocks.some(block => block.text.includes('可以继续说')))
})

test('user messages remain literal single blocks', () => {
  const blocks = buildReplyBlocks('我身高175，**想减脂**', 'user')
  assert.equal(blocks.length, 1)
  assert.equal(blocks[0].text, '我身高175，**想减脂**')
  assert.equal(blocks[0].runs[0].bold, false)
  assert.equal(blocks[0].runs[0].text, '我身高175，**想减脂**')
})

test('long assistant paragraphs are grouped without losing content', () => {
  const long = '这是第一句需要单独成段的说明。'.repeat(8)
  const blocks = buildReplyBlocks(`${long}`, 'assistant')

  assert.ok(blocks.length >= 2)
  assert.equal(blocks.map(block => block.text).join(''), long)
})
