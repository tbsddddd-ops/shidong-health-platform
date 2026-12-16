import * as echarts from '../ec-canvas/echarts'

// C 方案专业运动实验室：深色图表、荧光绿主序列、电光蓝/暖橙辅助序列。
const MUTED = '#8C9B95'
const LINE = '#26343A'
const AXIS = '#34454A'
const INK = '#F3F7F4'
const ACCENT = '#C7F464'
const ACCENT_BRIGHT = '#DDFD8B'
const ACCENT_LIGHT = '#4EA5FF'
const ACCENT_WARM = '#FFB466'

// 柱状系列走辅色竖向渐变，深浅同一色相，避免出现第二种颜色。
function barGradient() {
  if (!echarts.graphic || !echarts.graphic.LinearGradient) return ACCENT
  return new echarts.graphic.LinearGradient(0, 0, 0, 1, [
    { offset: 0, color: ACCENT_BRIGHT },
    { offset: 1, color: ACCENT }
  ])
}

const BAR_STYLE = { color: barGradient() }
const DASH = { type: 'dashed', width: 2 }

function tooltip(trigger) {
  return { trigger, backgroundColor: '#182328', borderColor: '#26343A', borderWidth: 1, textStyle: { color: '#F3F7F4' } }
}

function baseAxis(data) {
  return {
    type: 'category',
    data,
    axisLine: { lineStyle: { color: AXIS } },
    axisTick: { show: false },
    axisLabel: { color: MUTED, fontSize: 10 }
  }
}

function axisLabel() {
  return { color: MUTED, fontSize: 10 }
}

function splitGrid() {
  return { lineStyle: { color: LINE } }
}

export const chartOptions = {
  calorieTrend(rows) {
    const dates = rows.map(item => String(item.date || '').slice(5))
    const values = rows.map(item => Number(item.calories || 0))
    const target = values.length ? Math.round(values.reduce((a, b) => a + b, 0) / values.length) : 0
    return {
      color: [ACCENT, MUTED],
      tooltip: tooltip('axis'),
      grid: { left: 38, right: 14, top: 26, bottom: 26 },
      xAxis: baseAxis(dates),
      yAxis: { type: 'value', name: '千卡', nameTextStyle: axisLabel(), splitLine: splitGrid(), axisLabel: axisLabel() },
      series: [
        { name: '摄入热量', type: 'bar', data: values, barMaxWidth: 16, itemStyle: Object.assign({ borderRadius: [6, 6, 2, 2] }, BAR_STYLE) },
        { name: '日均参考', type: 'line', data: dates.map(() => target), symbol: 'none', lineStyle: DASH }
      ]
    }
  },
  macroPie(latest) {
    return {
      color: [ACCENT, ACCENT_LIGHT, ACCENT_WARM],
      tooltip: Object.assign(tooltip('item'), { formatter: '{b}: {c} 克' }),
      legend: { bottom: 0, icon: 'circle', itemWidth: 8, itemHeight: 8, textStyle: axisLabel() },
      series: [{
        type: 'pie',
        radius: ['45%', '68%'],
        center: ['50%', '44%'],
        itemStyle: { borderColor: '#0B1012', borderWidth: 2 },
        label: { formatter: '{b}\n{c}g', color: INK, fontSize: 10 },
        data: [
          { name: '蛋白质', value: Number((latest || {}).protein || 0) },
          { name: '脂肪', value: Number((latest || {}).fat || 0) },
          { name: '碳水', value: Number((latest || {}).carbs || 0) }
        ]
      }]
    }
  },
  trainingLoad(rows) {
    const dates = rows.map(item => String(item.date || '').slice(5))
    return {
      color: [ACCENT, ACCENT_LIGHT],
      tooltip: tooltip('axis'),
      legend: { top: 0, right: 8, itemWidth: 10, itemHeight: 8, textStyle: axisLabel() },
      grid: { left: 38, right: 40, top: 36, bottom: 26 },
      xAxis: baseAxis(dates),
      yAxis: [
        { type: 'value', name: '负荷', nameTextStyle: axisLabel(), splitLine: splitGrid(), axisLabel: axisLabel() },
        { type: 'value', name: '评分', min: 0, max: 100, nameTextStyle: axisLabel(), splitLine: { show: false }, axisLabel: axisLabel() }
      ],
      series: [
        { name: '训练负荷', type: 'bar', data: rows.map(item => Number(item.trainingLoad || 0)), barMaxWidth: 14, itemStyle: Object.assign({ borderRadius: [5, 5, 2, 2] }, BAR_STYLE) },
        { name: '恢复评分', type: 'line', yAxisIndex: 1, smooth: true, symbolSize: 5, lineStyle: DASH, data: rows.map(item => Number(item.recoveryScore || 0)) }
      ]
    }
  },
  bodyTrend(rows) {
    const list = (rows || []).filter(item => item && item.date)
    const fatValues = list.map(item => Number(item.bodyFat || 0))
    // 体脂率是选填项：整段没有有效数据时不渲染该系列与右侧坐标轴。
    const hasBodyFat = fatValues.some(value => value > 0)
    const axes = [
      { type: 'value', name: '千克', scale: true, nameTextStyle: axisLabel(), splitLine: splitGrid(), axisLabel: axisLabel() }
    ]
    const series = [
      { name: '体重', type: 'line', smooth: true, symbolSize: 5, data: list.map(item => Number(item.weight || 0)) }
    ]
    if (hasBodyFat) {
      axes.push({ type: 'value', name: '%', scale: true, nameTextStyle: axisLabel(), splitLine: { show: false }, axisLabel: axisLabel() })
      series.push({
        name: '体脂率',
        type: 'line',
        yAxisIndex: 1,
        smooth: true,
        symbolSize: 5,
        lineStyle: DASH,
        data: fatValues.map(value => (value > 0 ? value : null))
      })
    }
    return {
      color: [ACCENT, ACCENT_LIGHT],
      tooltip: tooltip('axis'),
      legend: { top: 0, right: 8, itemWidth: 10, itemHeight: 8, textStyle: axisLabel() },
      grid: { left: 38, right: hasBodyFat ? 40 : 14, top: 36, bottom: 26 },
      xAxis: baseAxis(list.map(item => String(item.date).slice(5))),
      yAxis: axes,
      series
    }
  },
  recovery(data) {
    const source = data || {}
    const dates = source.dates || []
    return {
      color: [ACCENT, ACCENT_LIGHT, ACCENT_WARM],
      tooltip: tooltip('axis'),
      legend: { top: 0, right: 8, itemWidth: 10, itemHeight: 8, textStyle: axisLabel() },
      grid: { left: 38, right: 14, top: 36, bottom: 26 },
      xAxis: baseAxis(dates.map(value => String(value).slice(5))),
      yAxis: [
        { type: 'value', name: '睡眠/疲劳', nameTextStyle: axisLabel(), splitLine: splitGrid(), axisLabel: axisLabel() },
        { type: 'value', name: '千卡', splitLine: { show: false }, nameTextStyle: axisLabel(), axisLabel: axisLabel() }
      ],
      series: [
        { name: '睡眠时长', type: 'line', smooth: true, symbolSize: 5, data: source.sleepHours || [] },
        { name: '疲劳评分', type: 'line', smooth: true, symbolSize: 5, lineStyle: DASH, data: source.fatigueScore || [] },
        { name: '营养摄入', type: 'bar', yAxisIndex: 1, barMaxWidth: 12, itemStyle: { color: ACCENT_LIGHT, borderRadius: [4, 4, 2, 2] }, data: source.nutritionCalories || [] }
      ]
    }
  },
  fitnessSummary(rows) {
    const dates = rows.map(item => String(item.date || '').slice(5))
    return {
      color: [ACCENT, ACCENT_LIGHT, ACCENT_WARM],
      tooltip: tooltip('axis'),
      legend: { top: 0, right: 8, itemWidth: 10, itemHeight: 8, textStyle: axisLabel() },
      grid: { left: 38, right: 40, top: 36, bottom: 26 },
      xAxis: baseAxis(dates),
      yAxis: [
        { type: 'value', name: '千卡', nameTextStyle: axisLabel(), splitLine: splitGrid(), axisLabel: axisLabel() },
        { type: 'value', name: '负荷/评分', splitLine: { show: false }, nameTextStyle: axisLabel(), axisLabel: axisLabel() }
      ],
      series: [
        { name: '运动消耗', type: 'bar', barMaxWidth: 16, itemStyle: Object.assign({ borderRadius: [5, 5, 2, 2] }, BAR_STYLE), data: rows.map(item => Number(item.caloriesBurned || 0)) },
        { name: '训练负荷', type: 'line', yAxisIndex: 1, smooth: true, symbolSize: 5, lineStyle: DASH, data: rows.map(item => Number(item.trainingLoad || 0)) },
        { name: '恢复评分', type: 'line', yAxisIndex: 1, smooth: true, symbolSize: 5, data: rows.map(item => Number(item.recoveryScore || 0)) }
      ]
    }
  }
}

// ec-canvas 的 init 只在首次调用时创建图表实例，后续刷新走 setOption。
export function renderChart(page, selectorName, option) {
  const component = page.selectComponent(selectorName)
  if (!component) return
  if (!page.__charts) page.__charts = {}
  const chart = page.__charts[selectorName]
  if (chart && chart.setOption) {
    chart.setOption(option, true)
    return
  }
  component.init((canvas, width, height, dpr) => {
    const instance = echarts.init(canvas, null, { width, height, devicePixelRatio: dpr })
    canvas.setChart(instance)
    instance.setOption(option)
    page.__charts[selectorName] = instance
    return instance
  })
}

export function disposeCharts(page) {
  Object.keys(page.__charts || {}).forEach(selectorName => {
    const component = page.selectComponent(selectorName)
    const chart = page.__charts[selectorName]
    if (chart && chart.dispose) chart.dispose()
    if (component) component.chart = null
  })
  page.__charts = {}
}
