// 系统开了"减少动态效果"时，位移、缩放这类动画直接跳过
export const prefersReducedMotion = () =>
  typeof window !== 'undefined' && !!window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;