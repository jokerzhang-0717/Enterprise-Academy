import { onBeforeUnmount, onMounted, ref } from 'vue'

/**
 * 管理端弹窗与首页入职手册共用同一套形变语言：
 * 从触发元素（表格行、按钮、卡片）的位置与大小展开，关闭时收回原处。
 * 触发元素在 pointerdown 阶段记录一次、全局共享，业务代码不需要传参。
 */

export const MODAL_MORPH_MS = 420
export const MODAL_FADE_MS = 220

const ANCHOR_TTL = 1200
const MIN_START_SCALE = 0.06
const FALLBACK_START_SCALE = 0.94
const MARGIN = 8
const ANCHOR_SELECTOR =
  'button, a, tr, li, [role="button"], .stat-card, .data-card, .card, .panel, .notice-card, .eval-row'
const DIALOG_MARKS =
  '[role="dialog"], [aria-modal="true"], .modal-backdrop, .edit-modal-backdrop, .overlay, .cf-backdrop, .reason-modal, .reason-dialog, .guide-overlay, .guide-modal'

const prefersReducedMotion = () =>
  typeof window !== 'undefined' && !!window.matchMedia?.('(prefers-reduced-motion: reduce)').matches

const anchor = ref(null)
let listeners = 0

const remember = (event) => {
  if (event?.target?.closest?.(DIALOG_MARKS)) return
  const host = event?.target?.closest?.(ANCHOR_SELECTOR)
  if (!host) return
  const rect = host.getBoundingClientRect()
  if (!rect.width || !rect.height) return
  anchor.value = { node: host, rect, at: Date.now() }
}

const attach = () => {
  if (listeners === 0) document.addEventListener('pointerdown', remember, true)
  listeners += 1
}

const detach = () => {
  listeners = Math.max(0, listeners - 1)
  if (listeners === 0) document.removeEventListener('pointerdown', remember, true)
}

const measure = (strict) => {
  const hit = anchor.value
  if (!hit || (strict && Date.now() - hit.at >= ANCHOR_TTL)) return null
  const node = hit.node
  if (node?.isConnected) {
    const rect = node.getBoundingClientRect()
    if (rect.width && rect.height) return { left: rect.left, top: rect.top, width: rect.width, height: rect.height }
  }
  return hit.rect
}

export const useModalMorph = (panelSelector) => {
  onMounted(attach)
  onBeforeUnmount(detach)

  const panelOf = (el) => {
    if (!el) return null
    const matched = panelSelector ? el.querySelector(panelSelector) : null
    return matched || el.firstElementChild || el
  }

  const frameAt = (panel, hit) => {
    const box = panel.getBoundingClientRect()
    const cx = box.left + box.width / 2
    const cy = box.top + box.height / 2
    const scale = hit
      ? Math.min(1, Math.max(MIN_START_SCALE, Math.min(hit.width / box.width, hit.height / box.height)))
      : FALLBACK_START_SCALE
    let dx = hit ? hit.left + hit.width / 2 - cx : 0
    let dy = hit ? hit.top + hit.height / 2 - cy : 12

    const w = box.width * scale
    const h = box.height * scale
    const keepIn = (value, size, span) => Math.min(Math.max(value, MARGIN), Math.max(MARGIN, span - size - MARGIN))
    const left = keepIn(cx + dx - w / 2, w, window.innerWidth)
    const top = keepIn(cy + dy - h / 2, h, window.innerHeight)
    dx = left + w / 2 - cx
    dy = top + h / 2 - cy

    return `translate(${dx}px, ${dy}px) scale(${scale})`
  }

  const morphIn = (el, done) => {
    const panel = panelOf(el)
    if (!panel || prefersReducedMotion()) {
      done()
      return
    }
    const veil = getComputedStyle(el).backgroundColor
    const radius = getComputedStyle(panel).borderRadius
    const start = frameAt(panel, measure(true))
    el.animate(
      [{ backgroundColor: 'rgba(15, 23, 42, 0)' }, { backgroundColor: veil }],
      { duration: MODAL_FADE_MS, easing: 'ease-out', fill: 'both' }
    )
    const morph = panel.animate(
      [
        { transform: start, borderRadius: '18px', opacity: 0.5, offset: 0 },
        { transform: start, borderRadius: '18px', opacity: 0.62, offset: 0.12 },
        { transform: 'none', borderRadius: radius, opacity: 1, offset: 1 },
      ],
      { duration: MODAL_MORPH_MS, easing: 'cubic-bezier(0.4, 0, 0.2, 1)' }
    )
    morph.onfinish = done
  }

  const morphOut = (el, done) => {
    const panel = panelOf(el)
    if (!panel || prefersReducedMotion()) {
      done()
      return
    }
    const veil = getComputedStyle(el).backgroundColor
    const radius = getComputedStyle(panel).borderRadius
    const end = frameAt(panel, measure(false))
    el.animate(
      [{ backgroundColor: veil }, { backgroundColor: 'rgba(15, 23, 42, 0)' }],
      { duration: MODAL_MORPH_MS, easing: 'ease-in', fill: 'both' }
    )
    const morph = panel.animate(
      [
        { transform: 'none', borderRadius: radius, opacity: 1, offset: 0 },
        { transform: 'none', borderRadius: radius, opacity: 0.95, offset: 0.15 },
        { transform: end, borderRadius: '18px', opacity: 0.12, offset: 1 },
      ],
      { duration: MODAL_MORPH_MS, easing: 'cubic-bezier(0.4, 0, 0.55, 1)', fill: 'both' }
    )
    morph.onfinish = done
  }

  return { anchor, morphIn, morphOut }
}