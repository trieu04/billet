import { Feather } from '@expo/vector-icons'
import { ActivityIndicator, Platform, Pressable, StyleSheet, Text, View } from 'react-native'

import {
  permissionPrimerContent,
  type PrimerPermission,
  type PrimerStatus,
} from './permission-primer-content'
import { colors, fonts } from './theme'

type PermissionPrimerProps = {
  permission: PrimerPermission
  status: PrimerStatus
  /** Ask the system for the permission, or open Settings when it is denied. */
  onAllow: () => void
  /** Omit when there is nothing to fall back to on this screen. */
  onLater?: () => void
  busy?: boolean
  /** `dark` sits on the camera frame; `light` on the app canvas. */
  tone?: 'light' | 'dark'
}

/** Explains why Billet needs a permission before the system prompt appears. */
export function PermissionPrimer({
  permission,
  status,
  onAllow,
  onLater,
  busy = false,
  tone = 'light',
}: PermissionPrimerProps) {
  const content = permissionPrimerContent(permission, status, Platform.OS)
  const dark = tone === 'dark'

  return (
    <View style={styles.container}>
      <View style={[styles.illustration, dark && styles.illustrationDark]}>
        <Feather color={dark ? colors.peach : colors.link} name={content.icon} size={34} />
      </View>
      <Text accessibilityRole="header" style={[styles.title, dark && styles.textOnDark]}>
        {content.title}
      </Text>
      <Text style={[styles.body, dark && styles.secondaryOnDark]}>{content.purpose}</Text>
      <Text style={[styles.body, dark && styles.secondaryOnDark]}>{content.dataNote}</Text>
      {content.deniedNote ? (
        <Text style={[styles.denied, dark && styles.textOnDark]}>{content.deniedNote}</Text>
      ) : null}
      <View style={styles.actions}>
        <Pressable
          accessibilityRole="button"
          accessibilityState={{ busy, disabled: busy }}
          disabled={busy}
          onPress={onAllow}
          style={({ pressed }) => [
            styles.allow,
            dark && styles.allowDark,
            pressed && styles.pressed,
          ]}
        >
          {busy ? (
            <ActivityIndicator color={dark ? colors.text : colors.card} />
          ) : (
            <Text style={[styles.allowText, dark && styles.allowTextDark]}>
              {content.allowLabel}
            </Text>
          )}
        </Pressable>
        {onLater ? (
          <Pressable
            accessibilityRole="button"
            disabled={busy}
            onPress={onLater}
            style={({ pressed }) => [styles.later, pressed && styles.pressed]}
          >
            <Text style={[styles.laterText, dark && styles.textOnDark]}>{content.laterLabel}</Text>
          </Pressable>
        ) : null}
      </View>
    </View>
  )
}

const styles = StyleSheet.create({
  container: { alignItems: 'center', gap: 10, maxWidth: 360, paddingHorizontal: 24, width: '100%' },
  illustration: {
    alignItems: 'center',
    backgroundColor: colors.peachSoft,
    borderRadius: 40,
    height: 80,
    justifyContent: 'center',
    marginBottom: 6,
    width: 80,
  },
  illustrationDark: { backgroundColor: 'rgba(255,255,255,0.08)' },
  title: {
    color: colors.text,
    fontFamily: fonts.bold,
    fontSize: 22,
    lineHeight: 28,
    textAlign: 'center',
  },
  body: {
    color: colors.textSecondary,
    fontFamily: fonts.regular,
    fontSize: 15,
    lineHeight: 21,
    textAlign: 'center',
  },
  denied: {
    color: colors.linkStrong,
    fontFamily: fonts.medium,
    fontSize: 15,
    lineHeight: 21,
    textAlign: 'center',
  },
  textOnDark: { color: 'white' },
  secondaryOnDark: { color: 'rgba(255,255,255,0.78)' },
  actions: { alignSelf: 'stretch', gap: 4, marginTop: 12 },
  allow: {
    alignItems: 'center',
    backgroundColor: colors.text,
    borderRadius: 16,
    justifyContent: 'center',
    minHeight: 52,
    paddingHorizontal: 20,
  },
  allowDark: { backgroundColor: colors.card },
  allowText: { color: colors.card, fontFamily: fonts.semibold, fontSize: 16 },
  allowTextDark: { color: colors.text },
  later: { alignItems: 'center', justifyContent: 'center', minHeight: 48 },
  laterText: { color: colors.text, fontFamily: fonts.medium, fontSize: 15 },
  pressed: { opacity: 0.7 },
})
