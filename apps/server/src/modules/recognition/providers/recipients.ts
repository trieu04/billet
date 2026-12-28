import { createHash } from 'node:crypto'
import type { DecisionConfigValues } from '../../../configs/app.config'
import type { DecisionRecipient } from '../interface'

export const GOOGLE_RECIPIENT: DecisionRecipient = {
  id: 'google-ai-studio',
  name: 'Google AI Studio',
}

/** The id follows the host and the name, so that pointing the adapter elsewhere asks every user again. */
export function compatibleRecipient(baseUrl: string, name: string): DecisionRecipient {
  const digest = createHash('sha256')
    .update(`${new URL(baseUrl).host}\n${name}`)
    .digest('hex')
  return { id: `openai-compatible-${digest.slice(0, 12)}`, name }
}

/** Recipients users are asked about ahead of use, from `EXPENSE_DECISION_CONSENT_PROVIDERS`. */
export function plannedRecipients(config: DecisionConfigValues): DecisionRecipient[] {
  return config.consentProviders.map((id) =>
    id === 'google-ai-studio'
      ? GOOGLE_RECIPIENT
      : compatibleRecipient(config.baseUrl, config.recipientName),
  )
}
