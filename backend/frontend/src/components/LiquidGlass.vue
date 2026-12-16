<template>
  <div
    ref="surface"
    class="liquid-glass"
    :class="'liquid-glass--' + mode"
    :data-refract="mode === 'pending' && filterId ? 'true' : 'false'"
    :style="surfaceStyle"
  >
    <span v-if="filterSvg" class="liquid-glass__filter" aria-hidden="true" v-html="filterSvg"></span>
    <slot />
  </div>
</template>

<script>
function sdRoundedBox(px, py, halfW, halfH, radius) {
  const qx = Math.abs(px) - halfW + radius
  const qy = Math.abs(py) - halfH + radius
  return Math.min(Math.max(qx, qy), 0) + Math.hypot(Math.max(qx, 0), Math.max(qy, 0)) - radius
}

function bendFromDepth(x) {
  const u = 1 - Math.min(1, Math.max(0, x))
  const denominator = (1 - u ** 4) ** 0.75
  if (denominator < 1e-6) return 0
  const theta = Math.atan(Math.min(u ** 3 / denominator, 8))
  const refracted = Math.sin(theta) / 1.5
  return refracted >= 1 ? Math.sin(theta) : Math.sin(theta - Math.asin(refracted))
}

function buildPhiTable(bevel) {
  const steps = Math.max(1, Math.ceil(bevel))
  const phi = new Float32Array(steps + 1)
  for (let depth = 1; depth <= steps; depth += 1) phi[depth] = phi[depth - 1] + bendFromDepth(depth / steps)
  return phi
}

function samplePhi(phi, depth) {
  const max = phi.length - 1
  if (depth <= 0) return phi[0]
  if (depth >= max) return phi[max]
  const index = Math.floor(depth)
  const fraction = depth - index
  return phi[index] * (1 - fraction) + phi[index + 1] * fraction
}

function computeDisplacementData(options) {
  const dpr = options.dpr || 1
  const gain = 1.35
  const light = { x: -0.55, y: -0.85 }
  const lightLength = Math.hypot(light.x, light.y) || 1
  const lightX = light.x / lightLength
  const lightY = light.y / lightLength
  const width = Math.max(1, Math.round(options.width * dpr))
  const height = Math.max(1, Math.round(options.height * dpr))
  const halfW = width / 2
  const halfH = height / 2
  const radius = Math.min(options.radius * dpr, halfW, halfH)
  const bevel = Math.max(1, options.bevelDepth * dpr)
  const phi = buildPhiTable(bevel)
  const field = new Float32Array(width * height)

  for (let y = 0; y < height; y += 1) {
    const py = y - halfH + 0.5
    for (let x = 0; x < width; x += 1) {
      const distance = sdRoundedBox(x - halfW + 0.5, py, halfW, halfH, radius)
      field[y * width + x] = distance > 0 ? 0 : samplePhi(phi, Math.min(bevel, -distance))
    }
  }

  const data = new Uint8ClampedArray(width * height * 4)
  for (let y = 0; y < height; y += 1) {
    const py = y - halfH + 0.5
    for (let x = 0; x < width; x += 1) {
      const px = x - halfW + 0.5
      const index = (y * width + x) << 2
      const distance = sdRoundedBox(px, py, halfW, halfH, radius)
      if (distance > 0) {
        data[index] = data[index + 1] = data[index + 2] = 128
        data[index + 3] = 0
        continue
      }

      const x0 = Math.max(0, x - 1)
      const x1 = Math.min(width - 1, x + 1)
      const y0 = Math.max(0, y - 1)
      const y1 = Math.min(height - 1, y + 1)
      const bendX = (field[y * width + x1] - field[y * width + x0]) / (x1 - x0 || 1)
      const bendY = (field[y1 * width + x] - field[y0 * width + x]) / (y1 - y0 || 1)
      const dx = Math.max(-1, Math.min(1, bendX * gain))
      const dy = Math.max(-1, Math.min(1, bendY * gain))
      let specular = 0

      if (distance >= -bevel) {
        const gx = sdRoundedBox(px + 1, py, halfW, halfH, radius) - sdRoundedBox(px - 1, py, halfW, halfH, radius)
        const gy = sdRoundedBox(px, py + 1, halfW, halfH, radius) - sdRoundedBox(px, py - 1, halfW, halfH, radius)
        const length = Math.hypot(gx, gy) || 1
        const dot = gx / length * lightX + gy / length * lightY
        const rim = 1 - Math.min(1, -distance / bevel)
        specular = (Math.max(0, dot) + Math.max(0, -dot) * 0.35) * rim
      }

      data[index] = 128 + dx * 127
      data[index + 1] = 128 + dy * 127
      data[index + 2] = Math.round(specular * 255)
      data[index + 3] = 255
    }
  }
  return { data, width, height }
}

function generateDisplacementBlobUrl(options) {
  const image = computeDisplacementData(options)
  const canvas = document.createElement('canvas')
  canvas.width = image.width
  canvas.height = image.height
  const context = canvas.getContext('2d')
  if (!context) return Promise.reject(new Error('2d context unavailable'))
  context.putImageData(new ImageData(image.data, image.width, image.height), 0, 0)
  return new Promise((resolve, reject) => {
    canvas.toBlob(blob => blob ? resolve(URL.createObjectURL(blob)) : reject(new Error('Failed to encode displacement map')), 'image/png')
  })
}

function buildFilterSvg(options) {
  const pad = Math.ceil(options.scale + options.aberration + 4)
  const px = pad / Math.max(1, options.width) * 100
  const py = pad / Math.max(1, options.height) * 100
  const region = `x="-${px.toFixed(3)}%" y="-${py.toFixed(3)}%" width="${(100 + 2 * px).toFixed(3)}%" height="${(100 + 2 * py).toFixed(3)}%"`
  const map = `<feImage href="${options.mapUrl}" xlink:href="${options.mapUrl}" x="0" y="0" width="${options.width}" height="${options.height}" result="map" preserveAspectRatio="none"/>`
  const displace = (scale, result) => `<feDisplacementMap in="SourceGraphic" in2="map" scale="${scale}" xChannelSelector="R" yChannelSelector="G" result="${result}"/>`
  const body = options.aberration <= 0
    ? displace(options.scale, 'rgb')
    : `${displace(options.scale + options.aberration, 'dispR')}
      <feColorMatrix in="dispR" type="matrix" values="1 0 0 0 0  0 0 0 0 0  0 0 0 0 0  0 0 0 1 0" result="red"/>
      ${displace(options.scale, 'dispG')}
      <feColorMatrix in="dispG" type="matrix" values="0 0 0 0 0  0 1 0 0 0  0 0 0 0 0  0 0 0 1 0" result="green"/>
      ${displace(Math.max(0, options.scale - options.aberration), 'dispB')}
      <feColorMatrix in="dispB" type="matrix" values="0 0 0 0 0  0 0 0 0 0  0 0 1 0 0  0 0 0 1 0" result="blue"/>
      <feBlend in="red" in2="green" mode="screen" result="rg"/><feBlend in="rg" in2="blue" mode="screen" result="rgb"/>`
  return `<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" width="0" height="0" aria-hidden="true" style="position:absolute;width:0;height:0;overflow:hidden"><filter id="${options.id}" color-interpolation-filters="sRGB" ${region}>${map}${body}<feGaussianBlur in="rgb" stdDeviation="${options.frost}"/></filter></svg>`
}

function supportsUrlBackdropFilter() {
  return typeof CSS !== 'undefined' && CSS.supports && (CSS.supports('backdrop-filter', 'url(#x)') || CSS.supports('-webkit-backdrop-filter', 'url(#x)'))
}

function prefersReducedTransparency() {
  return typeof window !== 'undefined' && window.matchMedia && window.matchMedia('(prefers-reduced-transparency: reduce)').matches
}

function isSafariLike() {
  if (typeof navigator === 'undefined') return false
  return /Safari/.test(navigator.userAgent) && !/Chrome|Chromium|Edg|OPR/.test(navigator.userAgent)
}

export default {
  name: 'LiquidGlass',
  props: {
    radius: { type: Number, default: 999 },
    bevelDepth: { type: Number, default: 14 },
    scale: { type: Number, default: 48 },
    aberration: { type: Number, default: 4 },
    frost: { type: Number, default: 0.4 },
    tint: { type: Number, default: 0.12 }
  },
  data() {
    return { mode: 'pending', size: { w: 0, h: 0 }, filterId: '', filterSvg: '', blobUrl: '', generation: 0 }
  },
  computed: {
    surfaceStyle() {
      const backdrop = this.mode === 'opaque'
        ? 'none'
        : this.mode === 'simple'
          ? 'blur(20px) saturate(1.4)'
          : this.filterId
            ? `url(#${this.filterId}) blur(0.5px) saturate(1.85) brightness(1.02)`
            : 'blur(10px) saturate(1.6) brightness(1.04)'
      return {
        borderRadius: `${this.radius}px`,
        backgroundColor: this.mode === 'pending' ? `rgba(255,255,255,${this.tint})` : undefined,
        backdropFilter: backdrop,
        WebkitBackdropFilter: backdrop
      }
    }
  },
  mounted() {
    if (prefersReducedTransparency()) {
      this.mode = 'opaque'
      return
    }
    if (isSafariLike() || !supportsUrlBackdropFilter() || typeof ResizeObserver === 'undefined') {
      this.mode = 'simple'
      return
    }
    this.observer = new ResizeObserver(entries => {
      const entry = entries[0]
      if (!entry || this.mode !== 'pending') return
      const box = entry.borderBoxSize && entry.borderBoxSize[0]
      const width = Math.max(1, Math.round(box ? box.inlineSize : entry.contentRect.width))
      const height = Math.max(1, Math.round(box ? box.blockSize : entry.contentRect.height))
      if (width === this.size.w && height === this.size.h) return
      this.size = { w: width, h: height }
      this.rebuildFilter()
    })
    this.observer.observe(this.$refs.surface)
  },
  beforeDestroy() {
    this.generation += 1
    if (this.observer) this.observer.disconnect()
    if (this.blobUrl) URL.revokeObjectURL(this.blobUrl)
  },
  methods: {
    async rebuildFilter() {
      if (this.size.w <= 1 || this.size.h <= 1) return
      const generation = ++this.generation
      let mapUrl
      try {
        mapUrl = await generateDisplacementBlobUrl({
          width: this.size.w,
          height: this.size.h,
          radius: Math.min(this.radius, this.size.w / 2, this.size.h / 2),
          bevelDepth: Math.min(this.bevelDepth, Math.min(this.size.w, this.size.h) / 2),
          dpr: Math.min(window.devicePixelRatio || 1, 2)
        })
        await new Promise(resolve => {
          const image = new Image()
          image.onload = image.onerror = resolve
          image.src = mapUrl
        })
        if (generation !== this.generation) {
          URL.revokeObjectURL(mapUrl)
          return
        }
        const oldUrl = this.blobUrl
        const id = `liquid-glass-${this._uid}-${this.size.w}x${this.size.h}-${Date.now().toString(36)}`
        this.blobUrl = mapUrl
        this.filterId = id
        this.filterSvg = buildFilterSvg({ id, mapUrl, width: this.size.w, height: this.size.h, scale: this.scale, aberration: this.aberration, frost: this.frost })
        if (oldUrl) this.$nextTick(() => URL.revokeObjectURL(oldUrl))
      } catch (error) {
        if (mapUrl) URL.revokeObjectURL(mapUrl)
        this.mode = 'simple'
      }
    }
  }
}
</script>

<style scoped>
.liquid-glass { position: relative; overflow: hidden; border: 1px solid rgba(255, 255, 255, .68); box-shadow: inset 0 1px 0 rgba(255, 255, 255, .72); }
.liquid-glass--simple { background: rgba(255, 255, 255, .72); }
.liquid-glass--opaque { background: #fff; }
.liquid-glass__filter { position: absolute; width: 0; height: 0; overflow: hidden; pointer-events: none; }
@media (prefers-reduced-transparency: reduce) { .liquid-glass { background: #fff; backdrop-filter: none; -webkit-backdrop-filter: none; } }
</style>
