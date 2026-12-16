const MAX_PARAGRAPH_CHARS = 110

function splitSemicolons(line) {
  const parts = []
  let start = 0
  for (let index = 0; index < line.length; index += 1) {
    if (line[index] === '；') {
      parts.push(line.slice(start, index + 1).trim())
      start = index + 1
    }
  }
  if (start < line.length) parts.push(line.slice(start).trim())
  return parts.filter(Boolean)
}

function splitLongParagraph(line) {
  if (line.length <= MAX_PARAGRAPH_CHARS) return [line]
  const sentences = []
  let start = 0
  for (let index = 0; index < line.length; index += 1) {
    if ('。！？'.includes(line[index])) {
      sentences.push(line.slice(start, index + 1).trim())
      start = index + 1
    }
  }
  if (start < line.length) sentences.push(line.slice(start).trim())
  if (sentences.length <= 1) return [line]
  const groups = []
  let current = ''
  sentences.forEach(sentence => {
    if (current && current.length + sentence.length > MAX_PARAGRAPH_CHARS) {
      groups.push(current)
      current = sentence
    } else {
      current += sentence
    }
  })
  if (current) groups.push(current)
  return groups
}

function inlineRuns(text) {
  const runs = []
  let buffer = ''
  let bold = false
  let index = 0
  const flush = (code = false) => {
    if (!buffer) return
    runs.push({ key: `run-${runs.length}`, text: buffer, bold: code ? false : bold, code })
    buffer = ''
  }
  while (index < text.length) {
    if (text[index] === '`') {
      const end = text.indexOf('`', index + 1)
      if (end > index + 1) {
        flush()
        runs.push({ key: `run-${runs.length}`, text: text.slice(index + 1, end), bold: false, code: true })
        index = end + 1
        continue
      }
    }
    if (text.startsWith('**', index) || text.startsWith('__', index)) {
      flush()
      bold = !bold
      index += 2
      continue
    }
    buffer += text[index]
    index += 1
  }
  flush()
  return runs.length ? runs : [{ key: 'run-0', text: '', bold: false, code: false }]
}

function addBlock(blocks, kind, text, options) {
  const opts = options || {}
  blocks.push({
    key: `block-${blocks.length}`,
    kind,
    level: opts.level || 0,
    marker: opts.marker || '',
    text,
    runs: opts.runs || inlineRuns(text)
  })
}

function addParagraphLine(blocks, line) {
  splitSemicolons(line).forEach(piece => {
    splitLongParagraph(piece).forEach(part => {
      const meal = /^(?:早餐|午餐|晚餐|加餐)(?:[：:]|\s)/.test(part)
      addBlock(blocks, meal ? 'meal' : 'paragraph', part)
    })
  })
}

export function buildReplyBlocks(text, role) {
  const normalized = String(text || '').replace(/\r\n?/g, '\n').trim()
  if (!normalized) return []
  if (role !== 'assistant') {
    return [{ key: 'block-0', kind: 'paragraph', level: 0, marker: '', text: normalized,
      runs: [{ key: 'run-0', text: normalized, bold: false, code: false }] }]
  }

  const structured = normalized
    .replace(/([。；])\s*(?=\d+[.、]\s*)/g, '$1\n')
    .replace(/([。；])\s*(?=[•·]\s+)/g, '$1\n')
  const blocks = []
  let inCode = false
  let codeLines = []

  structured.split('\n').forEach(rawLine => {
    const trimmed = rawLine.trim()
    if (trimmed.startsWith('```')) {
      if (inCode) {
        addBlock(blocks, 'code', codeLines.join('\n'), { runs: [] })
        codeLines = []
        inCode = false
      } else {
        inCode = true
      }
      return
    }
    if (inCode) {
      codeLines.push(rawLine.replace(/\s+$/, ''))
      return
    }
    if (!trimmed) return

    const heading = trimmed.match(/^(#{1,6})\s+(.+)$/)
    if (heading) {
      addBlock(blocks, 'heading', heading[2], { level: Math.min(3, heading[1].length) })
      return
    }
    if (/^【[^】]+】$/.test(trimmed)) {
      addBlock(blocks, 'heading', trimmed, { level: 3 })
      return
    }
    if (/^>\s?/.test(trimmed)) {
      addBlock(blocks, 'quote', trimmed.replace(/^>\s?/, ''))
      return
    }
    const bullet = trimmed.match(/^[-*•·]\s+(.+)$/)
    if (bullet) {
      addBlock(blocks, 'list', bullet[1], { marker: '•' })
      return
    }
    const ordered = trimmed.match(/^(\d+)[.、]\s*(.+)$/)
    if (ordered) {
      addBlock(blocks, 'list', ordered[2], { marker: `${ordered[1]}.` })
      return
    }
    addParagraphLine(blocks, trimmed)
  })
  if (inCode) addBlock(blocks, 'code', codeLines.join('\n'), { runs: [] })
  return blocks
}
