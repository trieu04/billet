/* oxlint-disable react/only-export-components */
import {
  Animated,
  type DimensionValue,
  Platform,
  type StyleProp,
  StyleSheet,
  View,
  type ViewStyle,
} from 'react-native'
import { createContext, type ReactNode, useContext, useEffect, useState } from 'react'

import { useReducedMotion } from './motion'
import { colors } from './theme'

const useNativeDriver = Platform.OS !== 'web'
const SKELETON_PULSE_MS = 900
const SKELETON_MIN_OPACITY = 0.45

const PulseContext = createContext<Animated.Value | null>(null)

function usePulse(enabled = true) {
  const reducedMotion = useReducedMotion()
  const [opacity] = useState(() => new Animated.Value(1))

  useEffect(() => {
    if (!enabled || reducedMotion) {
      opacity.setValue(1)
      return
    }
    const animation = Animated.loop(
      Animated.sequence([
        Animated.timing(opacity, {
          toValue: SKELETON_MIN_OPACITY,
          duration: SKELETON_PULSE_MS,
          useNativeDriver,
        }),
        Animated.timing(opacity, { toValue: 1, duration: SKELETON_PULSE_MS, useNativeDriver }),
      ]),
    )
    animation.start()
    return () => animation.stop()
  }, [enabled, opacity, reducedMotion])

  return opacity
}

type SkeletonGroupProps = {
  children: ReactNode
  /** Read once by screen readers in place of the individual blocks. */
  label?: string
  style?: StyleProp<ViewStyle>
}

/** Wraps the placeholder blocks of one loading layout so they pulse together. */
export function SkeletonGroup({ children, label = 'Đang tải', style }: SkeletonGroupProps) {
  const pulse = usePulse()

  return (
    <PulseContext.Provider value={pulse}>
      <View
        accessible
        accessibilityLabel={label}
        accessibilityRole="progressbar"
        accessibilityState={{ busy: true }}
        style={style}
      >
        {children}
      </View>
    </PulseContext.Provider>
  )
}

type SkeletonProps = {
  width?: DimensionValue
  height: DimensionValue
  radius?: number
  style?: StyleProp<ViewStyle>
}

/** A placeholder block shaped like the content it stands in for. */
export function Skeleton({ width = '100%', height, radius = 10, style }: SkeletonProps) {
  const shared = useContext(PulseContext)
  // Animates only when the block sits outside a SkeletonGroup.
  const own = usePulse(shared === null)

  return (
    <Animated.View
      accessibilityElementsHidden
      importantForAccessibility="no-hide-descendants"
      style={[
        styles.block,
        { borderRadius: radius, height, width },
        style,
        { opacity: shared ?? own },
      ]}
    />
  )
}

const styles = StyleSheet.create({
  block: { backgroundColor: colors.line },
})
