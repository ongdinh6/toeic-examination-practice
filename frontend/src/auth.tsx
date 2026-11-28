import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react'
import { auth, AUTH_REQUIRED_EVENT, type Me } from './api'

interface AuthState {
  /** null while the first /me check is in flight */
  me: Me | null
  login: (username: string, password: string) => Promise<void>
  logout: () => Promise<void>
}

const AuthContext = createContext<AuthState | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [me, setMe] = useState<Me | null>(null)

  useEffect(() => {
    auth
      .me()
      .then(setMe)
      .catch(() => setMe({ authenticated: false, username: null }))
    // Any admin call rejected with 401 (e.g. session expired, backend restarted) logs the UI out.
    const onRequired = () => setMe({ authenticated: false, username: null })
    window.addEventListener(AUTH_REQUIRED_EVENT, onRequired)
    return () => window.removeEventListener(AUTH_REQUIRED_EVENT, onRequired)
  }, [])

  const login = useCallback(async (username: string, password: string) => {
    setMe(await auth.login(username, password))
  }, [])

  const logout = useCallback(async () => {
    await auth.logout().catch(() => undefined)
    setMe({ authenticated: false, username: null })
  }, [])

  return <AuthContext.Provider value={{ me, login, logout }}>{children}</AuthContext.Provider>
}

// eslint-disable-next-line react-refresh/only-export-components
export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used inside <AuthProvider>')
  return ctx
}
