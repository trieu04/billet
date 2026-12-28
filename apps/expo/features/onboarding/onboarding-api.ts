import { apiRequest } from '../api/client'
import type { Profile, Settings } from '../api/types'

export function fetchProfile(token: string) {
  return apiRequest<Profile>('/profile', { token })
}

/** Records on the server that the introduction was finished or skipped. */
export function markIntroCompleted(token: string) {
  return apiRequest<Settings>('/profile/settings', {
    body: { introCompleted: true },
    method: 'PATCH',
    token,
  })
}

/** "Ẩn" on the checklist; the server records the time. */
export function dismissChecklist(token: string) {
  return apiRequest<Settings>('/profile/settings', {
    body: { checklistDismissed: true },
    method: 'PATCH',
    token,
  })
}
