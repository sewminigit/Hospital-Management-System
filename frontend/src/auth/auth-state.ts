import { createContext } from 'react'
import type { AuthUser } from '../api/authApi'

export type AuthState = {
  user: AuthUser | null
  accessToken: string | null
  loading: boolean
  login: (email: string, password: string) => Promise<void>
  logout: () => Promise<void>
  completePasswordChange: (newPassword: string) => Promise<void>
}

export const AuthContext = createContext<AuthState | undefined>(undefined)
