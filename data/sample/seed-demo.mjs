#!/usr/bin/env node
// Creates (or signs in to) a store-review demo account and fills it with sample expenses through
// the public API. The password and the emailed code are typed by the person running it; nothing is
// stored. See README.md.
//
//   node data/sample/seed-demo.mjs [--api https://billet.devt.vn/api/v1]

import { resolveMx } from 'node:dns/promises'
import { readFile } from 'node:fs/promises'
import { dirname, join } from 'node:path'
import { createInterface } from 'node:readline'
import { fileURLToPath } from 'node:url'

const mediaDirectory = join(
  dirname(fileURLToPath(import.meta.url)),
  'object-storage',
  'media',
  'sample',
)
const apiFlag = process.argv.indexOf('--api')
const api = (apiFlag > 0 ? process.argv[apiFlag + 1] : 'https://billet.devt.vn/api/v1').replace(
  /\/$/,
  '',
)

const TIMEZONE = 'Asia/Ho_Chi_Minh'
const PASSWORD_RULE = /^(?=.*[a-z])(?=.*[A-Z])(?=.*\d).{8,128}$/

// [days ago, local time, category, amount, caption, merchant, location, photo]
const EXPENSES = [
  [
    0,
    '08:10',
    'food',
    45000,
    'Cà phê sáng trước giờ làm',
    'Quán góc phố',
    'Quận 1',
    'morning-coffee',
  ],
  [1, '12:15', 'food', 65000, 'Bữa trưa ấm bụng', 'Phở Hà Nội', 'Quận 3', 'pho-lunch'],
  [1, '18:20', 'transport', 15000, 'Gửi xe', 'Bãi giữ xe', 'Quận 1', null],
  [
    2,
    '18:30',
    'shopping',
    328000,
    'Đi chợ cho cả tuần',
    'Siêu thị An Nam',
    'Bình Thạnh',
    'grocery-basket',
  ],
  [
    3,
    '09:20',
    'education',
    215000,
    'Cuốn sách cho cuối tuần',
    'Nhà sách Trung tâm',
    'Quận 1',
    'bookstore',
  ],
  [4, '19:15', 'food', 486000, 'Bữa tối cùng gia đình', 'Bếp Nhà', 'Phú Nhuận', 'family-dinner'],
  [
    5,
    '07:45',
    'transport',
    42000,
    'Chuyến xe sáng đi làm',
    'Xe ôm công nghệ',
    null,
    'motorbike-ride',
  ],
  [
    7,
    '20:10',
    'entertainment',
    240000,
    'Xem phim cuối tuần',
    'Rạp chiếu phim',
    'Quận 7',
    'weekend-cinema',
  ],
  [
    9,
    '10:05',
    'shopping',
    390000,
    'Đèn mới cho góc làm việc',
    'Cửa hàng nội thất',
    'Quận 2',
    'desk-lamp',
  ],
  [11, '12:00', 'bills', 742000, 'Tiền điện trong tháng', 'Điện lực', null, 'electric-bill'],
  [
    13,
    '17:40',
    'other',
    180000,
    'Bó hoa nhỏ tặng bạn',
    'Tiệm hoa đầu ngõ',
    'Quận 3',
    'flower-gift',
  ],
  [15, '08:00', 'food', 45000, 'Cà phê đầu tuần', 'Quán góc phố', 'Quận 1', 'morning-coffee'],
  [18, '12:20', 'food', 70000, 'Phở tái thêm trứng', 'Phở Hà Nội', 'Quận 3', 'pho-lunch'],
  [
    21,
    '18:10',
    'shopping',
    275000,
    'Rau và trái cây',
    'Siêu thị An Nam',
    'Bình Thạnh',
    'grocery-basket',
  ],
  [24, '08:30', 'health', 120000, 'Vitamin', 'Nhà thuốc', 'Quận 3', null],
  [28, '19:30', 'food', 420000, 'Sinh nhật mẹ', 'Bếp Nhà', 'Phú Nhuận', 'family-dinner'],
  [32, '07:50', 'transport', 38000, 'Đi làm ngày mưa', 'Xe ôm công nghệ', null, 'motorbike-ride'],
  [35, '09:10', 'education', 160000, 'Sách cũ', 'Nhà sách Trung tâm', 'Quận 1', 'bookstore'],
  [40, '12:00', 'bills', 698000, 'Tiền điện tháng trước', 'Điện lực', null, 'electric-bill'],
  [44, '08:15', 'food', 45000, 'Cà phê sáng', 'Quán góc phố', 'Quận 1', 'morning-coffee'],
  [
    49,
    '20:00',
    'entertainment',
    210000,
    'Suất chiếu muộn',
    'Rạp chiếu phim',
    'Quận 7',
    'weekend-cinema',
  ],
]

let accessToken = null

async function call(method, path, body, contentType = 'application/json') {
  const response = await fetch(`${api}${path}`, {
    method,
    headers: {
      ...(accessToken ? { authorization: `Bearer ${accessToken}` } : {}),
      ...(body === undefined ? {} : { 'content-type': contentType }),
    },
    body: body === undefined || Buffer.isBuffer(body) ? body : JSON.stringify(body),
    signal: AbortSignal.timeout(30_000),
  })
  const text = await response.text()
  const data = text ? JSON.parse(text) : null
  if (!response.ok) {
    const message = data?.message ?? data?.error?.message ?? response.statusText
    throw new Error(`${method} ${path}: ${response.status} ${[].concat(message).join(', ')}`)
  }
  return data
}

let muted = false
const prompt = createInterface({
  input: process.stdin,
  output: process.stdout,
  terminal: process.stdin.isTTY,
})
const write = prompt._writeToOutput?.bind(prompt)
// Hide typed characters while a password is entered, but keep the question when the line is redrawn.
if (write)
  prompt._writeToOutput = (text) => {
    if (!muted) write(text)
    else if (text.startsWith(prompt.getPrompt())) write(prompt.getPrompt())
  }
const lines = prompt[Symbol.asyncIterator]()

async function ask(question, { hidden = false } = {}) {
  prompt.setPrompt(question)
  prompt.prompt()
  muted = hidden
  const { value, done } = await lines.next()
  muted = false
  if (hidden) process.stdout.write('\n')
  if (done) throw new Error('Đã dừng')
  return hidden ? value : value.trim()
}

/** Asks until the address belongs to a domain that accepts mail; example.com, for one, does not. */
async function askEmail() {
  for (;;) {
    const email = (await ask('Email của tài khoản demo (phải nhận được thư): ')).toLowerCase()
    const domain = /^[^\s@]+@([^\s@]+\.[^\s@]+)$/.exec(email)?.[1]
    if (!domain) {
      console.log('Email chưa đúng, nhập lại nhé.')
      continue
    }
    try {
      if ((await resolveMx(domain)).some(({ exchange }) => exchange && exchange !== '.'))
        return email
    } catch (error) {
      // Only a definite "no mail server" answer rejects the address, not a DNS failure.
      if (error.code !== 'ENOTFOUND' && error.code !== 'ENODATA') return email
    }
    console.log(`${domain} không nhận thư nên sẽ không có mã xác minh, dùng email khác nhé.`)
  }
}

async function askNewPassword() {
  for (;;) {
    const password = await ask('Mật khẩu (từ 8 ký tự, có chữ hoa, chữ thường, số): ', {
      hidden: true,
    })
    if (!PASSWORD_RULE.test(password)) {
      console.log('Mật khẩu chưa đủ mạnh, nhập lại nhé.')
      continue
    }
    if ((await ask('Nhập lại mật khẩu: ', { hidden: true })) === password) return password
    console.log('Hai lần nhập không khớp, nhập lại nhé.')
  }
}

async function register(email) {
  const username = (await ask('Tên đăng nhập [billet_review]: ')) || 'billet_review'
  const password = await askNewPassword()
  await call('POST', '/auth/register/verification/request', { method: 'email', email })
  let verificationToken = null
  while (!verificationToken) {
    const code = await ask('Mã 4 số vừa gửi tới email: ')
    try {
      const contact = { method: 'email', email, code }
      ;({ verificationToken } = await call('POST', '/auth/register/verification/confirm', contact))
    } catch (error) {
      console.log(error.message)
    }
  }
  return call('POST', '/auth/register', {
    username,
    email,
    displayName: 'Billet Review',
    password,
    verificationTokens: [verificationToken],
  })
}

function occurredAt(daysAgo, time) {
  const day = new Date(Date.now() - daysAgo * 86_400_000)
  const date = new Intl.DateTimeFormat('en-CA', { timeZone: TIMEZONE }).format(day)
  return new Date(`${date}T${time}:00+07:00`)
}

async function upload(photo) {
  const bytes = await readFile(join(mediaDirectory, `${photo}.jpg`))
  const media = await call('POST', '/media', { mimeType: 'image/jpeg', sizeBytes: bytes.length })
  await call('PUT', `/media/${media.id}/content`, bytes, 'image/jpeg')
  return media.id
}

async function seed() {
  const categories = await call('GET', '/categories')
  const categoryId = (code) => categories.find((category) => category.code === code)?.id
  let saved = 0
  for (const [index, row] of EXPENSES.entries()) {
    const [daysAgo, time, code, amount, caption, merchant, location, photo] = row
    const at = occurredAt(daysAgo, time)
    if (at > new Date()) continue
    await call('POST', '/expenses', {
      amountMinor: String(amount),
      currency: 'VND',
      occurredAt: at.toISOString(),
      occurredTimezone: TIMEZONE,
      categoryId: categoryId(code),
      ...(photo ? { mediaAssetId: await upload(photo) } : {}),
      caption,
      merchant,
      ...(location ? { location } : {}),
      idempotencyKey: `demo-seed-${index}`,
    })
    saved += 1
    process.stdout.write(`\rĐã lưu ${saved} khoản chi`)
  }
  process.stdout.write('\n')
  const month = new Intl.DateTimeFormat('en-CA', { timeZone: TIMEZONE }).format().slice(0, 7)
  await call('PUT', '/budgets', { month, currency: 'VND', limitMinor: '5000000' })
  await call('PUT', `/budgets/categories/${categoryId('food')}`, {
    month,
    currency: 'VND',
    limitMinor: '2000000',
  })
}

/** Reads back what the iOS app needs on its main screens. */
async function verify() {
  const profile = await call('GET', '/profile')
  const required = ['budgetAlertsEnabled', 'summaryEnabled', 'notificationAmountsHidden']
  const missing = required.filter((key) => typeof profile.settings?.[key] !== 'boolean')
  const all = await call('GET', '/expenses?limit=100&currency=VND')
  const search = await call('GET', '/expenses?limit=100&currency=VND&q=pho%20ha%20noi')
  const places = await call('GET', '/expenses/places?currency=VND')
  const budget = await call('GET', '/budgets?currency=VND')
  const photo = all.data.find((expense) => expense.mediaAssetId)
  if (photo) {
    const response = await fetch(`${api}/media/${photo.mediaAssetId}/content`, {
      headers: { authorization: `Bearer ${accessToken}` },
    })
    if (!response.ok) throw new Error(`Không tải được ảnh: ${response.status}`)
  }
  const checks = [
    ['Hồ sơ và cài đặt đủ trường', missing.length === 0],
    ['Có khoản chi', all.data.length > 0],
    ['Tải được ảnh', Boolean(photo)],
    ['Tìm kiếm lọc đúng', search.data.length > 0 && search.data.length < all.data.length],
    ['Có gợi ý nơi chi', places.length > 0],
    ['Có ngân sách danh mục', budget.categories?.length > 0],
  ]
  for (const [label, ok] of checks) console.log(`${ok ? '✓' : '✗'} ${label}`)
  if (checks.some(([, ok]) => !ok)) throw new Error('Có mục kiểm tra chưa đạt')
  return profile
}

async function main() {
  console.log(`Máy chủ: ${api}`)
  console.log('Tạo tài khoản nghĩa là bạn đồng ý với https://billet.devt.vn/terms\n')
  const email = await askEmail()
  const { emailAvailable } = await call('POST', '/auth/register/availability', { email })
  let session
  if (emailAvailable) {
    session = await register(email)
  } else {
    console.log('Email này đã có tài khoản, đăng nhập để tiếp tục.')
    const password = await ask('Mật khẩu: ', { hidden: true })
    session = await call('POST', '/auth/login', { identifier: email, password })
  }
  if (session.requiresMfa)
    throw new Error('Tài khoản đang bật xác thực hai bước; App Review không đăng nhập được')
  accessToken = session.accessToken

  const existing = await call('GET', '/expenses?limit=1')
  if (existing.data.length > 0) console.log('Tài khoản đã có khoản chi, bỏ qua bước nạp dữ liệu.')
  else await seed()

  const profile = await verify()
  console.log(`\nXong. Đăng nhập trên app bằng: ${profile.username}`)
}

main()
  .catch((error) => {
    console.error(`\nLỗi: ${error.message}`)
    process.exitCode = 1
  })
  .finally(() => prompt.close())
