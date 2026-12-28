import { router } from 'expo-router'
import { useEffect } from 'react'

import { useSession } from '../auth/session'
import { useShareInbox } from '../share'
import { fetchProfile } from './onboarding-api'
import { shouldShowIntro } from './onboarding-model'
import { readOnboardingFlag } from './onboarding-storage'

// Checked once per account per app run, so returning to the tabs never re-opens the intro.
const checked = new Set<string>()

/** Opens the first-run introduction over the tabs when the account qualifies (F5). */
export function useIntroGate() {
  const { token, user } = useSession()
  const { pending } = useShareInbox()
  const sharePending = Boolean(pending)

  useEffect(() => {
    if (!token || !user || checked.has(user.id)) return
    checked.add(user.id)
    let active = true
    let settled = false
    void Promise.all([fetchProfile(token), readOnboardingFlag('introDone', user.id)])
      .then(([profile, doneOnDevice]) => {
        settled = true
        if (
          active &&
          shouldShowIntro({
            introCompletedAt: profile.settings.introCompletedAt,
            expenseCount: profile.expenseCount,
            doneOnDevice: Boolean(doneOnDevice),
            sharePending,
          })
        )
          router.push('/intro')
      })
      // Without the profile the intro simply waits for the next launch.
      .catch(() => {
        settled = true
        checked.delete(user.id)
      })
    return () => {
      active = false
      // An unfinished check, e.g. a pending share arriving, runs again with the new inputs.
      if (!settled) checked.delete(user.id)
    }
  }, [sharePending, token, user])
}
