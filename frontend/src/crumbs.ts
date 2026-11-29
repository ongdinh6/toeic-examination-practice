import { createContext, useContext, useEffect } from 'react'

/** Lets a page name the last breadcrumb (an exam's title, a test's name, a learner's username). */
export const CrumbContext = createContext<(label: string | null) => void>(() => undefined)

/** Call from a page with its own name once it is known; cleared when the page goes away. */
export function useCrumb(label: string | null | undefined) {
  const setLabel = useContext(CrumbContext)
  useEffect(() => {
    setLabel(label ?? null)
    return () => setLabel(null)
  }, [label, setLabel])
}
