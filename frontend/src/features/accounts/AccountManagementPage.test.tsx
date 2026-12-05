import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, expect, test, vi } from 'vitest'
import { AuthContext } from '../../auth/auth-state'
import { adminApi, type Account } from '../../api/adminApi'
import { AccountManagementPage } from './AccountManagementPage'

vi.mock('../../api/adminApi', () => ({ adminApi: { staff: vi.fn(), provision: vi.fn(), roles: vi.fn(), enabled: vi.fn(), resetPassword: vi.fn() } }))

const staff = { id: 's1', staffId: 'S1', firstName: 'Asha', lastName: 'Perera', email: 'asha@synthetic.test', phoneNumber: '+94111234567', department: { id: 'd1', code: 'OPS', name: 'Operations', active: true }, designation: 'Nurse', employmentStatus: 'ACTIVE', joiningDate: '2026-01-01', account: null }
const session = { user: { id: 'a', email: 'admin@synthetic.test', roles: ['ADMIN'], mustChangePassword: false }, accessToken: 'token', loading: false, login: async () => undefined, logout: async () => undefined, completePasswordChange: async () => undefined }
const page = <T,>(content: T[]) => ({ content, page: 0, size: 100, totalElements: content.length, totalPages: 1 })

afterEach(() => { cleanup(); vi.resetAllMocks() })

function renderPage() { return render(<AuthContext.Provider value={session}><AccountManagementPage /></AuthContext.Provider>) }

test('provisions a staff account and replaces the stale provisioning form', async () => {
  let current: Account | null = null
  vi.mocked(adminApi.staff).mockImplementation(async () => page([{ ...staff, account: current }]))
  vi.mocked(adminApi.provision).mockImplementation(async () => { current = { id: 'u1', email: staff.email, roles: ['NURSE'], enabled: true, mustChangePassword: true }; return current })
  renderPage()
  await screen.findByText('Asha Perera')
  fireEvent.click(screen.getByRole('button', { name: 'Provision' }))
  fireEvent.click(screen.getByLabelText('NURSE'))
  fireEvent.change(screen.getByLabelText('Temporary password'), { target: { value: 'synthetic-password-123' } })
  fireEvent.click(screen.getByRole('button', { name: 'Provision account' }))
  await waitFor(() => expect(adminApi.provision).toHaveBeenCalledWith('token', 's1', { initialPassword: 'synthetic-password-123', roles: ['NURSE'] }))
  expect(await screen.findByText('Manage account')).toBeTruthy()
  expect(screen.queryByText('Provision account')).toBeNull()
})

test('updates roles and refreshes the selected account state', async () => {
  let current = { id: 'u1', email: staff.email, roles: ['DOCTOR'], enabled: true, mustChangePassword: false }
  vi.mocked(adminApi.staff).mockImplementation(async () => page([{ ...staff, account: current }]))
  vi.mocked(adminApi.roles).mockImplementation(async () => { current = { ...current, roles: ['NURSE'] }; return current })
  renderPage()
  await screen.findByText('Asha Perera')
  fireEvent.click(screen.getByRole('button', { name: 'Manage' }))
  fireEvent.click(screen.getByLabelText('DOCTOR'))
  fireEvent.click(screen.getByLabelText('NURSE'))
  fireEvent.click(screen.getByRole('button', { name: 'Save roles' }))
  await waitFor(() => expect(adminApi.roles).toHaveBeenCalledWith('token', 's1', { roles: ['NURSE'] }))
  expect(await screen.findByText('Roles updated. Active sessions were revoked.')).toBeTruthy()
  expect(screen.getByLabelText('NURSE')).toHaveProperty('checked', true)
})

test('deactivates and reactivates an account after confirmation', async () => {
  let current = { id: 'u1', email: staff.email, roles: ['DOCTOR'], enabled: true, mustChangePassword: false }
  vi.mocked(adminApi.staff).mockImplementation(async () => page([{ ...staff, account: current }]))
  vi.mocked(adminApi.enabled).mockImplementation(async (_token, _id, enabled) => { current = { ...current, enabled }; return current })
  renderPage()
  await screen.findByText('Asha Perera')
  fireEvent.click(screen.getByRole('button', { name: 'Manage' }))
  fireEvent.click(screen.getByRole('button', { name: 'Deactivate account' }))
  fireEvent.click(screen.getByRole('button', { name: 'Confirm' }))
  await waitFor(() => expect(adminApi.enabled).toHaveBeenCalledWith('token', 's1', false))
  expect(await screen.findByRole('button', { name: 'Activate account' })).toBeTruthy()
  fireEvent.click(screen.getByRole('button', { name: 'Activate account' }))
  fireEvent.click(screen.getByRole('button', { name: 'Confirm' }))
  await waitFor(() => expect(adminApi.enabled).toHaveBeenLastCalledWith('token', 's1', true))
  expect(await screen.findByRole('button', { name: 'Deactivate account' })).toBeTruthy()
})

test('resets an account password, clears the temporary password, and clears stale success state', async () => {
  const current = { id: 'u1', email: staff.email, roles: ['DOCTOR'], enabled: true, mustChangePassword: false }
  vi.mocked(adminApi.staff).mockResolvedValue(page([{ ...staff, account: current }]))
  vi.mocked(adminApi.roles).mockResolvedValue(current)
  vi.mocked(adminApi.resetPassword).mockResolvedValue({ ...current, mustChangePassword: true })
  renderPage()
  await screen.findByText('Asha Perera')
  fireEvent.click(screen.getByRole('button', { name: 'Manage' }))
  fireEvent.click(screen.getByRole('button', { name: 'Save roles' }))
  await screen.findByText('Roles updated. Active sessions were revoked.')
  fireEvent.change(screen.getByLabelText('New temporary password'), { target: { value: 'synthetic-reset-password' } })
  fireEvent.click(screen.getByRole('button', { name: 'Reset password' }))
  fireEvent.click(screen.getByRole('button', { name: 'Confirm' }))
  await waitFor(() => expect(adminApi.resetPassword).toHaveBeenCalledWith('token', 's1', 'synthetic-reset-password'))
  expect((screen.getByLabelText('New temporary password') as HTMLInputElement).value).toBe('')
  expect(screen.queryByText('Roles updated. Active sessions were revoked.')).toBeNull()
  expect(await screen.findByText('Password reset; the user must change it at sign-in.')).toBeTruthy()
})

test('prevents duplicate account mutations while a request is pending', async () => {
  const current = { id: 'u1', email: staff.email, roles: ['DOCTOR'], enabled: true, mustChangePassword: false }
  let resolveRoles: (() => void) | undefined
  vi.mocked(adminApi.staff).mockResolvedValue(page([{ ...staff, account: current }]))
  vi.mocked(adminApi.roles).mockImplementation(() => new Promise(resolve => { resolveRoles = () => resolve(current) }))
  renderPage()
  await screen.findByText('Asha Perera')
  fireEvent.click(screen.getByRole('button', { name: 'Manage' }))
  fireEvent.click(screen.getByRole('button', { name: 'Save roles' }))
  await waitFor(() => expect((screen.getByRole('button', { name: 'Save roles' }) as HTMLButtonElement).disabled).toBe(true))
  fireEvent.click(screen.getByRole('button', { name: 'Save roles' }))
  expect(adminApi.roles).toHaveBeenCalledTimes(1)
  resolveRoles?.()
  await waitFor(() => expect((screen.getByRole('button', { name: 'Save roles' }) as HTMLButtonElement).disabled).toBe(false))
})
