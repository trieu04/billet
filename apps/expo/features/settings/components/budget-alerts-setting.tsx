import { useState } from 'react'
import { Linking, StyleSheet, Switch, Text, View } from 'react-native'

import type { Settings } from '@/features/api/types'
import { usePushNotifications } from '@/features/notifications'
import { PermissionPrimer } from '@/features/ui/permission-primer'
import type { PrimerStatus } from '@/features/ui/permission-primer-content'
import { colors, fonts } from '@/features/ui/theme'

import { updateSettings } from '../settings-api'

/**
 * "Cảnh báo ngân sách" (F4): push at 80% and 100% of the total or a category limit. Turning it on
 * without notification permission explains why first, then asks.
 */
export function BudgetAlertsSetting({
  onSettings,
  settings,
  token,
}: {
  onSettings(next: Settings): void
  settings: Settings
  token: string | null
}) {
  const push = usePushNotifications()
  const [primer, setPrimer] = useState<PrimerStatus | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const save = async (budgetAlertsEnabled: boolean) => {
    if (!token) return
    setBusy(true)
    setError(null)
    try {
      onSettings(await updateSettings(token, { budgetAlertsEnabled }))
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Không thể lưu cài đặt')
    } finally {
      setBusy(false)
    }
  }

  const allow = async () => {
    setBusy(true)
    try {
      if ((await push.requestPermissionInContext()) === 'denied') {
        setPrimer('denied')
        return
      }
      setPrimer(null)
    } finally {
      setBusy(false)
    }
    await save(true)
  }

  const toggle = (next: boolean) => {
    if (!next || push.permission === 'granted' || push.permission === 'unavailable') {
      setPrimer(null)
      void save(next)
      return
    }
    setPrimer(push.permission === 'denied' ? 'denied' : 'undetermined')
  }

  return (
    <>
      <View style={styles.group}>
        <View style={styles.row}>
          <View style={styles.flex}>
            <Text style={styles.title}>Cảnh báo ngân sách</Text>
            <Text style={styles.hint}>
              Báo khi chi tới 80% và 100% hạn mức tổng hoặc hạn mức danh mục, mỗi mốc một lần trong
              kỳ.
            </Text>
          </View>
          <Switch
            accessibilityLabel="Cảnh báo ngân sách"
            disabled={busy}
            onValueChange={toggle}
            value={settings.budgetAlertsEnabled}
          />
        </View>
        {error ? <Text style={styles.error}>{error}</Text> : null}
      </View>
      {primer ? (
        <PermissionPrimer
          busy={busy}
          onAllow={() => {
            if (primer === 'denied') void Linking.openSettings()
            else void allow()
          }}
          onLater={() => setPrimer(null)}
          permission="notifications"
          status={primer}
        />
      ) : null}
    </>
  )
}

const styles = StyleSheet.create({
  error: { color: colors.linkStrong, fontFamily: fonts.medium, fontSize: 13 },
  flex: { flex: 1, gap: 4 },
  group: { backgroundColor: colors.card, borderRadius: 18, gap: 8, padding: 18 },
  hint: { color: colors.textSecondary, fontFamily: fonts.regular, fontSize: 13, lineHeight: 19 },
  row: { alignItems: 'center', flexDirection: 'row', gap: 12 },
  title: { color: colors.text, fontFamily: fonts.semibold, fontSize: 15 },
})
