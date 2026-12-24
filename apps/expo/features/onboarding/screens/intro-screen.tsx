import { Feather } from '@expo/vector-icons'
import { router } from 'expo-router'
import { type ReactNode, useState } from 'react'
import { Animated, ScrollView, StyleSheet, Text, View } from 'react-native'
import { SafeAreaView } from 'react-native-safe-area-context'

import { useSession } from '@/features/auth/session'
import { openManualEntry } from '@/features/expense'
import { AnimatedPressable, useEntranceAnimation } from '@/features/ui/motion'
import { colors, fonts } from '@/features/ui/theme'

import { markIntroCompleted } from '../onboarding-api'
import { type Habit, HABITS, INTRO_STEPS, introEnding } from '../onboarding-model'
import { writeOnboardingFlag } from '../onboarding-storage'

const STEPS = [
  {
    title: 'Chụp là xong',
    body: 'Trả tiền xong thì chụp một tấm, nhập số tiền. Billet lưu lại cùng giờ và nơi bạn chi.',
  },
  {
    title: 'Mỗi khoản chi là một khoảnh khắc',
    body: 'Nhật ký giữ ảnh và lời ghi chú, nên xem lại là nhớ ngay mình đã chi cho gì.',
  },
  {
    title: 'Biết hôm nay nên chi bao nhiêu',
    body: 'Đặt ngân sách tháng, Billet chia ra mức mỗi ngày và cho bạn biết khi sắp chạm.',
  },
  {
    title: 'Trước giờ bạn ghi chi tiêu thế nào?',
    body: 'Câu trả lời chỉ nằm trên máy này, để Billet nói chuyện với bạn cho hợp.',
  },
] as const

/** First-run introduction (F5): four screens, skippable from any of them. */
export function IntroScreen() {
  const { token, user } = useSession()
  const [step, setStep] = useState(0)
  // Kept in this screen's state only: never sent to the server or analytics.
  const [habit, setHabit] = useState<Habit | null>(null)
  const last = step === INTRO_STEPS - 1
  const content = STEPS[step]
  const ending = introEnding(habit)

  const complete = () => {
    if (user) void writeOnboardingFlag('introDone', user.id, new Date().toISOString())
    // The local flag covers a failed request; the server mark follows the account elsewhere.
    if (token) void markIntroCompleted(token).catch(() => undefined)
  }

  const skip = () => {
    complete()
    if (router.canGoBack()) router.back()
    else router.replace('/')
  }

  return (
    <SafeAreaView edges={['top', 'bottom']} style={styles.safe}>
      <View style={styles.top}>
        <View
          accessibilityLabel={`Bước ${step + 1}/${INTRO_STEPS}`}
          accessibilityRole="progressbar"
          accessibilityValue={{ min: 1, max: INTRO_STEPS, now: step + 1 }}
          accessible
          style={styles.segments}
        >
          {Array.from({ length: INTRO_STEPS }, (_, index) => (
            <View key={index} style={[styles.segment, index <= step && styles.segmentDone]} />
          ))}
        </View>
        <AnimatedPressable
          accessibilityHint="Bỏ qua phần giới thiệu và vào nhật ký"
          accessibilityRole="button"
          onPress={skip}
          style={styles.skip}
        >
          <Text style={styles.skipText}>Bỏ qua</Text>
        </AnimatedPressable>
      </View>

      <ScrollView contentContainerStyle={styles.content}>
        <StepBody key={step}>
          <Demo step={step} />
          <Text accessibilityRole="header" style={styles.title}>
            {content.title}
          </Text>
          <Text style={styles.body}>{content.body}</Text>
          {last ? (
            <View accessibilityRole="radiogroup" style={styles.options}>
              {HABITS.map((option) => {
                const checked = habit === option.value
                return (
                  <AnimatedPressable
                    accessibilityRole="radio"
                    accessibilityState={{ checked }}
                    key={option.value}
                    onPress={() => setHabit(option.value)}
                    style={[styles.option, checked && styles.optionChecked]}
                  >
                    <Feather
                      color={checked ? colors.linkStrong : colors.textSecondary}
                      name={checked ? 'check-circle' : 'circle'}
                      size={18}
                    />
                    <Text style={styles.optionText}>{option.label}</Text>
                  </AnimatedPressable>
                )
              })}
            </View>
          ) : null}
          {last ? (
            <View accessibilityLiveRegion="polite" style={styles.ending}>
              <Text style={styles.endingTitle}>{ending.title}</Text>
              <Text style={styles.body}>{ending.body}</Text>
            </View>
          ) : null}
        </StepBody>
      </ScrollView>

      <View style={styles.footer}>
        {last ? (
          <>
            <Primary
              icon="camera"
              label="Chụp khoảnh khắc đầu tiên"
              onPress={() => {
                complete()
                router.replace('/capture')
              }}
            />
            <Secondary
              label="Nhập tay"
              onPress={() => {
                complete()
                openManualEntry('replace')
              }}
            />
          </>
        ) : (
          <Primary label="Tiếp tục" onPress={() => setStep((current) => current + 1)} />
        )}
      </View>
    </SafeAreaView>
  )
}

function StepBody({ children }: { children: ReactNode }) {
  const entrance = useEntranceAnimation(0, 14)
  return <Animated.View style={[styles.step, entrance]}>{children}</Animated.View>
}

/** Static drawings of the product; none of these figures reach the real journal. */
function Demo({ step }: { step: number }) {
  return (
    <View
      accessibilityElementsHidden
      importantForAccessibility="no-hide-descendants"
      style={styles.demo}
    >
      {step === 0 ? <CaptureDemo /> : null}
      {step === 1 ? <MomentsDemo /> : null}
      {step === 2 ? <PaceDemo /> : null}
      {step === 3 ? <HabitDemo /> : null}
    </View>
  )
}

function CaptureDemo() {
  return (
    <View style={styles.row}>
      <View style={[styles.tile, { backgroundColor: colors.camera }]}>
        <Feather color={colors.peach} name="camera" size={26} />
      </View>
      <Feather color={colors.textSecondary} name="arrow-right" size={18} />
      <View style={[styles.tile, { backgroundColor: colors.card }]}>
        <Text style={styles.demoAmount}>45.000₫</Text>
      </View>
      <Feather color={colors.textSecondary} name="arrow-right" size={18} />
      <View style={[styles.tile, { backgroundColor: colors.sage }]}>
        <Feather color={colors.greenText} name="check" size={22} />
        <Text style={styles.demoSaved}>Đã lưu</Text>
      </View>
    </View>
  )
}

function MomentsDemo() {
  return (
    <View style={styles.moments}>
      <MomentCard
        caption="Cà phê sáng"
        color={colors.peachSoft}
        icon="coffee"
        style={{ transform: [{ rotate: '-5deg' }] }}
      />
      <MomentCard
        caption="Chợ cuối tuần"
        color={colors.sage}
        icon="shopping-bag"
        style={{ marginLeft: -18, marginTop: 18, transform: [{ rotate: '4deg' }] }}
      />
    </View>
  )
}

function MomentCard({
  caption,
  color,
  icon,
  style,
}: {
  caption: string
  color: string
  icon: 'coffee' | 'shopping-bag'
  style?: object
}) {
  return (
    <View style={[styles.momentCard, style]}>
      <View style={[styles.momentPhoto, { backgroundColor: color }]}>
        <Feather color={colors.text} name={icon} size={28} />
      </View>
      <Text style={styles.momentCaption}>{caption}</Text>
    </View>
  )
}

function PaceDemo() {
  return (
    <View style={styles.pace}>
      <View style={styles.paceRing}>
        <View style={styles.paceRingFill} />
      </View>
      <View style={styles.paceText}>
        <Text style={styles.paceTitle}>Hôm nay 60.000₫</Text>
        <Text style={styles.paceDetail}>Mức 120.000₫/ngày · còn 14 ngày</Text>
      </View>
    </View>
  )
}

function HabitDemo() {
  return (
    <View style={[styles.tile, styles.habitTile]}>
      <Feather color={colors.link} name="book-open" size={30} />
    </View>
  )
}

function Primary({ icon, label, onPress }: { icon?: 'camera'; label: string; onPress(): void }) {
  return (
    <AnimatedPressable accessibilityRole="button" onPress={onPress} style={styles.primary}>
      {icon ? <Feather color={colors.card} name={icon} size={18} /> : null}
      <Text style={styles.primaryText}>{label}</Text>
    </AnimatedPressable>
  )
}

function Secondary({ label, onPress }: { label: string; onPress(): void }) {
  return (
    <AnimatedPressable accessibilityRole="button" onPress={onPress} style={styles.secondary}>
      <Text style={styles.secondaryText}>{label}</Text>
    </AnimatedPressable>
  )
}

const styles = StyleSheet.create({
  body: {
    color: colors.textSecondary,
    fontFamily: fonts.regular,
    fontSize: 16,
    lineHeight: 23,
    textAlign: 'center',
  },
  content: { flexGrow: 1, justifyContent: 'center', paddingHorizontal: 24, paddingVertical: 16 },
  demo: { alignItems: 'center', justifyContent: 'center', marginBottom: 20, minHeight: 170 },
  demoAmount: { color: colors.text, fontFamily: fonts.amount, fontSize: 17 },
  demoSaved: { color: colors.greenText, fontFamily: fonts.semibold, fontSize: 12 },
  ending: {
    alignSelf: 'stretch',
    backgroundColor: colors.card,
    borderRadius: 18,
    gap: 6,
    marginTop: 8,
    padding: 16,
  },
  endingTitle: {
    color: colors.text,
    fontFamily: fonts.semibold,
    fontSize: 17,
    textAlign: 'center',
  },
  footer: {
    alignSelf: 'center',
    gap: 4,
    maxWidth: 480,
    paddingBottom: 8,
    paddingHorizontal: 24,
    width: '100%',
  },
  habitTile: { backgroundColor: colors.butter, height: 96, width: 96 },
  momentCaption: { color: colors.text, fontFamily: fonts.medium, fontSize: 13 },
  momentCard: {
    backgroundColor: colors.card,
    borderRadius: 18,
    gap: 8,
    padding: 10,
    shadowColor: colors.text,
    shadowOffset: { height: 6, width: 0 },
    shadowOpacity: 0.08,
    shadowRadius: 12,
    width: 130,
  },
  momentPhoto: {
    alignItems: 'center',
    aspectRatio: 4 / 5,
    borderRadius: 12,
    justifyContent: 'center',
  },
  moments: { flexDirection: 'row' },
  option: {
    alignItems: 'center',
    backgroundColor: colors.card,
    borderColor: 'transparent',
    borderRadius: 14,
    borderWidth: 1.5,
    flexDirection: 'row',
    gap: 10,
    minHeight: 50,
    paddingHorizontal: 14,
  },
  optionChecked: { borderColor: colors.linkStrong },
  optionText: { color: colors.text, fontFamily: fonts.medium, fontSize: 16 },
  options: { alignSelf: 'stretch', gap: 8, marginTop: 8 },
  pace: {
    alignItems: 'center',
    backgroundColor: colors.card,
    borderRadius: 20,
    flexDirection: 'row',
    gap: 14,
    padding: 16,
  },
  paceDetail: { color: colors.textSecondary, fontFamily: fonts.regular, fontSize: 13 },
  paceRing: {
    borderColor: colors.chip,
    borderRadius: 22,
    borderWidth: 5,
    height: 44,
    overflow: 'hidden',
    width: 44,
  },
  paceRingFill: {
    backgroundColor: '#9DBF92',
    bottom: 0,
    height: '50%',
    left: 0,
    position: 'absolute',
    right: 0,
  },
  paceText: { gap: 2 },
  paceTitle: { color: colors.text, fontFamily: fonts.semibold, fontSize: 16 },
  primary: {
    alignItems: 'center',
    backgroundColor: colors.text,
    borderRadius: 16,
    flexDirection: 'row',
    gap: 8,
    justifyContent: 'center',
    minHeight: 54,
  },
  primaryText: { color: colors.card, fontFamily: fonts.semibold, fontSize: 16 },
  row: { alignItems: 'center', flexDirection: 'row', gap: 8 },
  safe: { backgroundColor: colors.canvas, flex: 1 },
  secondary: { alignItems: 'center', justifyContent: 'center', minHeight: 48 },
  secondaryText: { color: colors.text, fontFamily: fonts.medium, fontSize: 15 },
  segment: { backgroundColor: colors.line, borderRadius: 2, flex: 1, height: 4 },
  segmentDone: { backgroundColor: colors.linkStrong },
  segments: { flex: 1, flexDirection: 'row', gap: 6 },
  skip: { alignItems: 'center', justifyContent: 'center', minHeight: 44, paddingHorizontal: 8 },
  skipText: { color: colors.text, fontFamily: fonts.medium, fontSize: 15 },
  step: { alignItems: 'center', alignSelf: 'center', gap: 10, maxWidth: 480, width: '100%' },
  tile: {
    alignItems: 'center',
    borderRadius: 18,
    gap: 4,
    height: 76,
    justifyContent: 'center',
    width: 76,
  },
  title: {
    color: colors.text,
    fontFamily: fonts.bold,
    fontSize: 26,
    lineHeight: 32,
    textAlign: 'center',
  },
  top: {
    alignItems: 'center',
    flexDirection: 'row',
    gap: 12,
    paddingHorizontal: 20,
    paddingTop: 8,
  },
})
