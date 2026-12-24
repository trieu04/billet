import { Modal, Pressable, StyleSheet, View } from 'react-native'

import { PermissionPrimer } from '@/features/ui/permission-primer'
import type { PrimerStatus } from '@/features/ui/permission-primer-content'
import { colors } from '@/features/ui/theme'

/**
 * Location primer (F5) shown over the expense form the first time "Dùng vị trí hiện tại" is
 * tapped, and again with "Mở Cài đặt" once the permission is blocked.
 */
export function LocationPrimerSheet({
  onAllow,
  onLater,
  status,
}: {
  onAllow(): void
  onLater(): void
  status: PrimerStatus | null
}) {
  return (
    <Modal animationType="fade" onRequestClose={onLater} transparent visible={status !== null}>
      <View style={styles.backdrop}>
        <Pressable
          accessibilityElementsHidden
          importantForAccessibility="no"
          onPress={onLater}
          style={StyleSheet.absoluteFill}
        />
        <View accessibilityViewIsModal style={styles.sheet}>
          {status ? (
            <PermissionPrimer
              onAllow={onAllow}
              onLater={onLater}
              permission="location"
              status={status}
            />
          ) : null}
        </View>
      </View>
    </Modal>
  )
}

const styles = StyleSheet.create({
  backdrop: {
    alignItems: 'center',
    backgroundColor: 'rgba(31, 27, 24, 0.45)',
    flex: 1,
    justifyContent: 'center',
    padding: 20,
  },
  sheet: {
    alignItems: 'center',
    backgroundColor: colors.card,
    borderRadius: 28,
    maxWidth: 420,
    paddingVertical: 28,
    width: '100%',
  },
})
