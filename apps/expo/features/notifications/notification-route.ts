/**
 * Maps a push payload to an in-app route. Only known destinations are accepted, so a payload
 * can never navigate to an arbitrary screen or URL.
 */
export type NotificationRoute =
  | { pathname: '/capture' }
  | { pathname: '/statistics'; params: { period?: 'week' | 'month'; date?: string } }
  | { pathname: '/expense'; params: { id: string } }

export const JOURNAL_REMINDER_CATEGORY = 'journal-reminder'
export const CAPTURE_NOW_ACTION = 'capture-now'

const ID = /^[1-9]\d{0,19}$/
const LOCAL_DATE = /^\d{4}-\d{2}-\d{2}$/

export function routeFromNotificationData(
  data: Readonly<Record<string, unknown>> | null | undefined,
  actionId?: string | null,
): NotificationRoute | null {
  if (actionId === CAPTURE_NOW_ACTION) return { pathname: '/capture' }
  const value = data?.route
  if (typeof value !== 'string' || !value.startsWith('/')) return null

  let url: URL
  try {
    url = new URL(value, 'billet://app')
  } catch {
    return null
  }
  if (url.host !== 'app') return null

  switch (url.pathname) {
    case '/capture':
      return { pathname: '/capture' }
    case '/statistics': {
      const period = url.searchParams.get('period')
      if (period !== 'week' && period !== 'month') return { pathname: '/statistics', params: {} }
      const date = url.searchParams.get('date')
      return {
        pathname: '/statistics',
        params: date && LOCAL_DATE.test(date) ? { period, date } : { period },
      }
    }
    case '/expense': {
      const id = url.searchParams.get('id')
      return id && ID.test(id) ? { pathname: '/expense', params: { id } } : null
    }
    default: {
      const expense = /^\/expense\/([1-9]\d{0,19})$/.exec(url.pathname)
      return expense ? { pathname: '/expense', params: { id: expense[1] } } : null
    }
  }
}
