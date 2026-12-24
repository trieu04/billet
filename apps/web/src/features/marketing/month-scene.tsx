import { type CSSProperties, useRef, useState } from 'react'
import { formatCompactMoney } from '@/lib/money'
import {
  categoryOrder,
  categoryStyles,
  type MonthPhoto,
  monthBudget,
  monthPhotos,
  monthTotal,
  sumAmounts,
} from './moments'
import { prefersReducedMotion, useScrollProgress } from './use-scroll-progress'
import { vnd } from './vnd'

/** Percentages of the board, plus a tilt in degrees. */
type Box = { left: number; top: number; width: number; height: number; tilt?: number }

const DAYS = 31
/** December 2026 starts on a Tuesday. */
const LEADING_BLANKS = 1
const COLUMN = 100 / 7
const ROW = 20

function calendarBox(day: number): Box {
  const cell = day - 1 + LEADING_BLANKS
  return {
    left: (cell % 7) * COLUMN + 0.6,
    top: Math.floor(cell / 7) * ROW + 0.8,
    width: COLUMN - 1.2,
    height: ROW - 1.6,
  }
}

/** A sunflower spiral: an even pile that still looks thrown down. */
function pileBox(index: number): Box {
  const angle = index * 2.4
  const reach = Math.sqrt(index / monthPhotos.length)
  return {
    left: 38 + Math.cos(angle) * reach * 38,
    top: 36 + Math.sin(angle) * reach * 36,
    width: 24,
    height: 26,
    tilt: ((index * 37) % 31) - 15,
  }
}

const STACK_FLOOR = 90
const STACK_HEIGHT = 80
const categoryTotals = categoryOrder.map((category) => ({
  category,
  amount: sumAmounts(monthPhotos.filter((photo) => photo.category === category)),
}))
const largestTotal = Math.max(...categoryTotals.map((item) => item.amount))

const stackHeight = (amount: number) => (amount / largestTotal) * STACK_HEIGHT

/** Each photo is as tall as its amount, so the pile per category is a true bar. */
function stackBox(photo: MonthPhoto, index: number): Box {
  const below = sumAmounts(
    monthPhotos.slice(0, index).filter((other) => other.category === photo.category),
  )
  const height = stackHeight(photo.amount)
  return {
    left: categoryOrder.indexOf(photo.category) * 20 + 1,
    top: STACK_FLOOR - stackHeight(below) - height,
    width: 18,
    height: height - 0.35,
  }
}

/** Each photo is as wide as its share of the budget. */
function budgetBox(photo: MonthPhoto, index: number): Box {
  const before = sumAmounts(monthPhotos.slice(0, index))
  return {
    left: (before / monthBudget) * 100,
    top: 30,
    width: (photo.amount / monthBudget) * 100 - 0.25,
    height: 42,
  }
}

const steps = [
  {
    label: 'Xấp ảnh',
    question: 'Chụp cả tháng rồi để làm gì?',
    answer: 'Đổ hết ra bàn đi.',
    copy: `${monthPhotos.length} khoản chi, ${monthPhotos.length} tấm ảnh. Bạn lo phần chụp, phần xếp để Billet.`,
    background: '#f7f2ea',
    place: (_photo: MonthPhoto, index: number) => pileBox(index),
  },
  {
    label: 'Lịch',
    question: 'Hôm đó mình đi đâu nhỉ?',
    answer: 'Mở lịch là thấy.',
    copy: 'Ảnh về đúng ngày của nó. Bấm vào một ngày để xem lại từng khoản.',
    background: '#cfe0c8',
    place: (photo: MonthPhoto) => calendarBox(photo.day),
  },
  {
    label: 'Danh mục',
    question: 'Sao hết nhanh thế?',
    answer: 'Nhìn chồng cao nhất.',
    copy: 'Vẫn những tấm ảnh ấy, xếp theo danh mục. Khoản càng lớn, ảnh càng cao.',
    background: '#c9b6e4',
    place: stackBox,
  },
  {
    label: 'Ngân sách',
    question: 'Còn tiêu được bao nhiêu?',
    answer: 'Đúng khoảng trống kia.',
    copy: 'Đặt một mức cho cả tháng. Mỗi khoản chi lấp thêm một lát.',
    background: '#f6c85f',
    place: budgetBox,
  },
]

const boardLabels = [
  'Xấp ảnh chi tiêu của tháng 12',
  'Lịch tháng 12 với ảnh chi tiêu trên từng ngày',
  `Chi tiêu tháng 12 theo danh mục: ${categoryTotals
    .map((item) => `${categoryStyles[item.category].label} ${vnd(item.amount)}`)
    .join(', ')}`,
  `Đã chi ${vnd(monthTotal)} trên ngân sách ${vnd(monthBudget)}, còn ${vnd(monthBudget - monthTotal)}`,
]

function boxStyle({ left, top, width, height, tilt = 0 }: Box): CSSProperties {
  return {
    left: `${left}%`,
    top: `${top}%`,
    width: `${width}%`,
    height: `${height}%`,
    rotate: `${tilt}deg`,
  }
}

/** One month of photos that rearranges itself into every view the app offers. */
export function MonthScene() {
  const section = useRef<HTMLElement>(null)
  const [step, setStep] = useState(0)
  const current = steps[step]!

  useScrollProgress(section, (progress) =>
    setStep(Math.min(steps.length - 1, Math.floor(progress * steps.length))),
  )

  function goTo(index: number) {
    setStep(index)
    const element = section.current
    if (!element) return
    const top = element.getBoundingClientRect().top + window.scrollY - 80
    const distance = element.offsetHeight - (window.innerHeight - 80)
    if (distance > 0)
      window.scrollTo({
        top: top + ((index + 0.5) / steps.length) * distance,
        behavior: 'instant',
      })
  }

  return (
    <section
      ref={section}
      id="how-it-works"
      className="month-scene"
      style={{ backgroundColor: current.background }}
    >
      <div className="month-stage mx-auto max-w-[84rem] px-5 sm:px-8">
        <div className="flex flex-col">
          <div aria-live="polite" className="month-text">
            <div key={step} className={prefersReducedMotion() ? '' : 'month-enter'}>
              <h2 className="landing-title text-[1.9rem] sm:text-5xl xl:text-6xl">
                {current.question} <span className="block text-[#8a2f1a]">{current.answer}</span>
              </h2>
              <p className="mt-3 max-w-md leading-6 text-ink-soft sm:mt-5 sm:text-lg sm:leading-7">
                {current.copy}
              </p>
            </div>
          </div>
          <div
            role="group"
            aria-label="Cách xếp ảnh"
            className="mt-4 flex gap-1.5 sm:mt-8 sm:gap-2"
          >
            {steps.map((item, index) => (
              <button
                key={item.label}
                type="button"
                aria-pressed={index === step}
                onClick={() => goTo(index)}
                className="month-pill"
              >
                {item.label}
              </button>
            ))}
          </div>
        </div>

        <div role="img" aria-label={boardLabels[step]} className="month-board">
          <div className="month-layer" data-on={step === 1}>
            {Array.from({ length: DAYS }, (_, index) => (
              <span key={index} className="month-day" style={boxStyle(calendarBox(index + 1))}>
                {index + 1}
              </span>
            ))}
          </div>
          <div className="month-layer" data-on={step === 3}>
            <span
              className="month-tube"
              style={boxStyle({ left: 0, top: 30, width: 100, height: 42 })}
            />
          </div>

          {monthPhotos.map((photo, index) => (
            <span
              key={photo.day}
              className="month-photo"
              data-step={step}
              style={{
                ...boxStyle(current.place(photo, index)),
                transitionDelay: `${index * 14}ms`,
              }}
            >
              <img
                src={photo.photo}
                alt=""
                style={photo.crop ? { transformOrigin: photo.crop, scale: '1.9' } : undefined}
              />
              <span className="month-photo-day">{photo.day}</span>
            </span>
          ))}

          <div className="month-layer" data-on={step === 2}>
            {categoryTotals.map(({ category, amount }, index) => (
              <span key={category}>
                <span
                  className="month-stack-total"
                  style={{
                    left: `${index * 20}%`,
                    bottom: `${100 - STACK_FLOOR + stackHeight(amount) + 1}%`,
                  }}
                >
                  {formatCompactMoney(String(amount), 'VND')}
                </span>
                <span className="month-stack-label" style={{ left: `${index * 20}%` }}>
                  {categoryStyles[category].label}
                </span>
              </span>
            ))}
          </div>
          <div className="month-layer font-semibold" data-on={step === 3}>
            <p className="absolute bottom-[73%] left-0">
              Đã chi
              <strong className="month-figure">{vnd(monthTotal)}</strong>
            </p>
            <p className="absolute right-0 top-[75%] text-right">
              Còn lại
              <strong className="month-figure">{vnd(monthBudget - monthTotal)}</strong>
            </p>
          </div>
        </div>
      </div>
    </section>
  )
}
