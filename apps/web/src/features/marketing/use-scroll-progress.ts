import { type RefObject, useEffect, useRef } from 'react'

/** Height of the sticky site header that pinned scenes sit under. */
const HEADER_HEIGHT = 80

/** Reports how far a tall section has been scrolled past its pinned stage, from 0 to 1. */
export function useScrollProgress(
  section: RefObject<HTMLElement | null>,
  onProgress: (progress: number) => void,
) {
  const callback = useRef(onProgress)
  useEffect(() => {
    callback.current = onProgress
  })

  useEffect(() => {
    const report = () => {
      const element = section.current
      if (!element) return
      const { top, height } = element.getBoundingClientRect()
      const distance = height - (window.innerHeight - HEADER_HEIGHT)
      if (height === 0 || distance <= 0) return
      callback.current(Math.min(1, Math.max(0, (HEADER_HEIGHT - top) / distance)))
    }
    report()
    window.addEventListener('scroll', report, { passive: true })
    window.addEventListener('resize', report)
    return () => {
      window.removeEventListener('scroll', report)
      window.removeEventListener('resize', report)
    }
  }, [section])
}

export function prefersReducedMotion(): boolean {
  return window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? false
}
