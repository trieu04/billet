import { fireEvent, render, screen, within } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import { WebSessionProvider } from '@/features/auth/session'
import { LandingPage } from './landing-page'

function renderLanding() {
  return render(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter>
        <WebSessionProvider>
          <LandingPage />
        </WebSessionProvider>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('LandingPage', () => {
  it('introduces Billet and links to account creation', () => {
    renderLanding()

    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent(
      'Tiền đi đâu hết rồi? Xem ảnh là nhớ.',
    )
    expect(screen.getAllByRole('link', { name: /Bắt đầu miễn phí/i })[0]).toHaveAttribute(
      'href',
      '/register',
    )
    expect(screen.getByRole('link', { name: 'Chính sách quyền riêng tư' })).toHaveAttribute(
      'href',
      '/privacy',
    )
  })

  it('adds a captured photo to the table and to the total of the day', () => {
    renderLanding()

    const table = screen.getByRole('list', { name: 'Các khoản chi hôm nay' })
    const camera = screen.getByRole('group', { name: 'Chụp thử một khoản chi' })
    expect(within(table).getAllByRole('listitem')).toHaveLength(4)
    expect(camera).toHaveTextContent(/363\.000/)

    fireEvent.click(screen.getByRole('button', { name: 'Chụp thử' }))
    expect(within(table).getByText('Bữa trưa đủ rau')).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent(/Hôm nay chi 428\.000/)

    for (let shot = 0; shot < 3; shot += 1)
      fireEvent.click(screen.getByRole('button', { name: 'Chụp thử' }))
    expect(within(table).getAllByRole('listitem')).toHaveLength(8)
    expect(camera).toHaveTextContent(/949\.000/)

    fireEvent.click(screen.getByRole('button', { name: 'Dọn bàn, chụp lại từ đầu' }))
    expect(within(table).getAllByRole('listitem')).toHaveLength(4)
  })

  it('rearranges the month from calendar to categories to budget', () => {
    renderLanding()

    fireEvent.click(screen.getByRole('button', { name: 'Danh mục' }))
    expect(screen.getByRole('button', { name: 'Danh mục' })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByRole('img', { name: /Ăn uống 2\.680\.000/ })).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Ngân sách' }))
    expect(
      screen.getByRole('img', { name: /Đã chi 6\.240\.000.*8\.000\.000.*còn 1\.760\.000/ }),
    ).toBeInTheDocument()
  })

  it('counts the visit on the closing receipt', () => {
    renderLanding()

    expect(screen.getByText('chưa chụp')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Chụp thử' }))
    expect(screen.getByText('1 tấm')).toBeInTheDocument()
  })

  it('exposes mobile navigation from the menu control', () => {
    renderLanding()

    const menu = screen.getByRole('button', { name: 'Mở menu' })
    fireEvent.click(menu)
    expect(screen.getByRole('navigation', { name: 'Di động' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Đóng menu' })).toHaveAttribute(
      'aria-expanded',
      'true',
    )
  })
})
