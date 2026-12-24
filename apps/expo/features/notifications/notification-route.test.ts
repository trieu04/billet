import { describe, expect, it } from 'vitest'

import { CAPTURE_NOW_ACTION, routeFromNotificationData } from './notification-route'

describe('routeFromNotificationData', () => {
  it.each([
    ['/capture', { pathname: '/capture' }],
    ['/statistics?period=month', { pathname: '/statistics', params: { period: 'month' } }],
    [
      '/statistics?period=week&date=2026-12-14',
      { pathname: '/statistics', params: { period: 'week', date: '2026-12-14' } },
    ],
    ['/statistics?period=week&date=../x', { pathname: '/statistics', params: { period: 'week' } }],
    ['/statistics?period=year', { pathname: '/statistics', params: {} }],
    ['/expense/42', { pathname: '/expense', params: { id: '42' } }],
    ['/expense?id=42', { pathname: '/expense', params: { id: '42' } }],
  ])('opens %s', (route, expected) => {
    expect(routeFromNotificationData({ route })).toEqual(expected)
  })

  it.each([
    undefined,
    null,
    {},
    { route: 42 },
    { route: 'capture' },
    { route: '//evil.example/capture' },
    { route: 'https://evil.example/capture' },
    { route: '/settings' },
    { route: '/expense/abc' },
    { route: '/expense/0' },
    { route: '/expense?id=1;DROP' },
  ])('ignores %j', (data) => {
    expect(routeFromNotificationData(data)).toBeNull()
  })

  it('opens the camera from the reminder action whatever the route says', () => {
    expect(routeFromNotificationData({ route: '/settings' }, CAPTURE_NOW_ACTION)).toEqual({
      pathname: '/capture',
    })
  })
})
