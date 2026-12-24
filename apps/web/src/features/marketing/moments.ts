import bookstore from './photos/bookstore.webp'
import deskLamp from './photos/desk-lamp.webp'
import electricBill from './photos/electric-bill.webp'
import familyDinner from './photos/family-dinner.webp'
import flowerGift from './photos/flower-gift.webp'
import groceryBasket from './photos/grocery-basket.webp'
import morningCoffee from './photos/morning-coffee.webp'
import motorbikeRide from './photos/motorbike-ride.webp'
import phoLunch from './photos/pho-lunch.webp'
import weekendCinema from './photos/weekend-cinema.webp'

export type CategoryKey = 'food' | 'shopping' | 'transport' | 'fun' | 'bills'

/** One colour per category, the same on tickets, bars and tags. */
export const categoryStyles: Record<CategoryKey, { label: string; color: string }> = {
  food: { label: 'Ăn uống', color: '#f6c85f' },
  shopping: { label: 'Mua sắm', color: '#c9b6e4' },
  transport: { label: 'Đi lại', color: '#9cc5d8' },
  fun: { label: 'Giải trí', color: '#f0a9bd' },
  bills: { label: 'Hóa đơn', color: '#b7d3a8' },
}

export type Moment = {
  id: string
  title: string
  amount: number
  photo: string
  alt: string
  category: CategoryKey
}

/** Already on the table when the page opens. */
export const tableMoments: Moment[] = [
  {
    id: 'coffee',
    title: 'Cà phê ba đứa',
    amount: 45_000,
    photo: morningCoffee,
    alt: 'Ba ly cà phê chạm vào nhau',
    category: 'food',
  },
  {
    id: 'ride',
    title: 'Đổ xăng đi chơi',
    amount: 70_000,
    photo: motorbikeRide,
    alt: 'Người chạy mô tô trên đường lúc hoàng hôn',
    category: 'transport',
  },
  {
    id: 'books',
    title: 'Lỡ ghé hiệu sách',
    amount: 128_000,
    photo: bookstore,
    alt: 'Kệ sách cao kín tường',
    category: 'shopping',
  },
  {
    id: 'flowers',
    title: 'Hoa tặng mẹ',
    amount: 120_000,
    photo: flowerGift,
    alt: 'Hoa vàng nở dưới trời xanh',
    category: 'shopping',
  },
]

/** Waiting in the viewfinder, in the order they are captured. */
export const captureMoments: Moment[] = [
  {
    id: 'lunch',
    title: 'Bữa trưa đủ rau',
    amount: 65_000,
    photo: phoLunch,
    alt: 'Đĩa cơm trưa nhiều rau trên bàn',
    category: 'food',
  },
  {
    id: 'cinema',
    title: 'Suất chiếu vắng tanh',
    amount: 95_000,
    photo: weekendCinema,
    alt: 'Rạp phim với những hàng ghế đỏ trống',
    category: 'fun',
  },
  {
    id: 'market',
    title: 'Đi chợ cho cả tuần',
    amount: 186_000,
    photo: groceryBasket,
    alt: 'Quầy rau củ nhiều màu',
    category: 'food',
  },
  {
    id: 'dinner',
    title: 'Bữa tối cuối tuần',
    amount: 240_000,
    photo: familyDinner,
    alt: 'Món khai vị bày trên thớt gỗ',
    category: 'food',
  },
]

/** One line of the bank statement in the hero, and the memory behind it. */
export type StatementLine = {
  id: string
  time: string
  reference: string
  amount: number
  story: string
  photo: string
}

export const statementLines: StatementLine[] = [
  {
    id: 'coffee',
    time: '01/12 08:12',
    reference: 'GD 8841207 TT QR',
    amount: 45_000,
    story: 'Cà phê ba đứa, lâu lắm mới đủ',
    photo: morningCoffee,
  },
  {
    id: 'lamp',
    time: '02/12 21:40',
    reference: 'GD 8842913 TT THE',
    amount: 350_000,
    story: 'Đèn cũ cháy đúng đêm deadline',
    photo: deskLamp,
  },
  {
    id: 'market',
    time: '03/12 17:55',
    reference: 'GD 8844180 TT QR',
    amount: 186_000,
    story: 'Đi chợ cho cả tuần',
    photo: groceryBasket,
  },
  {
    id: 'bill',
    time: '04/12 09:03',
    reference: 'GD 8845522 TT HD',
    amount: 412_000,
    story: 'Tiền điện, cộng lại vẫn cao',
    photo: electricBill,
  },
  {
    id: 'books',
    time: '06/12 16:20',
    reference: 'GD 8847731 TT THE',
    amount: 128_000,
    story: 'Lỡ ghé hiệu sách',
    photo: bookstore,
  },
  {
    id: 'ride',
    time: '11/12 05:30',
    reference: 'GD 8851946 TT QR',
    amount: 70_000,
    story: 'Đổ xăng đi trốn phố',
    photo: motorbikeRide,
  },
  {
    id: 'cinema',
    time: '12/12 22:10',
    reference: 'GD 8852417 TT THE',
    amount: 95_000,
    story: 'Suất khuya, rạp vắng tanh',
    photo: weekendCinema,
  },
  {
    id: 'flowers',
    time: '13/12 10:15',
    reference: 'GD 8853008 CK',
    amount: 120_000,
    story: 'Hoa tặng mẹ, không cần dịp',
    photo: flowerGift,
  },
  {
    id: 'lunch',
    time: '14/12 12:07',
    reference: 'GD 8853871 TT QR',
    amount: 65_000,
    story: 'Bữa trưa đủ rau hiếm hoi',
    photo: phoLunch,
  },
  {
    id: 'dinner',
    time: '19/12 19:48',
    reference: 'GD 8858264 TT THE',
    amount: 620_000,
    story: 'Cả nhà ăn tối cuối năm',
    photo: familyDinner,
  },
]

export type MonthPhoto = {
  day: number
  amount: number
  category: CategoryKey
  photo: string
  /** Position of a closer crop, so repeated sample photos do not look identical. */
  crop?: string
}

/** Sample month, December 2026. Every total in the month scene is added up from this list. */
export const monthPhotos: MonthPhoto[] = [
  { day: 1, amount: 45_000, category: 'food', photo: morningCoffee },
  { day: 2, amount: 350_000, category: 'shopping', photo: deskLamp },
  { day: 3, amount: 186_000, category: 'food', photo: groceryBasket },
  { day: 4, amount: 412_000, category: 'bills', photo: electricBill },
  { day: 5, amount: 65_000, category: 'food', photo: phoLunch },
  { day: 6, amount: 128_000, category: 'shopping', photo: bookstore },
  { day: 7, amount: 240_000, category: 'food', photo: familyDinner },
  { day: 8, amount: 348_000, category: 'bills', photo: electricBill, crop: '20% 80%' },
  { day: 10, amount: 210_000, category: 'food', photo: groceryBasket, crop: '80% 30%' },
  { day: 11, amount: 70_000, category: 'transport', photo: motorbikeRide },
  { day: 12, amount: 320_000, category: 'food', photo: familyDinner, crop: '75% 60%' },
  { day: 13, amount: 120_000, category: 'shopping', photo: flowerGift },
  { day: 14, amount: 65_000, category: 'food', photo: phoLunch, crop: '30% 70%' },
  { day: 15, amount: 350_000, category: 'bills', photo: electricBill, crop: '85% 40%' },
  { day: 16, amount: 45_000, category: 'food', photo: morningCoffee, crop: '70% 50%' },
  { day: 17, amount: 264_000, category: 'food', photo: groceryBasket, crop: '15% 75%' },
  { day: 18, amount: 452_000, category: 'shopping', photo: bookstore, crop: '75% 70%' },
  { day: 19, amount: 620_000, category: 'food', photo: familyDinner, crop: '20% 35%' },
  { day: 20, amount: 450_000, category: 'transport', photo: motorbikeRide, crop: '55% 65%' },
  { day: 21, amount: 75_000, category: 'food', photo: phoLunch, crop: '70% 30%' },
  { day: 22, amount: 490_000, category: 'shopping', photo: flowerGift, crop: '30% 60%' },
  { day: 23, amount: 55_000, category: 'food', photo: morningCoffee, crop: '25% 45%' },
  { day: 26, amount: 95_000, category: 'fun', photo: weekendCinema },
  { day: 27, amount: 490_000, category: 'food', photo: groceryBasket, crop: '50% 90%' },
  { day: 28, amount: 295_000, category: 'fun', photo: weekendCinema, crop: '70% 75%' },
]

export const monthBudget = 8_000_000

export const monthTotal = sumAmounts(monthPhotos)

export const categoryOrder: CategoryKey[] = ['food', 'shopping', 'bills', 'transport', 'fun']

export function sumAmounts(items: { amount: number }[]): number {
  return items.reduce((sum, item) => sum + item.amount, 0)
}
