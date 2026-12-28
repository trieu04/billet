/* oxlint-disable react/only-export-components */
import * as SecureStore from 'expo-secure-store'
import {
  createContext,
  type PropsWithChildren,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
} from 'react'
import { Platform } from 'react-native'

import { moneyDisplay, parseStoredVisibility } from './money-display'

const STORAGE_KEY = 'billet.money-hidden'

export type MoneyFormat = (amountMinor: string, currency?: string) => string

type MoneyVisibilityValue = {
  /** Amounts show as "•••" on this device (F7). */
  hidden: boolean
  setHidden(value: boolean): void
  /** The amount as text, or "•••" when hidden. For strings; prefer `<Money>` in JSX. */
  format: MoneyFormat
}

const MoneyVisibilityContext = createContext<MoneyVisibilityValue | null>(null)

/** Hide amounts on this device only, for showing the phone to someone else. Not synced. */
export function MoneyVisibilityProvider({ children }: PropsWithChildren) {
  const [hidden, setHiddenState] = useState(false)

  useEffect(() => {
    let active = true
    void readStored()
      .then((value) => {
        if (active) setHiddenState(parseStoredVisibility(value))
      })
      .catch(() => undefined)
    return () => {
      active = false
    }
  }, [])

  const setHidden = useCallback((value: boolean) => {
    setHiddenState(value)
    void writeStored(value ? 'hidden' : 'visible').catch(() => undefined)
  }, [])

  const format = useCallback(
    (amountMinor: string, currency = 'VND') => moneyDisplay(amountMinor, currency, hidden).text,
    [hidden],
  )

  const value = useMemo(() => ({ hidden, setHidden, format }), [format, hidden, setHidden])
  return <MoneyVisibilityContext.Provider value={value}>{children}</MoneyVisibilityContext.Provider>
}

export function useMoneyVisibility() {
  const value = useContext(MoneyVisibilityContext)
  if (!value) throw new Error('useMoneyVisibility must be used inside MoneyVisibilityProvider')
  return value
}

async function readStored() {
  if (Platform.OS === 'web') return globalThis.localStorage?.getItem(STORAGE_KEY) ?? null
  return SecureStore.getItemAsync(STORAGE_KEY)
}

async function writeStored(value: string) {
  if (Platform.OS === 'web') {
    globalThis.localStorage?.setItem(STORAGE_KEY, value)
    return
  }
  await SecureStore.setItemAsync(STORAGE_KEY, value)
}
