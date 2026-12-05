import { cleanup, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, expect, test, vi } from 'vitest'
import { AuthProvider } from './AuthContext'
import { ProtectedRoute } from './ProtectedRoute'
import { useAuth } from './useAuth'
import { authApi } from '../api/authApi'

vi.mock('../api/authApi', () => ({ authApi: { refresh: vi.fn(), login: vi.fn(), logout: vi.fn(), changePassword: vi.fn() }, subscribeSession: vi.fn(() => () => undefined) }))

const restored = { accessToken: 'test-access-token', expiresIn: 60, user: { id: 'synthetic-id', email: 'clinician@synthetic.test', roles: ['DOCTOR'], mustChangePassword: false } }
function SessionProbe() { const { user, loading, logout } = useAuth(); return <><span>{loading ? 'loading' : user?.email ?? 'anonymous'}</span><button onClick={() => void logout()}>Log out</button></> }
function PasswordChangeProbe() { const { user, completePasswordChange, login } = useAuth(); return <><span>{user?.email ?? 'anonymous'}</span><button onClick={() => void completePasswordChange('synthetic-replacement-password')}>Change password</button><button onClick={() => void login('fresh@synthetic.test', 'synthetic-replacement-password')}>Reauthenticate</button></> }

afterEach(() => { cleanup(); vi.resetAllMocks() })

test('restores a session after a page refresh without browser token storage', async () => {
  window.localStorage.clear()
  window.sessionStorage.clear()
  vi.mocked(authApi.refresh).mockResolvedValue(restored)
  render(<AuthProvider><SessionProbe /></AuthProvider>)
  await screen.findByText('clinician@synthetic.test')
  expect(authApi.refresh).toHaveBeenCalledTimes(1)
  expect(window.localStorage.length).toBe(0)
  expect(window.sessionStorage.length).toBe(0)
})

test('redirects a failed restored session away from protected content', async () => {
  vi.mocked(authApi.refresh).mockRejectedValue(new Error('expired'))
  render(<MemoryRouter initialEntries={['/dashboard']}><AuthProvider><Routes><Route path="/login" element={<p>Login</p>} /><Route element={<ProtectedRoute />}><Route path="/dashboard" element={<p>Protected dashboard</p>} /></Route></Routes></AuthProvider></MemoryRouter>)
  await screen.findByText('Login')
  expect(screen.queryByText('Protected dashboard')).toBeNull()
})

test('logout clears the in-memory authentication state', async () => {
  vi.mocked(authApi.refresh).mockResolvedValue(restored)
  vi.mocked(authApi.logout).mockResolvedValue(undefined)
  render(<AuthProvider><SessionProbe /></AuthProvider>)
  await screen.findByText('clinician@synthetic.test')
  screen.getByRole('button', { name: 'Log out' }).click()
  await waitFor(() => expect(screen.getByText('anonymous')).toBeTruthy())
})

test('clears a changed-password session and permits fresh authentication', async () => {
  const temporary = { ...restored, user: { ...restored.user, mustChangePassword: true } }
  const fresh = { ...restored, accessToken: 'fresh-access-token', user: { ...restored.user, email: 'fresh@synthetic.test', mustChangePassword: false } }
  vi.mocked(authApi.refresh).mockResolvedValue(temporary)
  vi.mocked(authApi.changePassword).mockResolvedValue(undefined)
  vi.mocked(authApi.login).mockResolvedValue(fresh)
  render(<AuthProvider><PasswordChangeProbe /></AuthProvider>)
  await screen.findByText('clinician@synthetic.test')
  screen.getByRole('button', { name: 'Change password' }).click()
  await waitFor(() => expect(screen.getByText('anonymous')).toBeTruthy())
  expect(authApi.changePassword).toHaveBeenCalledWith('test-access-token', 'synthetic-replacement-password')
  screen.getByRole('button', { name: 'Reauthenticate' }).click()
  await screen.findByText('fresh@synthetic.test')
})
