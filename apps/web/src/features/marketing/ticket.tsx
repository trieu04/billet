import type { CSSProperties } from 'react'
import { categoryStyles, type Moment } from './moments'
import { vnd } from './vnd'

/** A photo with a tear-off stub, coloured by category. */
export function Ticket({ moment }: { moment: Moment }) {
  return (
    <figure
      className="ticket"
      style={{ '--stub': categoryStyles[moment.category].color } as CSSProperties}
    >
      <img className="ticket-photo" src={moment.photo} alt={moment.alt} width={560} height={420} />
      <figcaption className="ticket-stub">
        <span className="block truncate text-[13px] font-medium leading-tight">{moment.title}</span>
        <span className="ticket-price mt-0.5 text-lg font-extrabold leading-tight tracking-tight tabular-nums">
          {vnd(moment.amount)}
        </span>
      </figcaption>
    </figure>
  )
}
