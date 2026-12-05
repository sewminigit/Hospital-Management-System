import { render, screen } from '@testing-library/react'
import { BrowserRouter } from 'react-router-dom'
import { AuthContext } from '../auth/auth-state'
import { LoginPage } from './LoginPage'
import { expect, test } from 'vitest'

test('renders accessible HMS login controls', () => {
  render(<BrowserRouter><AuthContext.Provider value={{ user: null, accessToken: null, loading: false, login: async () => undefined, logout: async () => undefined, completePasswordChange: async () => undefined }}><LoginPage /></AuthContext.Provider></BrowserRouter>)
  expect(screen.getByLabelText('Email address')).toBeTruthy()
  expect(screen.getByLabelText('Password')).toBeTruthy()
  expect(screen.getByRole('button', { name: 'Sign in' })).toBeTruthy()
})
