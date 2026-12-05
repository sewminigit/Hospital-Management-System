import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { expect, test } from 'vitest'
import { AdminRoute } from './AdminRoute'
import { AuthContext } from './auth-state'
import { ProtectedRoute } from './ProtectedRoute'

const actions = { login: async () => undefined, logout: async () => undefined, completePasswordChange: async () => undefined }

test('redirects mandatory-password users to the password-change route', async () => {
  const state = { ...actions, accessToken: 'token', loading: false, user: { id: 'u1', email: 'temporary@synthetic.test', roles: ['DOCTOR'], mustChangePassword: true } }
  render(<MemoryRouter initialEntries={['/dashboard']}><AuthContext.Provider value={state}><Routes><Route path="/change-password" element={<p>Change password</p>} /><Route element={<ProtectedRoute />}><Route path="/dashboard" element={<p>Dashboard</p>} /></Route></Routes></AuthContext.Provider></MemoryRouter>)
  expect(await screen.findByText('Change password')).toBeTruthy()
  expect(screen.queryByText('Dashboard')).toBeNull()
})

test('redirects non-admin users away from administrative routes', async () => {
  const state = { ...actions, accessToken: 'token', loading: false, user: { id: 'u1', email: 'doctor@synthetic.test', roles: ['DOCTOR'], mustChangePassword: false } }
  render(<MemoryRouter initialEntries={['/accounts']}><AuthContext.Provider value={state}><Routes><Route path="/dashboard" element={<p>Dashboard</p>} /><Route element={<ProtectedRoute />}><Route element={<AdminRoute />}><Route path="/accounts" element={<p>Accounts</p>} /></Route></Route></Routes></AuthContext.Provider></MemoryRouter>)
  expect(await screen.findByText('Dashboard')).toBeTruthy()
  expect(screen.queryByText('Accounts')).toBeNull()
})
