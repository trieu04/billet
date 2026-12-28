import { Feather } from '@expo/vector-icons'
import { useCallback, useState } from 'react'
import { ScrollView, StyleSheet, Text, TextInput, View } from 'react-native'

import { apiRequest } from '@/features/api/client'
import { majorToMinor, minorToMajor } from '@/features/api/money-input'
import type { Budget, Category } from '@/features/api/types'
import { useApiResource } from '@/features/api/use-api-resource'
import {
  categoryLimitStatus,
  categoryLimitsOverTotal,
  type CategoryLimitTone,
  clearCategoryLimit,
  cycleLabel,
  setCategoryLimit,
} from '@/features/budget'
import { categoryIcon } from '@/features/category/category-options'
import { spokenAmounts } from '@/features/ui/money-display'
import { useMoneyVisibility } from '@/features/ui/money-visibility'
import { AnimatedPressable } from '@/features/ui/motion'
import { colors, fonts } from '@/features/ui/theme'

/** The category being edited, or a new limit whose category is still to be picked. */
type Editing = { categoryId: string | null; isNew: boolean }

const toneColor: Record<CategoryLimitTone, string> = {
  near: colors.peach,
  over: colors.linkStrong,
  within: '#9DBF92',
}

/**
 * Cài đặt › Ngân sách › Theo danh mục (F3): recurring limits per category, independent of the
 * total. A sum above the total only earns a soft warning (BR-11).
 */
export function CategoryBudgetSection({
  budget,
  currency,
  onBudget,
  token,
}: {
  budget: Budget
  currency: string
  onBudget(next: Budget): void
  token: string | null
}) {
  const { format, hidden } = useMoneyVisibility()
  const loadCatalog = useCallback(
    (accessToken: string) => apiRequest<Category[]>('/categories', { token: accessToken }),
    [],
  )
  const catalog = useApiResource(loadCatalog)
  const [editing, setEditing] = useState<Editing | null>(null)
  const [amount, setAmount] = useState('')
  const [busy, setBusy] = useState(false)
  const [message, setMessage] = useState<string | null>(null)

  const limits = budget.categories ?? []
  const byId = new Map(catalog.data?.map((category) => [category.id, category]) ?? [])
  const limited = new Set(limits.map((limit) => limit.categoryId))
  const choices = catalog.data?.filter((category) => !limited.has(category.id)) ?? []
  const overSum = categoryLimitsOverTotal(budget)
  const limitMinor = majorToMinor(amount, currency)
  const current = editing?.categoryId
    ? limits.find((limit) => limit.categoryId === editing.categoryId)
    : undefined

  const startEdit = (categoryId: string) => {
    const limit = limits.find((item) => item.categoryId === categoryId)
    setEditing({ categoryId, isNew: false })
    setAmount(limit ? minorToMajor(limit.limitMinor, currency) : '')
    setMessage(null)
  }

  const run = async (action: (accessToken: string) => Promise<Budget>, done: string) => {
    if (!token) return
    setBusy(true)
    setMessage(null)
    try {
      onBudget(await action(token))
      setEditing(null)
      setAmount('')
      setMessage(done)
    } catch (reason) {
      setMessage(reason instanceof Error ? reason.message : 'Không thể lưu hạn mức danh mục')
    } finally {
      setBusy(false)
    }
  }

  const save = () => {
    const categoryId = editing?.categoryId
    if (!categoryId || !limitMinor) return
    void run(
      (accessToken) =>
        setCategoryLimit(accessToken, categoryId, budget.month, currency, limitMinor),
      'Đã lưu hạn mức danh mục',
    )
  }

  const clear = () => {
    const categoryId = editing?.categoryId
    if (!categoryId) return
    void run(
      (accessToken) => clearCategoryLimit(accessToken, categoryId, budget.month, currency),
      'Đã bỏ hạn mức danh mục từ kỳ này',
    )
  }

  return (
    <View style={styles.group}>
      <Text accessibilityRole="header" style={styles.label}>
        Theo danh mục
      </Text>
      <Text style={styles.hint}>
        Độc lập với hạn mức tổng, áp dụng từ {cycleLabel(budget.cycle)} trở đi. Có thể đặt cho vài
        danh mục bạn muốn để ý.
      </Text>

      {limits.length ? (
        <View style={styles.list}>
          {limits.map((limit) => {
            const category = byId.get(limit.categoryId)
            const status = categoryLimitStatus(limit, (minor) => format(minor, currency))
            const name = category?.name ?? 'Danh mục'
            const selected = editing?.categoryId === limit.categoryId
            return (
              <AnimatedPressable
                accessibilityHint="Sửa hoặc bỏ hạn mức này"
                accessibilityLabel={spokenAmounts(
                  `${name}: ${status.text} trên hạn mức ${status.limit}`,
                )}
                accessibilityRole="button"
                accessibilityState={{ selected }}
                key={limit.categoryId}
                onPress={() => startEdit(limit.categoryId)}
                style={[styles.row, selected && styles.rowSelected]}
              >
                <View style={[styles.icon, { backgroundColor: category?.color ?? colors.chip }]}>
                  <Feather
                    color={colors.text}
                    name={categoryIcon(category?.icon ?? '')}
                    size={16}
                  />
                </View>
                <View style={styles.rowBody}>
                  <View style={styles.rowLine}>
                    <Text numberOfLines={1} style={styles.name}>
                      {name}
                    </Text>
                    <Text style={styles.limit}>{status.limit}</Text>
                  </View>
                  <View style={styles.track}>
                    <View
                      style={[
                        styles.fill,
                        {
                          backgroundColor: toneColor[status.tone],
                          width: `${Math.max(2, status.progress * 100)}%`,
                        },
                      ]}
                    />
                  </View>
                  <Text style={[styles.status, status.tone === 'over' && styles.statusOver]}>
                    {status.text}
                  </Text>
                </View>
              </AnimatedPressable>
            )
          })}
        </View>
      ) : null}

      {overSum ? (
        <View accessibilityRole="alert" style={styles.warning}>
          <Feather color={colors.linkStrong} name="info" size={16} />
          <Text style={styles.warningText}>
            {hidden
              ? 'Tổng hạn mức danh mục lớn hơn hạn mức tổng.'
              : `Tổng hạn mức danh mục ${format(overSum, currency)} lớn hơn hạn mức tổng ${format(budget.limitMinor ?? '0', currency)}.`}{' '}
            Billet vẫn giữ cả hai, chỉ nhắc để bạn cân lại.
          </Text>
        </View>
      ) : null}

      {editing ? (
        <View style={styles.editor}>
          {editing.isNew ? (
            <>
              <Text style={styles.editorLabel}>Chọn danh mục</Text>
              {catalog.data ? (
                choices.length ? (
                  <ScrollView
                    accessibilityRole="radiogroup"
                    contentContainerStyle={styles.chips}
                    horizontal
                    showsHorizontalScrollIndicator={false}
                  >
                    {choices.map((category) => {
                      const checked = editing.categoryId === category.id
                      return (
                        <AnimatedPressable
                          accessibilityLabel={category.name}
                          accessibilityRole="radio"
                          accessibilityState={{ checked }}
                          key={category.id}
                          onPress={() => setEditing({ categoryId: category.id, isNew: true })}
                          style={[styles.chip, checked && styles.chipChecked]}
                        >
                          <Feather
                            color={colors.text}
                            name={categoryIcon(category.icon)}
                            size={14}
                          />
                          <Text style={styles.chipText}>{category.name}</Text>
                        </AnimatedPressable>
                      )
                    })}
                  </ScrollView>
                ) : (
                  <Text style={styles.hint}>Mọi danh mục đều đã có hạn mức.</Text>
                )
              ) : (
                <Text style={styles.hint}>{catalog.error ?? 'Đang tải danh mục…'}</Text>
              )}
            </>
          ) : (
            <Text style={styles.editorLabel}>
              {byId.get(editing.categoryId ?? '')?.name ?? 'Danh mục'}
            </Text>
          )}
          <TextInput
            accessibilityLabel={`Hạn mức danh mục ${currency}`}
            keyboardType="decimal-pad"
            onChangeText={setAmount}
            placeholder={`Hạn mức mỗi kỳ (${currency})`}
            style={styles.input}
            textContentType="none"
            value={amount}
          />
          <View style={styles.actions}>
            <Action
              disabled={
                busy || !editing.categoryId || !limitMinor || limitMinor === current?.limitMinor
              }
              label="Lưu"
              onPress={save}
              primary
            />
            {current ? (
              <Action
                disabled={busy}
                hint="Từ kỳ này danh mục không còn hạn mức; các kỳ trước giữ nguyên"
                label="Bỏ hạn mức"
                onPress={clear}
              />
            ) : null}
            <Action
              disabled={busy}
              label="Hủy"
              onPress={() => {
                setEditing(null)
                setAmount('')
              }}
            />
          </View>
        </View>
      ) : (
        <AnimatedPressable
          accessibilityRole="button"
          onPress={() => {
            setEditing({ categoryId: null, isNew: true })
            setAmount('')
            setMessage(null)
          }}
          style={styles.add}
        >
          <Feather color={colors.link} name="plus" size={18} />
          <Text style={styles.addText}>Thêm hạn mức danh mục</Text>
        </AnimatedPressable>
      )}
      {message ? <Text style={styles.message}>{message}</Text> : null}
    </View>
  )
}

function Action({
  disabled,
  hint,
  label,
  onPress,
  primary,
}: {
  disabled?: boolean
  hint?: string
  label: string
  onPress(): void
  primary?: boolean
}) {
  return (
    <AnimatedPressable
      accessibilityHint={hint}
      accessibilityRole="button"
      accessibilityState={{ disabled: Boolean(disabled) }}
      disabled={disabled}
      onPress={onPress}
      style={[styles.action, primary && styles.actionPrimary, disabled && styles.disabled]}
    >
      <Text style={[styles.actionText, !primary && styles.actionTextSecondary]}>{label}</Text>
    </AnimatedPressable>
  )
}

const styles = StyleSheet.create({
  action: {
    alignItems: 'center',
    borderRadius: 14,
    justifyContent: 'center',
    minHeight: 44,
    paddingHorizontal: 14,
  },
  actionPrimary: { backgroundColor: colors.peach, flex: 1 },
  actionText: { color: colors.text, fontFamily: fonts.semibold, fontSize: 15 },
  actionTextSecondary: { color: colors.linkStrong },
  actions: { alignItems: 'center', flexDirection: 'row', gap: 6 },
  add: {
    alignItems: 'center',
    alignSelf: 'flex-start',
    flexDirection: 'row',
    gap: 6,
    minHeight: 44,
  },
  addText: { color: colors.link, fontFamily: fonts.semibold, fontSize: 15 },
  chip: {
    alignItems: 'center',
    backgroundColor: colors.chip,
    borderColor: 'transparent',
    borderRadius: 18,
    borderWidth: 1.5,
    flexDirection: 'row',
    gap: 6,
    minHeight: 40,
    paddingHorizontal: 12,
  },
  chipChecked: { backgroundColor: colors.card, borderColor: colors.linkStrong },
  chipText: { color: colors.text, fontFamily: fonts.medium, fontSize: 14 },
  chips: { gap: 8, paddingVertical: 2 },
  disabled: { opacity: 0.45 },
  editor: { backgroundColor: colors.canvas, borderRadius: 14, gap: 10, padding: 12 },
  editorLabel: { color: colors.text, fontFamily: fonts.semibold, fontSize: 14 },
  fill: { borderRadius: 2, height: 4 },
  group: { backgroundColor: colors.card, borderRadius: 18, gap: 10, padding: 18 },
  hint: { color: colors.textSecondary, fontFamily: fonts.regular, fontSize: 13, lineHeight: 19 },
  icon: { alignItems: 'center', borderRadius: 16, height: 32, justifyContent: 'center', width: 32 },
  input: {
    backgroundColor: colors.chip,
    borderRadius: 12,
    color: colors.text,
    fontFamily: fonts.medium,
    fontSize: 18,
    minHeight: 48,
    paddingHorizontal: 14,
  },
  label: { color: colors.text, fontFamily: fonts.semibold, fontSize: 15 },
  limit: { color: colors.textSecondary, fontFamily: fonts.medium, fontSize: 13 },
  list: { gap: 4 },
  message: {
    color: colors.textSecondary,
    fontFamily: fonts.medium,
    fontSize: 14,
    textAlign: 'center',
  },
  name: { color: colors.text, flex: 1, fontFamily: fonts.medium, fontSize: 15 },
  row: {
    alignItems: 'center',
    borderRadius: 12,
    flexDirection: 'row',
    gap: 12,
    minHeight: 56,
    paddingHorizontal: 6,
    paddingVertical: 6,
  },
  rowBody: { flex: 1, gap: 5 },
  rowLine: { alignItems: 'baseline', flexDirection: 'row', gap: 8 },
  rowSelected: { backgroundColor: colors.canvas },
  status: { color: colors.textSecondary, fontFamily: fonts.regular, fontSize: 12 },
  statusOver: { color: colors.linkStrong, fontFamily: fonts.semibold },
  track: { backgroundColor: colors.line, borderRadius: 2, height: 4, overflow: 'hidden' },
  warning: {
    alignItems: 'flex-start',
    backgroundColor: colors.canvas,
    borderRadius: 12,
    flexDirection: 'row',
    gap: 8,
    padding: 12,
  },
  warningText: {
    color: colors.text,
    flex: 1,
    fontFamily: fonts.regular,
    fontSize: 13,
    lineHeight: 19,
  },
})
