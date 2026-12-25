import { useEffect, useRef, useState } from 'react'

export type Visit = { discovered: number; shots: number }

/** The page keeps a record of the visit the way Billet keeps a record of a day. */
export function VisitReceipt({ visit }: { visit: Visit }) {
  const paper = useRef<HTMLDivElement>(null)
  const [startedAt] = useState(() => Date.now())
  const [minutes, setMinutes] = useState(0)
  const [printed, setPrinted] = useState(() => typeof IntersectionObserver === 'undefined')

  useEffect(() => {
    if (!paper.current || typeof IntersectionObserver === 'undefined') return
    const observer = new IntersectionObserver(
      ([entry]) => {
        if (!entry?.isIntersecting) return
        setMinutes(Math.floor((Date.now() - startedAt) / 60_000))
        setPrinted(true)
      },
      { threshold: 0.15 },
    )
    observer.observe(paper.current)
    return () => observer.disconnect()
  }, [startedAt])

  const lines = [
    { label: 'Soi sao kê', value: visit.discovered ? `${visit.discovered} khoản` : 'chưa soi' },
    { label: 'Chụp thử', value: visit.shots ? `${visit.shots} tấm` : 'chưa chụp' },
    { label: 'Ngồi lại', value: minutes ? `${minutes} phút` : 'chưa tới 1 phút' },
  ]

  return (
    <div ref={paper} className="receipt-printer">
      <div aria-hidden className="receipt-slot" />
      <div className="receipt-window">
        <div className="receipt" data-printed={printed}>
          <p className="text-center text-lg font-extrabold tracking-tight">Lượt ghé hôm nay</p>
          <dl className="mt-5 grid gap-3 border-y-2 border-dashed border-ink/30 py-5">
            {lines.map((line) => (
              <div key={line.label} className="flex justify-between gap-4">
                <dt>{line.label}</dt>
                <dd className="font-bold tabular-nums">{line.value}</dd>
              </div>
            ))}
          </dl>
          <p className="mt-5 flex items-baseline justify-between">
            <span className="font-bold">Tổng cộng</span>
            <span className="text-5xl font-extrabold tracking-[-0.05em]">0 ₫</span>
          </p>
          <p className="mt-5 text-sm leading-6 text-muted">
            Phiếu này chỉ nằm trên trang, không gửi đi đâu. Tải lại là mất.
          </p>
        </div>
      </div>
    </div>
  )
}
