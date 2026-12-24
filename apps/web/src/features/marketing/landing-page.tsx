import { ArrowRight, Plus } from 'lucide-react'
import { useCallback, useEffect, useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { useWebSession } from '@/features/auth/session'
import { CaptureTable } from './capture-table'
import './landing.css'
import { LensHero } from './lens-hero'
import { MonthScene } from './month-scene'
import { SiteShell } from './site-shell'
import { VisitReceipt } from './visit-receipt'

const promises = [
  {
    title: 'Không cần nối ngân hàng.',
    copy: 'Billet không đọc số dư hay biến động tài khoản. Sổ chỉ có những gì bạn tự ghi.',
  },
  {
    title: 'Không bán dữ liệu.',
    copy: 'Dữ liệu cá nhân không bị bán, cũng không chia sẻ cho mạng quảng cáo hành vi.',
  },
  {
    title: 'Không lấy ảnh dạy AI.',
    copy: 'Ảnh nhận diện được bạn không dùng để huấn luyện AI dùng chung, trừ khi bạn đồng ý riêng.',
  },
]

const questions = [
  {
    question: 'Quên chụp thì sao?',
    answer:
      'Gõ số tiền là đủ. Ảnh, ghi chú và danh mục đều có thể bỏ trống. Bạn cũng có thể chọn ảnh có sẵn trong máy và sửa lại ngày chi.',
  },
  {
    question: 'Billet có tự ghi khoản chi không?',
    answer:
      'Không. Billet không đọc tài khoản hay thông báo của bạn. Khoản chi chỉ được lưu khi bạn nhập số tiền và bấm lưu.',
  },
  {
    question: 'Đã có ứng dụng cho iPhone và Android chưa?',
    answer:
      'Đang được hoàn thiện. Hiện tại bạn dùng Billet ngay trên trình duyệt của điện thoại hoặc máy tính.',
  },
]

const primaryLink =
  'inline-flex min-h-14 items-center justify-center gap-2 rounded-full bg-ink px-8 py-4 text-lg font-bold text-white transition hover:bg-[#46352b]'

export function LandingPage() {
  const { token, user } = useWebSession()
  const signedIn = Boolean(token)
  const { hash } = useLocation()
  const [discovered, setDiscovered] = useState<ReadonlySet<string>>(new Set())
  const [shots, setShots] = useState(0)
  const discover = useCallback(
    (id: string) => setDiscovered((seen) => (seen.has(id) ? seen : new Set(seen).add(id))),
    [],
  )

  useEffect(() => {
    if (hash) document.getElementById(hash.slice(1))?.scrollIntoView()
  }, [hash])

  return (
    <SiteShell>
      <main className="landing overflow-x-clip text-ink">
        <LensHero onDiscover={discover}>
          <p className="mx-auto max-w-sm font-medium leading-6 sm:text-lg sm:leading-7">
            Trả tiền xong, chụp một tấm và ghi số tiền. Billet giữ thành nhật ký chi tiêu bằng ảnh.
          </p>
          <Link to={signedIn ? '/journal' : '/register'} className={`${primaryLink} mt-5`}>
            {signedIn ? 'Mở nhật ký' : 'Bắt đầu miễn phí'}
            <ArrowRight className="size-5" aria-hidden />
          </Link>
          {signedIn ? (
            <p className="mt-2 text-sm font-medium">
              Bạn đang đăng nhập với {user?.email ?? 'tài khoản của mình'}
            </p>
          ) : null}
        </LensHero>

        <section className="landing-table px-5 pb-16 pt-16 sm:px-8 lg:min-h-[61rem] lg:pt-24">
          <div className="relative mx-auto max-w-[88rem]">
            <div className="relative z-10 mx-auto max-w-3xl text-center">
              <h2 className="landing-title text-4xl sm:text-6xl">
                Ghi một khoản mất bao lâu?{' '}
                <span className="block text-[#fffcf7]">Tách một cái.</span>
              </h2>
              <p className="mx-auto mt-5 max-w-md text-lg font-medium leading-7">
                Bấm chấm san hô thử xem. Ảnh rơi xuống bàn, tổng ngày tự cộng.
              </p>
            </div>
            <CaptureTable onShoot={() => setShots((count) => count + 1)} />
          </div>
        </section>

        <MonthScene />

        <section className="px-5 pt-20 sm:px-8 sm:pt-28">
          <div className="mx-auto max-w-6xl rounded-[32px] bg-ink px-7 py-14 text-[#fffcf7] sm:px-12 sm:py-20">
            <h2 className="landing-title max-w-3xl text-4xl sm:text-6xl">
              Nhật ký này ai xem được?{' '}
              <span className="block text-[#f4a58f]">Mặc định chỉ có bạn.</span>
            </h2>
            <div className="mt-12 grid gap-10 md:grid-cols-3">
              {promises.map((promise) => (
                <div key={promise.title}>
                  <h3 className="text-xl font-bold tracking-tight">{promise.title}</h3>
                  <p className="mt-3 leading-7 text-[#d8ccc0]">{promise.copy}</p>
                </div>
              ))}
            </div>
            <Link
              to="/privacy"
              className="mt-12 inline-flex min-h-11 items-center gap-2 font-bold underline decoration-2 underline-offset-8 hover:text-[#f4a58f]"
            >
              Đọc chính sách đầy đủ <ArrowRight className="size-5" aria-hidden />
            </Link>
          </div>
        </section>

        <section id="faq" className="scroll-mt-20 px-5 py-20 sm:px-8 sm:py-28">
          <div className="mx-auto grid max-w-6xl gap-10 lg:grid-cols-[1fr_1.6fr]">
            <h2 className="landing-title text-4xl sm:text-5xl">Hỏi thêm chút nữa.</h2>
            <div className="border-t-2 border-ink">
              {questions.map((item) => (
                <details key={item.question} className="faq border-b-2 border-ink">
                  <summary className="flex cursor-pointer items-center justify-between gap-6 py-6 text-xl font-bold tracking-tight">
                    {item.question}
                    <Plus className="faq-mark size-6 shrink-0 transition-[rotate]" aria-hidden />
                  </summary>
                  <p className="max-w-xl pb-7 text-[1.0625rem] leading-7 text-ink-soft">
                    {item.answer}
                  </p>
                </details>
              ))}
            </div>
          </div>
        </section>

        <section className="landing-table overflow-hidden px-5 sm:px-8">
          <div className="mx-auto grid max-w-6xl gap-4 md:grid-cols-[1.3fr_1fr] md:gap-12">
            <div className="pb-6 pt-20 sm:pt-28 md:pb-28">
              <h2 className="landing-title text-[2.6rem] sm:text-6xl">
                Ghé chơi hết bao nhiêu?{' '}
                <span className="block text-[#fffcf7]">Không đồng nào.</span>
              </h2>
              <p className="mt-5 max-w-sm text-lg font-medium leading-7">
                Khoản tiếp theo ngoài đời thì có đấy. Nhớ chụp lại nhé.
              </p>
              <Link to={signedIn ? '/journal/new' : '/register'} className={`${primaryLink} mt-8`}>
                {signedIn ? 'Thêm khoản chi' : 'Tạo tài khoản'}
                <ArrowRight className="size-5" aria-hidden />
              </Link>
            </div>
            <VisitReceipt visit={{ discovered: discovered.size, shots }} />
          </div>
        </section>
      </main>
    </SiteShell>
  )
}
