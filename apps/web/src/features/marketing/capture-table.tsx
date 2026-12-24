import { RotateCcw } from 'lucide-react'
import { type CSSProperties, useState } from 'react'
import { captureMoments, sumAmounts, tableMoments } from './moments'
import { Ticket } from './ticket'
import { vnd } from './vnd'

type Spot = { x: string; y: string; tilt: string; fromX: string }

/** Where each ticket rests on wide screens; `fromX` points back towards the camera. */
const tableSpots: Spot[] = [
  { x: '1.5%', y: '3.5rem', tilt: '-6deg', fromX: '40px' },
  { x: '83%', y: '2.5rem', tilt: '5deg', fromX: '-40px' },
  { x: '5%', y: '23rem', tilt: '4deg', fromX: '40px' },
  { x: '79.5%', y: '22rem', tilt: '-4deg', fromX: '-40px' },
]

const captureSpots: Spot[] = [
  { x: '17.5%', y: '33rem', tilt: '-5deg', fromX: '20vw' },
  { x: '64.5%', y: '35rem', tilt: '6deg', fromX: '-16vw' },
  { x: '1%', y: '41.5rem', tilt: '-3deg', fromX: '36vw' },
  { x: '83.5%', y: '41rem', tilt: '3deg', fromX: '-34vw' },
]

function spotStyle(spot: Spot, extra: Record<string, string | number> = {}) {
  return {
    '--x': spot.x,
    '--y': spot.y,
    '--tilt': spot.tilt,
    '--from-x': spot.fromX,
    ...extra,
  } as CSSProperties
}

/** A working miniature of the capture flow: press the shutter and the day adds up. */
export function CaptureTable({ onShoot }: { onShoot?: () => void }) {
  const [shots, setShots] = useState(0)
  const captured = captureMoments.slice(0, shots)
  const latest = captured.at(-1)
  const next = captureMoments[shots]
  const total = sumAmounts([...tableMoments, ...captured])

  return (
    <>
      <div
        role="group"
        aria-label="Chụp thử một khoản chi"
        className="relative z-10 mx-auto mt-8 w-full max-w-[19.5rem] rounded-[2.6rem] bg-[#1f1b18] p-3.5 text-[#fffcf7] shadow-[0_30px_60px_-20px_rgb(60_20_10/.65)]"
      >
        <div className="flex items-baseline justify-between px-2.5 pb-3 pt-1.5">
          <span className="text-sm font-medium text-[#d8ccc0]">Hôm nay</span>
          <span className="text-xl font-extrabold tracking-tight tabular-nums">{vnd(total)}</span>
        </div>
        <div className="relative aspect-[1/.86] overflow-hidden rounded-[1.9rem] bg-[#3c2f28]">
          {next ? (
            <>
              <img
                src={next.photo}
                alt={next.alt}
                width={560}
                height={420}
                className="size-full object-cover"
              />
              <p className="absolute inset-x-3 bottom-3 flex items-center justify-between gap-2 rounded-full bg-[#fffcf7] px-4 py-2.5 text-ink">
                <span className="truncate text-[13px] font-medium">{next.title}</span>
                <span className="shrink-0 text-sm font-extrabold tabular-nums">
                  {vnd(next.amount)}
                </span>
              </p>
            </>
          ) : (
            <p className="grid size-full place-content-center gap-2 px-8 text-center">
              <span className="text-2xl font-extrabold tracking-tight">Hết ngày rồi.</span>
              <span className="text-sm leading-6 text-[#d8ccc0]">
                Tám khoản, tám tấm ảnh. Tối nay nhìn lại là nhớ hết.
              </span>
            </p>
          )}
          {shots > 0 ? (
            <span
              key={shots}
              aria-hidden
              className="camera-flash pointer-events-none absolute inset-0 bg-white"
            />
          ) : null}
        </div>
        <div className="flex items-center justify-center gap-5 pb-3 pt-5">
          <button
            type="button"
            className="shutter grid size-14 shrink-0 place-items-center rounded-full text-ink"
            aria-label={next ? 'Chụp thử' : 'Dọn bàn, chụp lại từ đầu'}
            onClick={() => {
              if (next) onShoot?.()
              setShots(next ? shots + 1 : 0)
            }}
          >
            {next ? null : <RotateCcw className="size-6" aria-hidden />}
          </button>
          <span aria-hidden className="whitespace-nowrap text-sm font-semibold">
            {next ? 'Bấm để chụp thử' : 'Dọn bàn, chụp lại'}
          </span>
        </div>
        <p role="status" className="sr-only">
          {latest
            ? `Đã lưu ${latest.title}, ${vnd(latest.amount)}. Hôm nay chi ${vnd(total)}.`
            : ''}
        </p>
      </div>

      <ul
        aria-label="Các khoản chi hôm nay"
        className="mx-auto mt-12 grid max-w-md grid-cols-2 gap-x-4 gap-y-6 lg:static lg:m-0 lg:block lg:max-w-none"
      >
        {captured.map((moment, index) => (
          <li
            key={moment.id}
            className="table-ticket ticket-drop"
            style={spotStyle(captureSpots[index]!, { order: -1 - index, '--from-y': '-60px' })}
          >
            <Ticket moment={moment} />
          </li>
        ))}
        {tableMoments.map((moment, index) => (
          <li
            key={moment.id}
            className="table-ticket ticket-drop"
            style={spotStyle(tableSpots[index]!, { '--delay': `${120 + index * 130}ms` })}
          >
            <Ticket moment={moment} />
          </li>
        ))}
      </ul>
    </>
  )
}
