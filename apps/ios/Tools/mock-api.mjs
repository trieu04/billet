#!/usr/bin/env node
// In-memory stand-in for the Billet API, for UI tests and for looking at the app without a database.
// It answers the shapes the app reads and does not enforce the server's rules.
//   node Tools/mock-api.mjs [--empty]   (--empty starts with an account that has no expenses)
import { randomUUID } from 'node:crypto'
import { readFileSync, readdirSync } from 'node:fs'
import { createServer } from 'node:http'

const PORT = 6701
const BASE = '/api/v1'
const OFFSET = 7 * 3_600_000 // Asia/Ho_Chi_Minh
const DAY = 86_400_000
const samples = new URL('../Billet/Resources/Placeholders/', import.meta.url)

let state
function reset(empty) {
  let id = 100
  const category = (key, code, name, color, icon) => ({
    id: key,
    code,
    name,
    color,
    icon,
    usageCount: 3,
    isCustom: false,
  })
  state = {
    nextId: () => String((id += 1)),
    user: { id: '1', username: 'devt', email: 'devt@billet.local', displayName: 'Minh Anh' },
    settings: {
      defaultCurrency: 'VND',
      timezone: 'Asia/Ho_Chi_Minh',
      appearance: 'system',
      reminderEnabled: false,
      reminderTime: null,
      suggestionsEnabled: true,
      ruleLearningEnabled: true,
      suggestionLocationEnabled: false,
      budgetCycleStartDay: 1,
      budgetAlertsEnabled: true,
      introCompletedAt: empty ? null : new Date().toISOString(),
      checklistDismissedAt: null,
      summaryEnabled: false,
      notificationAmountsHidden: false,
    },
    categories: [
      category('1', 'food', 'Ăn uống', '#F4B89C', 'coffee'),
      category('2', 'transport', 'Di chuyển', '#8DC8E8', 'navigation'),
      category('3', 'shopping', 'Mua sắm', '#E99AA6', 'shopping-bag'),
      category('4', 'bills', 'Hóa đơn', '#F2CB70', 'file-text'),
      category('5', 'entertainment', 'Giải trí', '#B9AFE3', 'play-circle'),
      {
        ...category('6', null, 'Cà phê làm việc', '#B5C67A', 'star'),
        usageCount: 0,
        isCustom: true,
      },
    ],
    limit: empty ? null : 9_000_000,
    categoryLimits: empty ? {} : { 1: 2_500_000, 2: 400_000 },
    media: new Map(),
    exports: [],
    inferences: 0,
    providers: [{ id: 'google-ai-studio', name: 'Google AI Studio' }],
    choices: [
      {
        id: '4',
        kind: 'personal',
        key: null,
        label: 'Gửi xe – Tòa A',
        description: null,
        imageType: 'parking_ticket',
        origin: 'learned',
        status: 'enabled',
        support: 4,
        version: 1,
      },
    ],
    rules: [
      {
        id: '9',
        origin: 'learned',
        status: 'enabled',
        conditions: { choiceId: '4' },
        actions: { amountMinor: '5000', currency: 'VND', categoryId: '2' },
        confidence: 0.8,
        version: 1,
      },
    ],
    expenses: [],
  }
  if (empty) return
  const photos = readdirSync(samples).filter((name) => name.endsWith('.jpg'))
  const entries = [
    ['food-coffee', '1', 'Cà phê sáng', 'Highlands Coffee', 58_000],
    ['food-bowl', '1', 'Phở bò', 'Phở Thìn', 65_000],
    ['transport-car', '2', null, 'Grab', 42_000],
    ['shopping-bag', '3', 'Áo khoác', null, 420_000],
    ['entertainment-ticket', '5', 'Xem phim cuối tuần', 'CGV', 180_000],
    [null, '2', 'Gửi xe', null, 5_000],
    ['bills-receipt', '4', 'Tiền điện', 'EVN', 640_000],
    ['food-cupcake', '1', 'Bánh sinh nhật', null, 250_000],
  ]
  const now = Date.now()
  for (let index = 0; index < 64; index += 1) {
    const [photo, categoryId, caption, merchant, amount] = entries[(index * 5) % entries.length]
    let mediaAssetId = null
    if (photo) {
      mediaAssetId = state.nextId()
      const files = photos.filter((name) => name.startsWith(photo))
      state.media.set(mediaAssetId, readFileSync(new URL(files[index % files.length], samples)))
    }
    state.expenses.push({
      id: state.nextId(),
      amountMinor: String(amount),
      currency: 'VND',
      occurredAt: new Date(now - 600_000 - index * 0.62 * DAY).toISOString(),
      categoryId,
      mediaAssetId,
      caption,
      merchant,
      location: index % 3 === 0 ? 'Quận 1, Hồ Chí Minh' : null,
      version: 1,
    })
  }
}
reset(process.argv.includes('--empty'))

const localDate = (value) => new Date(new Date(value).getTime() + OFFSET).toISOString().slice(0, 10)
const sum = (list) => list.reduce((total, item) => total + Number(item.amountMinor), 0)
const total = (list) => ({ totalMinor: String(sum(list)), count: list.length })
const fold = (text) =>
  text.normalize('NFD').replace(/\p{M}/gu, '').replace(/đ/gi, 'd').toLowerCase()
const key = (name) =>
  fold(name)
    .replace(/[^a-z0-9]+/g, ' ')
    .trim()
const groupBy = (list, read) => {
  const groups = new Map()
  for (const item of list) groups.set(read(item), [...(groups.get(read(item)) ?? []), item])
  return [...groups]
}
const between = (from, to) =>
  state.expenses.filter(
    (item) =>
      (!from || Date.parse(item.occurredAt) >= Date.parse(from)) &&
      (!to || Date.parse(item.occurredAt) < Date.parse(to)),
  )

function search(query) {
  const text = query.get('q')
  const categories = query.getAll('categoryId')
  const [low, high, media] = ['minAmountMinor', 'maxAmountMinor', 'hasMedia'].map((name) =>
    query.get(name),
  )
  const matches = between(query.get('from'), query.get('to'))
    .filter(
      (item) =>
        !text || fold([item.caption, item.merchant, item.location].join(' ')).includes(fold(text)),
    )
    .filter((item) => !categories.length || categories.includes(item.categoryId))
    .filter(
      (item) => !query.has('merchantKey') || key(item.merchant ?? '') === query.get('merchantKey'),
    )
    .filter(
      (item) =>
        (!low || Number(item.amountMinor) >= Number(low)) &&
        (!high || Number(item.amountMinor) <= Number(high)),
    )
    .filter((item) => !media || String(item.mediaAssetId !== null) === media)
    .sort((a, b) => b.occurredAt.localeCompare(a.occurredAt))
  const start = Number(query.get('cursor') ?? 0)
  const limit = Number(query.get('limit') ?? 30)
  return {
    data: matches.slice(start, start + limit),
    nextCursor: limit > 0 && start + limit < matches.length ? String(start + limit) : null,
    totals: groupBy(matches, (item) => item.currency).map(([currency, list]) => ({
      currency,
      ...total(list),
    })),
  }
}

/** Budget cycles as on the server: named after the month that holds most of their days. */
function budget() {
  const today = localDate(Date.now())
  const startDay = state.settings.budgetCycleStartDay
  const [year, month, day] = today.split('-').map(Number)
  const first = (offset) =>
    new Date(Date.UTC(year, month - 1 + offset - (day >= startDay ? 0 : 1), startDay))
  const startDate = first(0).toISOString().slice(0, 10)
  const endDate = new Date(first(1).getTime() - DAY).toISOString().slice(0, 10)
  const cycleKey = (startDay <= 15 ? startDate : first(1).toISOString()).slice(0, 7)
  const spent = state.expenses.filter(
    (item) => localDate(item.occurredAt) >= startDate && localDate(item.occurredAt) <= endDate,
  )
  const spentToday = sum(spent.filter((item) => localDate(item.occurredAt) === today))
  const before = sum(spent) - spentToday
  const daysLeft = (Date.parse(endDate) - Date.parse(today)) / DAY + 1
  const { limit } = state
  const allowance = limit === null ? null : Math.max(0, Math.floor((limit - before) / daysLeft))
  return {
    month: cycleKey,
    currency: state.settings.defaultCurrency,
    isSet: limit !== null,
    limitMinor: limit === null ? null : String(limit),
    spentMinor: String(sum(spent)),
    remainingMinor: limit === null ? null : String(limit - sum(spent)),
    cycle: { key: cycleKey, startDay, startDate, endDate },
    today: {
      date: today,
      daysLeft,
      spentMinor: String(spentToday),
      spentBeforeTodayMinor: String(before),
      allowanceMinor: allowance === null ? null : String(allowance),
      overMinor: allowance === null ? null : String(Math.max(0, spentToday - allowance)),
      state:
        allowance === null
          ? null
          : spentToday > allowance
            ? 'over'
            : spentToday >= allowance * 0.8
              ? 'near'
              : 'within',
    },
    categories: Object.entries(state.categoryLimits).map(([categoryId, value]) => {
      const used = sum(spent.filter((item) => item.categoryId === categoryId))
      return {
        categoryId,
        limitMinor: String(value),
        spentMinor: String(used),
        remainingMinor: String(value - used),
      }
    }),
  }
}

function report(query) {
  const list = between(query.get('from'), query.get('to'))
  const previous = between(query.get('compareFrom'), query.get('compareTo'))
  const length = query.get('granularity') === 'month' ? 7 : 10
  const series = groupBy(list, (item) => localDate(item.occurredAt).slice(0, length))
  const days = groupBy(list, (item) => localDate(item.occurredAt)).sort(
    (a, b) => sum(b[1]) - sum(a[1]),
  )
  return {
    currency: 'VND',
    ...total(list),
    comparison: {
      from: query.get('compareFrom'),
      to: query.get('compareTo'),
      ...total(previous),
      changePercent: sum(previous) ? ((sum(list) - sum(previous)) / sum(previous)) * 100 : null,
    },
    series: series
      .map(([bucket, items]) => ({ bucket, ...total(items) }))
      .sort((a, b) => a.bucket.localeCompare(b.bucket)),
    categories: groupBy(list, (item) => item.categoryId)
      .map(([categoryId, items]) => ({
        categoryId,
        name: state.categories.find((entry) => entry.id === categoryId)?.name ?? 'Khác',
        ...total(items),
        sharePercent: (sum(items) / sum(list)) * 100,
      }))
      .sort((a, b) => Number(b.totalMinor) - Number(a.totalMinor)),
    insights: days.length
      ? [{ type: 'highest_spend_day', date: days[0][0], amountMinor: String(sum(days[0][1])) }]
      : [],
  }
}

function calendar() {
  const current = localDate(Date.now()).slice(0, 7)
  const months = groupBy(state.expenses, (item) => localDate(item.occurredAt).slice(0, 7))
  if (!months.some(([month]) => month === current)) months.push([current, []])
  return {
    months: months
      .sort((a, b) => a[0].localeCompare(b[0]))
      .map(([month, items]) => ({
        month,
        currency: 'VND',
        ...total(items),
        days: groupBy(items, (item) => localDate(item.occurredAt)).map(([date, list]) => {
          const media = list.map((item) => item.mediaAssetId).filter(Boolean)
          return {
            date,
            ...total(list),
            representativeMediaId: media[0] ?? null,
            mediaAssetIds: media,
          }
        }),
      })),
  }
}

const session = () => ({ accessToken: randomUUID(), refreshToken: randomUUID(), user: state.user })
const profile = () => ({
  ...state.user,
  expenseCount: state.expenses.length,
  settings: state.settings,
})
const fail = (status, message) => Object.assign(new Error(message), { status })
const find = (list, id) =>
  list.find((item) => item.id === id) ??
  (() => {
    throw fail(404, 'Không tìm thấy dữ liệu')
  })()
const remove = (list, id) => void list.splice(list.indexOf(find(list, id)), 1)
const update = (item, { version, ...changes }) => {
  if (version !== undefined && version !== item.version)
    throw fail(409, 'Changed elsewhere, reload and try again')
  return Object.assign(item, changes, item.version ? { version: item.version + 1 } : {})
}

const routes = {
  'POST /auth/login': ({ body }) => {
    if (body.password !== 'devt') throw fail(401, 'Tài khoản hoặc mật khẩu không đúng')
    return session()
  },
  'POST /auth/refresh': session,
  'POST /auth/social': session,
  'POST /auth/register/verification/request': () => ({}),
  'POST /auth/register/verification/confirm': () => ({ verificationToken: randomUUID() }),
  'POST /auth/register': session,
  'POST /auth/password-reset/request': () => ({}),
  'POST /auth/password-reset': () => ({}),
  'POST /auth/logout': () => ({}),
  'GET /auth/me': () => state.user,
  'GET /profile': profile,
  'PATCH /profile': ({ body }) => Object.assign(state.user, body),
  'DELETE /profile': () => ({}),
  'POST /profile/deletion-request': () => ({ confirmationCode: 'mock' }),
  'GET /profile/settings': () => state.settings,
  'PATCH /profile/settings': ({ body: { introCompleted, checklistDismissed, ...changes } }) => {
    if (introCompleted) state.settings.introCompletedAt = new Date().toISOString()
    if (checklistDismissed) state.settings.checklistDismissedAt = new Date().toISOString()
    return Object.assign(state.settings, changes)
  },
  'GET /profile/settings/options': () => ({ currencies: ['VND', 'USD', 'EUR', 'JPY'] }),
  'POST /reminders/sync': () => ({}),
  'POST /notifications/devices': () => ({}),
  'DELETE /notifications/devices': () => ({}),
  'GET /categories': () => state.categories,
  'POST /categories': ({ body }) => {
    const created = { id: state.nextId(), code: null, usageCount: 0, isCustom: true, ...body }
    state.categories.push(created)
    return created
  },
  'PATCH /categories/:id': ({ id, body }) => Object.assign(find(state.categories, id), body),
  'DELETE /categories/:id': ({ id }) => remove(state.categories, id),
  'GET /expenses': ({ query }) => search(query),
  'GET /expenses/places': ({ query }) =>
    groupBy(
      state.expenses.filter((item) => item.merchant),
      (item) => key(item.merchant),
    )
      .map(([merchantKey, items]) => ({
        merchantKey,
        merchant: items[0].merchant,
        ...total(items),
        lastOccurredAt: items[0].occurredAt,
      }))
      .filter((place) => place.merchantKey.includes(key(query.get('q') ?? ''))),
  'GET /expenses/calendar/history': calendar,
  'POST /expenses': ({ body }) => {
    const {
      amountMinor,
      currency,
      occurredAt,
      categoryId,
      mediaAssetId,
      caption,
      merchant,
      location,
    } = body
    const created = {
      id: state.nextId(),
      amountMinor,
      currency,
      occurredAt,
      categoryId: categoryId ?? '1',
      mediaAssetId: mediaAssetId ?? null,
      caption: caption ?? null,
      merchant: merchant ?? null,
      location: location ?? null,
      version: 1,
    }
    state.expenses.unshift(created)
    return created
  },
  'GET /expenses/:id': ({ id }) => find(state.expenses, id),
  'PATCH /expenses/:id': ({ id, body: { latitude, longitude, ...body } }) =>
    update(find(state.expenses, id), body),
  'DELETE /expenses/:id': ({ id }) => remove(state.expenses, id),
  'POST /media': () => {
    const id = state.nextId()
    return { id, uploadUrl: `${BASE}/media/${id}/content` }
  },
  'PUT /media/:id/content': ({ id, raw }) => void state.media.set(id, raw),
  'GET /budgets': budget,
  'PUT /budgets': ({ body }) => ((state.limit = Number(body.limitMinor)), budget()),
  'DELETE /budgets': () => ((state.limit = null), budget()),
  'PUT /budgets/categories/:id': ({ id, body }) => (
    (state.categoryLimits[id] = Number(body.limitMinor)),
    budget()
  ),
  'DELETE /budgets/categories/:id': ({ id }) => (delete state.categoryLimits[id], budget()),
  'GET /reports/spending': ({ query }) => report(query),
  'GET /exports': () => state.exports,
  'POST /exports': () => {
    const job = {
      id: state.nextId(),
      status: 'processing',
      downloadExpiresAt: null,
      failureReason: null,
      createdAt: new Date().toISOString(),
    }
    setTimeout(
      () =>
        Object.assign(job, {
          status: 'succeeded',
          downloadExpiresAt: new Date(Date.now() + DAY).toISOString(),
        }),
      1500,
    )
    state.exports.unshift(job)
    return job
  },
  'GET /suggestion-config': () => ({
    etag: '"mock"',
    imageTypes: [],
    choices: state.choices,
    rules: state.rules,
    defaultRules: [],
    thresholds: { ocrAmount: 0.8, personalRule: 0.7, decisionCategory: 0.6 },
    decisionImage: {
      maxEdgePx: 1024,
      quality: 0.6,
      retryQuality: 0.45,
      targetBytes: 150_000,
      maxBytes: 400_000,
    },
    decisionProviders: state.providers,
    features: {
      suggestions: state.settings.suggestionsEnabled,
      ruleLearning: true,
      location: false,
      decision: true,
    },
  }),
  'POST /expense-inferences': ({ raw }) => {
    state.inferences += 1
    const agreed = raw.toString('latin1').match(/name="consentedProviders"\r\n\r\n([^\r]*)/)?.[1]
    if (!state.providers.some(({ id }) => agreed?.split(',').includes(id)))
      return { id: state.nextId(), status: 'unavailable', reason: 'consent_required' }
    return {
      id: state.nextId(),
      status: 'succeeded',
      imageType: null,
      category: { id: state.categories[1].id, confidence: 0.9 },
      personalChoice: null,
    }
  },
}
for (const [path, name] of [
  ['/decision-choices', 'choices'],
  ['/expense-rules', 'rules'],
]) {
  routes[`GET ${path}`] = () => state[name]
  routes[`POST ${path}`] = ({ body }) => {
    const created = {
      id: state.nextId(),
      kind: 'personal',
      origin: 'user',
      status: 'enabled',
      support: 0,
      confidence: 1,
      ...body,
      version: 1,
    }
    state[name].push(created)
    return created
  }
  routes[`PATCH ${path}/:id`] = ({ id, body }) => update(find(state[name], id), body)
  routes[`DELETE ${path}/:id`] = ({ id }) => remove(state[name], id)
}

createServer(async (request, response) => {
  const chunks = []
  for await (const chunk of request) chunks.push(chunk)
  const raw = Buffer.concat(chunks)
  const url = new URL(request.url, `http://localhost:${PORT}`)
  const reply = (status, body, type = 'application/json') => {
    response.writeHead(status, { 'Content-Type': type })
    response.end(body)
  }
  // Test control, outside the API's own paths.
  if (url.pathname === '/mock/reset') {
    reset(url.searchParams.has('empty'))
    return reply(204)
  }
  // Name an AI provider as `?id=openai&name=OpenAI`, next to the others.
  if (url.pathname === '/mock/providers') {
    state.providers.push(Object.fromEntries(url.searchParams))
    return reply(204)
  }
  // How many photos were sent for a suggestion.
  if (url.pathname === '/mock/inferences') return reply(200, String(state.inferences))
  try {
    const path = url.pathname.replace(BASE, '')
    const picture = path.match(/^\/media\/(\d+)\/content$/)
    if (request.method === 'GET' && picture && state.media.has(picture[1]))
      return reply(200, state.media.get(picture[1]), 'image/jpeg')
    if (/^\/exports\/\d+\/download$/.test(path)) {
      const rows = state.expenses.map((item) =>
        [item.occurredAt, item.amountMinor, item.currency, item.caption ?? ''].join(','),
      )
      return reply(200, ['occurredAt,amountMinor,currency,caption', ...rows].join('\n'), 'text/csv')
    }
    const id = path.match(/\/(\d+)(?=\/|$)/)?.[1]
    const route =
      routes[`${request.method} ${path}`] ??
      routes[`${request.method} ${path.replace(`/${id}`, '/:id')}`]
    if (!route) throw fail(404, `Mock API has no ${request.method} ${path}`)
    const body =
      request.headers['content-type']?.startsWith('application/json') && raw.length
        ? JSON.parse(raw)
        : {}
    const result = route({ id, query: url.searchParams, body, raw })
    return result === undefined ? reply(204) : reply(200, JSON.stringify(result))
  } catch (error) {
    console.error(`${request.method} ${url.pathname}: ${error.message}`)
    return reply(error.status ?? 500, JSON.stringify({ message: error.message }))
  }
}).listen(PORT, '127.0.0.1', () =>
  console.log(`Billet mock API on http://localhost:${PORT}${BASE}`),
)
