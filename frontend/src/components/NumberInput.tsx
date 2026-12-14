import { useState, type InputHTMLAttributes } from 'react'

interface NumberInputProps extends Omit<InputHTMLAttributes<HTMLInputElement>, 'type' | 'value' | 'onChange'> {
  value: number
  /** Called with each valid number typed; an empty or partial entry is left alone. */
  onValue: (n: number) => void
}

/**
 * A number field that can be cleared while typing. It keeps what's typed until the field loses focus,
 * so emptying it to type a new amount doesn't snap back to the saved value.
 */
export function NumberInput({ value, onValue, onBlur, ...rest }: NumberInputProps) {
  const [draft, setDraft] = useState<string | null>(null)
  return (
    <input
      {...rest}
      type="number"
      value={draft ?? String(value)}
      onChange={(e) => {
        const text = e.target.value
        setDraft(text)
        const n = Number(text)
        if (text.trim() !== '' && Number.isFinite(n)) onValue(n)
      }}
      onBlur={(e) => {
        setDraft(null)
        onBlur?.(e)
      }}
    />
  )
}
