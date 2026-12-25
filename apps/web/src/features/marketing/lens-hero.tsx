import { type PointerEvent, type ReactNode, useEffect, useRef } from 'react'
import { type StatementLine, statementLines } from './moments'
import { prefersReducedMotion, useScrollProgress } from './use-scroll-progress'
import { vnd } from './vnd'

type Point = { x: number; y: number }

/** Where the lens travels on arrival, as fractions of the stage, before it rests on a cell. */
const TOUR: Point[] = [
  { x: 0.12, y: 0.2 },
  { x: 0.5, y: 0.36 },
]
/** Centre of the last cell: two columns on phones, five from the `48rem` breakpoint up. */
const restPoint = (stageWidth: number): Point => ({ x: stageWidth < 768 ? 0.75 : 0.9, y: 0.87 })
const TOUR_STOP_MS = 1300
/** Inner radius of the bowl in the 100 x 160 drawing of `LensFrame`. */
const GLASS_RADIUS = 40
/** The open lens covers the whole stage at this share of the scroll. */
const OPEN_AT = 0.8

/**
 * A cold bank statement with the "b" of the logo as a magnifier over it. Both walls share one
 * layout, so whatever sits under the lens is the photo behind that exact line.
 */
export function LensHero({
  children,
  onDiscover,
}: {
  children: ReactNode
  onDiscover: (id: string) => void
}) {
  const section = useRef<HTMLElement>(null)
  const stage = useRef<HTMLDivElement>(null)
  const lens = useRef({
    now: { x: 0, y: 0 },
    target: { x: 0, y: 0 },
    open: 0,
    frame: 0,
    touched: false,
  })

  function paint() {
    const element = stage.current
    if (!element) return
    const { now, open } = lens.current
    const { clientWidth: width, clientHeight: height } = element
    const rest = restRadius(width)
    const cover = Math.hypot(Math.max(now.x, width - now.x), Math.max(now.y, height - now.y))
    const radius = rest + (cover - rest) * open ** 2
    element.style.setProperty('--lens-x', `${now.x}px`)
    element.style.setProperty('--lens-y', `${now.y}px`)
    element.style.setProperty('--lens-r', `${radius}px`)
    element.style.setProperty('--lens-scale', String(radius / GLASS_RADIUS))
  }

  function glide() {
    const state = lens.current
    if (state.frame) return
    const step = () => {
      const dx = state.target.x - state.now.x
      const dy = state.target.y - state.now.y
      const settled = Math.hypot(dx, dy) < 0.5
      const ease = settled || prefersReducedMotion() ? 1 : state.touched ? 0.2 : 0.06
      state.now = { x: state.now.x + dx * ease, y: state.now.y + dy * ease }
      paint()
      state.frame = settled ? 0 : requestAnimationFrame(step)
    }
    state.frame = requestAnimationFrame(step)
  }

  useEffect(() => {
    const state = lens.current
    const moveTo = (stop: Point) => {
      if (!stage.current || state.touched) return
      state.target = {
        x: stop.x * stage.current.clientWidth,
        y: stop.y * stage.current.clientHeight,
      }
      glide()
    }
    const rest = () => restPoint(stage.current?.clientWidth ?? 0)
    const stops = prefersReducedMotion() ? [rest()] : [...TOUR, rest()]
    moveTo(stops[0]!)
    state.now = { ...state.target }
    paint()
    const timers = stops
      .slice(1)
      .map((stop, index) => setTimeout(() => moveTo(stop), TOUR_STOP_MS * (index + 1)))
    const onResize = () => moveTo(rest())
    window.addEventListener('resize', onResize)
    return () => {
      timers.forEach(clearTimeout)
      window.removeEventListener('resize', onResize)
      cancelAnimationFrame(state.frame)
      state.frame = 0
    }
    // The lens lives in refs; this only sets up the arrival tour once.
    // oxlint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  useScrollProgress(section, (progress) => {
    lens.current.open = Math.min(1, progress / OPEN_AT)
    paint()
  })

  function follow(event: PointerEvent<HTMLDivElement>) {
    const element = stage.current
    if (!element) return
    const box = element.getBoundingClientRect()
    lens.current.touched = true
    lens.current.target = { x: event.clientX - box.left, y: event.clientY - box.top }
    glide()
    for (const cell of element.querySelectorAll<HTMLElement>('[data-line]')) {
      const { left, right, top, bottom } = cell.getBoundingClientRect()
      const inside =
        event.clientX > left &&
        event.clientX < right &&
        event.clientY > top &&
        event.clientY < bottom
      if (inside) onDiscover(cell.dataset.line!)
    }
  }

  return (
    <section ref={section} className="lens-hero">
      <h1 className="sr-only">Tiền đi đâu hết rồi? Xem ảnh là nhớ.</h1>
      <div ref={stage} className="lens-stage" onPointerMove={follow} onPointerDown={follow}>
        <div aria-hidden className="lens-wall bank-wall">
          {statementLines.map((line) => (
            <BankCell key={line.id} line={line} />
          ))}
          <div className="lens-center">
            <p className="landing-title lens-headline">
              Tiền đi đâu
              <br />
              hết rồi?
            </p>
            <div className="lens-rest" />
          </div>
        </div>
        <div aria-hidden className="lens-wall photo-wall">
          {statementLines.map((line) => (
            <PhotoCell key={line.id} line={line} />
          ))}
          <div className="lens-center">
            <p className="landing-title lens-headline text-[#fffcf7]">
              Xem ảnh
              <br />
              là nhớ.
            </p>
            <div className="lens-rest" />
          </div>
        </div>
        <LensFrame />
        <div className="lens-wall pointer-events-none">
          <div className="lens-center">
            <div aria-hidden className="landing-title lens-headline invisible">
              Xem
              <br />
              ảnh
            </div>
            <div className="lens-rest pointer-events-auto">{children}</div>
          </div>
        </div>
      </div>
    </section>
  )
}

function restRadius(stageWidth: number): number {
  return Math.min(150, Math.max(74, stageWidth * 0.105))
}

function BankCell({ line }: { line: StatementLine }) {
  return (
    <div className="lens-cell bank-cell" data-line={line.id}>
      <span>{line.time}</span>
      <span className="bank-amount">-{vnd(line.amount)}</span>
      <span className="truncate">{line.reference}</span>
    </div>
  )
}

function PhotoCell({ line }: { line: StatementLine }) {
  return (
    <div className="lens-cell photo-cell">
      <img src={line.photo} alt="" className="size-full object-cover" />
      <span className="photo-story">
        <span>{line.story}</span>
        <span className="font-extrabold tabular-nums">{vnd(line.amount)}</span>
      </span>
    </div>
  )
}

/** The logo's "b": its bowl is the glass, its stem is the handle. */
function LensFrame() {
  return (
    <svg aria-hidden viewBox="0 0 100 160" fill="none" className="lens-frame">
      <g stroke="currentColor" strokeWidth="10">
        <path d="M50 65A45 45 0 0 1 95 110A45 45 0 0 1 50 155H5V110A45 45 0 0 1 50 65Z" />
        <path d="M5 20V110" />
      </g>
    </svg>
  )
}
