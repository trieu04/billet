import { Feather } from '@expo/vector-icons'
import { useEffect, useState } from 'react'
import {
  KeyboardAvoidingView,
  Modal,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native'
import { SafeAreaView } from 'react-native-safe-area-context'

import { useSession } from '@/features/auth/session'
import type { Category } from '@/features/api/types'
import { categoryIcon } from '@/features/category/category-options'
import { useMoneyVisibility } from '@/features/ui/money-visibility'
import { colors, fonts } from '@/features/ui/theme'

import { countExpenses, defaultCurrency, frequentPlaces, type SpendingPlace } from '../search-api'
import {
  amountInput,
  emptyFilters,
  type MediaFilter,
  resultButton,
  type SearchFilters,
} from '../search-model'

const COUNT_DEBOUNCE_MS = 300

type Totals = Awaited<ReturnType<typeof countExpenses>>

type Props = {
  categories: Category[]
  initial: SearchFilters
  onCancel: () => void
  onApply: (filters: SearchFilters) => void
}

const mediaOptions: { value: MediaFilter | null; label: string }[] = [
  { value: null, label: 'Tất cả' },
  { value: 'with', label: 'Có ảnh' },
  { value: 'without', label: 'Không có ảnh' },
]

function groupAmount(value: string | null) {
  return value ? Number(value).toLocaleString('vi-VN') : ''
}

/** Filter sheet with a live result count; mount it when opening so it starts from `initial`. */
export function FilterSheet({ categories, initial, onCancel, onApply }: Props) {
  const { token } = useSession()
  const [draft, setDraft] = useState(initial)
  const { hidden } = useMoneyVisibility()
  // Each count remembers the draft it answers, so a stale count never labels the button.
  const [count, setCount] = useState<{ key: string; totals: Totals | null } | null>(null)
  const [placeQuery, setPlaceQuery] = useState('')
  const [places, setPlaces] = useState<SpendingPlace[]>([])
  const [currency, setCurrency] = useState<string | null>(null)
  const update = (patch: Partial<SearchFilters>) =>
    setDraft((current) => ({ ...current, ...patch }))

  const draftKey = JSON.stringify(draft)
  useEffect(() => {
    if (!token) return
    let active = true
    const timer = setTimeout(() => {
      countExpenses(token, draft, new Date())
        .then((totals) => active && setCount({ key: draftKey, totals }))
        .catch(() => active && setCount({ key: draftKey, totals: null }))
    }, COUNT_DEBOUNCE_MS)
    return () => {
      active = false
      clearTimeout(timer)
    }
  }, [draft, draftKey, token])

  useEffect(() => {
    if (!token) return
    let active = true
    defaultCurrency(token)
      .then((value) => active && setCurrency(value))
      .catch(() => active && setCurrency('VND'))
    return () => {
      active = false
    }
  }, [token])

  useEffect(() => {
    if (!token || !currency) return
    let active = true
    const timer = setTimeout(() => {
      frequentPlaces(token, currency, placeQuery)
        .then((next) => active && setPlaces(next))
        .catch(() => active && setPlaces([]))
    }, COUNT_DEBOUNCE_MS)
    return () => {
      active = false
      clearTimeout(timer)
    }
  }, [currency, placeQuery, token])

  const toggleCategory = (id: string) =>
    update({
      categoryIds: draft.categoryIds.includes(id)
        ? draft.categoryIds.filter((value) => value !== id)
        : [...draft.categoryIds, id],
    })
  const current = count?.key === draftKey ? count : null
  // A failed count must not block applying the filters.
  const button =
    current && current.totals === null
      ? { label: 'Xem kết quả', disabled: false }
      : resultButton(current?.totals ?? null, hidden)
  const selectedPlaceMissing =
    draft.merchantKey !== null && !places.some((place) => place.merchantKey === draft.merchantKey)

  return (
    <Modal
      animationType="slide"
      onRequestClose={onCancel}
      presentationStyle={Platform.OS === 'ios' ? 'formSheet' : 'fullScreen'}
      visible
    >
      <SafeAreaView edges={['top', 'bottom']} style={styles.safe}>
        <KeyboardAvoidingView
          behavior={Platform.OS === 'ios' ? 'padding' : undefined}
          style={styles.flex}
        >
          <View style={styles.header}>
            <Pressable accessibilityRole="button" hitSlop={8} onPress={onCancel}>
              <Text style={styles.headerLink}>Hủy</Text>
            </Pressable>
            <Text accessibilityRole="header" style={styles.title}>
              Lọc
            </Text>
            <Pressable
              accessibilityRole="button"
              hitSlop={8}
              onPress={() =>
                setDraft({
                  ...emptyFilters,
                  q: draft.q,
                  period: draft.period,
                  from: draft.from,
                  to: draft.to,
                })
              }
            >
              <Text style={styles.headerLink}>Đặt lại</Text>
            </Pressable>
          </View>
          <ScrollView contentContainerStyle={styles.content} keyboardShouldPersistTaps="handled">
            <Text accessibilityRole="header" style={styles.section}>
              Danh mục
            </Text>
            <View style={styles.wrap}>
              {categories.map((category) => {
                const selected = draft.categoryIds.includes(category.id)
                return (
                  <Pressable
                    accessibilityRole="checkbox"
                    accessibilityState={{ checked: selected }}
                    key={category.id}
                    onPress={() => toggleCategory(category.id)}
                    style={[styles.chip, selected && styles.chipSelected]}
                  >
                    <Feather
                      color={selected ? colors.card : category.color}
                      name={categoryIcon(category.icon)}
                      size={15}
                    />
                    <Text style={[styles.chipText, selected && styles.chipTextSelected]}>
                      {category.name}
                    </Text>
                  </Pressable>
                )
              })}
            </View>

            <Text accessibilityRole="header" style={styles.section}>
              Chỗ
            </Text>
            <View style={styles.searchField}>
              <Feather color={colors.textSecondary} name="search" size={16} />
              <TextInput
                accessibilityLabel="Tìm chỗ"
                autoCorrect={false}
                onChangeText={setPlaceQuery}
                placeholder="Tìm chỗ"
                placeholderTextColor={colors.textSecondary}
                style={styles.searchInput}
                value={placeQuery}
              />
            </View>
            <View style={styles.list}>
              {selectedPlaceMissing ? (
                <PlaceRow
                  name={draft.merchantName ?? draft.merchantKey ?? ''}
                  onPress={() => update({ merchantKey: null, merchantName: null })}
                  selected
                />
              ) : null}
              {places.map((place) => (
                <PlaceRow
                  detail={`${place.count} khoản`}
                  key={place.merchantKey}
                  name={place.merchant}
                  onPress={() =>
                    draft.merchantKey === place.merchantKey
                      ? update({ merchantKey: null, merchantName: null })
                      : update({ merchantKey: place.merchantKey, merchantName: place.merchant })
                  }
                  selected={draft.merchantKey === place.merchantKey}
                />
              ))}
              {places.length === 0 && !selectedPlaceMissing ? (
                <Text style={styles.empty}>
                  {placeQuery.trim()
                    ? 'Không có chỗ nào khớp'
                    : 'Chưa có chỗ nào. Ghi tên chỗ khi lưu để lọc theo chỗ.'}
                </Text>
              ) : null}
            </View>

            <Text accessibilityRole="header" style={styles.section}>
              Số tiền
            </Text>
            <View style={styles.amountRow}>
              <AmountField
                label="Từ"
                onChange={(text) => update({ minAmount: amountInput(text) })}
                value={groupAmount(draft.minAmount)}
              />
              <AmountField
                label="Đến"
                onChange={(text) => update({ maxAmount: amountInput(text) })}
                value={groupAmount(draft.maxAmount)}
              />
            </View>
            {draft.minAmount &&
            draft.maxAmount &&
            BigInt(draft.minAmount) > BigInt(draft.maxAmount) ? (
              <Text style={styles.warning}>Số "Từ" đang lớn hơn số "Đến".</Text>
            ) : null}

            <Text accessibilityRole="header" style={styles.section}>
              Loại
            </Text>
            <View accessibilityRole="radiogroup" style={styles.segment}>
              {mediaOptions.map((option) => {
                const selected = draft.media === option.value
                return (
                  <Pressable
                    accessibilityRole="radio"
                    accessibilityState={{ checked: selected }}
                    key={option.label}
                    onPress={() => update({ media: option.value })}
                    style={[styles.segmentItem, selected && styles.segmentSelected]}
                  >
                    <Text style={[styles.segmentText, selected && styles.segmentTextSelected]}>
                      {option.label}
                    </Text>
                  </Pressable>
                )
              })}
            </View>
          </ScrollView>
          <View style={styles.footer}>
            <Pressable
              accessibilityLiveRegion="polite"
              accessibilityRole="button"
              accessibilityState={{ disabled: button.disabled }}
              disabled={button.disabled}
              onPress={() => onApply(draft)}
              style={({ pressed }) => [
                styles.apply,
                button.disabled && styles.applyDisabled,
                pressed && styles.pressed,
              ]}
            >
              <Text style={styles.applyText}>{button.label}</Text>
            </Pressable>
          </View>
        </KeyboardAvoidingView>
      </SafeAreaView>
    </Modal>
  )
}

function PlaceRow({
  name,
  detail,
  selected,
  onPress,
}: {
  name: string
  detail?: string
  selected: boolean
  onPress: () => void
}) {
  return (
    <Pressable
      accessibilityRole="radio"
      accessibilityState={{ checked: selected }}
      onPress={onPress}
      style={({ pressed }) => [styles.placeRow, pressed && styles.pressed]}
    >
      <Feather color={colors.link} name="map-pin" size={16} />
      <Text numberOfLines={1} style={styles.placeName}>
        {name}
      </Text>
      {detail ? <Text style={styles.placeDetail}>{detail}</Text> : null}
      <Feather
        color={selected ? colors.link : 'transparent'}
        name="check"
        size={18}
        style={styles.check}
      />
    </Pressable>
  )
}

function AmountField({
  label,
  value,
  onChange,
}: {
  label: string
  value: string
  onChange: (text: string) => void
}) {
  return (
    <View style={styles.amountField}>
      <Text style={styles.amountLabel}>{label}</Text>
      <TextInput
        accessibilityLabel={`Số tiền ${label.toLowerCase()}`}
        inputMode="numeric"
        keyboardType="number-pad"
        onChangeText={onChange}
        placeholder="0"
        placeholderTextColor={colors.textSecondary}
        style={styles.amountInput}
        value={value}
      />
      <Text style={styles.amountUnit}>₫</Text>
    </View>
  )
}

const styles = StyleSheet.create({
  safe: { backgroundColor: colors.canvas, flex: 1 },
  flex: { flex: 1 },
  header: {
    alignItems: 'center',
    flexDirection: 'row',
    justifyContent: 'space-between',
    minHeight: 52,
    paddingHorizontal: 16,
  },
  headerLink: { color: colors.link, fontFamily: fonts.medium, fontSize: 16 },
  title: { color: colors.text, fontFamily: fonts.semibold, fontSize: 17 },
  content: { gap: 10, paddingBottom: 24, paddingHorizontal: 16 },
  section: {
    color: colors.textSecondary,
    fontFamily: fonts.semibold,
    fontSize: 13,
    marginTop: 14,
    textTransform: 'uppercase',
  },
  wrap: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  chip: {
    alignItems: 'center',
    backgroundColor: colors.card,
    borderColor: colors.line,
    borderRadius: 18,
    borderWidth: 1,
    flexDirection: 'row',
    gap: 6,
    minHeight: 36,
    paddingHorizontal: 12,
  },
  chipSelected: { backgroundColor: colors.text, borderColor: colors.text },
  chipText: { color: colors.text, fontFamily: fonts.medium, fontSize: 14 },
  chipTextSelected: { color: colors.card },
  searchField: {
    alignItems: 'center',
    backgroundColor: colors.card,
    borderRadius: 12,
    flexDirection: 'row',
    gap: 8,
    minHeight: 44,
    paddingHorizontal: 12,
  },
  searchInput: { color: colors.text, flex: 1, fontFamily: fonts.regular, fontSize: 15 },
  list: { backgroundColor: colors.card, borderRadius: 16, overflow: 'hidden' },
  placeRow: {
    alignItems: 'center',
    borderBottomColor: colors.line,
    borderBottomWidth: StyleSheet.hairlineWidth,
    flexDirection: 'row',
    gap: 10,
    minHeight: 48,
    paddingHorizontal: 14,
  },
  placeName: { color: colors.text, flex: 1, fontFamily: fonts.medium, fontSize: 15 },
  placeDetail: { color: colors.textSecondary, fontFamily: fonts.regular, fontSize: 13 },
  check: { width: 18 },
  empty: {
    color: colors.textSecondary,
    fontFamily: fonts.regular,
    fontSize: 14,
    padding: 14,
  },
  amountRow: { flexDirection: 'row', gap: 10 },
  amountField: {
    alignItems: 'center',
    backgroundColor: colors.card,
    borderRadius: 12,
    flex: 1,
    flexDirection: 'row',
    gap: 6,
    minHeight: 48,
    paddingHorizontal: 12,
  },
  amountLabel: { color: colors.textSecondary, fontFamily: fonts.medium, fontSize: 14 },
  amountInput: { color: colors.text, flex: 1, fontFamily: fonts.semibold, fontSize: 16 },
  amountUnit: { color: colors.textSecondary, fontFamily: fonts.medium, fontSize: 14 },
  warning: { color: colors.linkStrong, fontFamily: fonts.regular, fontSize: 13 },
  segment: {
    backgroundColor: colors.chip,
    borderRadius: 12,
    flexDirection: 'row',
    padding: 3,
  },
  segmentItem: {
    alignItems: 'center',
    borderRadius: 10,
    flex: 1,
    justifyContent: 'center',
    minHeight: 40,
  },
  segmentSelected: { backgroundColor: colors.card },
  segmentText: { color: colors.textSecondary, fontFamily: fonts.medium, fontSize: 14 },
  segmentTextSelected: { color: colors.text, fontFamily: fonts.semibold },
  footer: {
    borderTopColor: colors.line,
    borderTopWidth: StyleSheet.hairlineWidth,
    paddingHorizontal: 16,
    paddingVertical: 12,
  },
  apply: {
    alignItems: 'center',
    backgroundColor: colors.text,
    borderRadius: 16,
    justifyContent: 'center',
    minHeight: 52,
  },
  applyDisabled: { opacity: 0.45 },
  applyText: { color: colors.card, fontFamily: fonts.semibold, fontSize: 16 },
  pressed: { opacity: 0.7 },
})
