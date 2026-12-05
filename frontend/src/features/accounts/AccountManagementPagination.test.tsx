import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, expect, test, vi } from 'vitest'
import { adminApi, type Account, type Staff } from '../../api/adminApi'
import { AuthContext } from '../../auth/auth-state'
import { AccountManagementPage } from './AccountManagementPage'

vi.mock('../../api/adminApi', () => ({ adminApi: { staff: vi.fn(), provision: vi.fn(), roles: vi.fn(), enabled: vi.fn(), resetPassword: vi.fn() } }))

const account: Account = { id: 'u1', email: 'asha@synthetic.test', roles: ['DOCTOR'], enabled: true, mustChangePassword: false }
const staff = (id: string, name: string, value: Account | null = account): Staff => ({ id, staffId: id.toUpperCase(), firstName: name, lastName: 'Perera', email: `${id}@synthetic.test`, phoneNumber: '+94111234567', department: { id: 'd1', code: 'OPS', name: 'Operations', active: true }, designation: 'Nurse', employmentStatus: 'ACTIVE', joiningDate: '2026-01-01', account: value })
const response = (content: Staff[], page = 0, total = content.length, totalPages = 1) => ({ content, page, size: 20, totalElements: total, totalPages })
const session = { user: { id: 'a', email: 'admin@synthetic.test', roles: ['ADMIN'], mustChangePassword: false }, accessToken: 'token', loading: false, login: async () => undefined, logout: async () => undefined, completePasswordChange: async () => undefined }

afterEach(() => { cleanup(); vi.resetAllMocks() })

function renderPage() { return render(<AuthContext.Provider value={session}><AccountManagementPage /></AuthContext.Provider>) }
function lastQuery() { return String(vi.mocked(adminApi.staff).mock.calls.at(-1)?.[1]) }

test('navigates deterministic pages, respects boundaries, and resets to page zero for combined filters', async () => {
  vi.mocked(adminApi.staff).mockImplementation(async (_token, query) => {
    const page = new URLSearchParams(query).get('page')
    return page === '1' ? response([staff('s21', 'Page two')], 1, 40, 2) : response([staff('s1', 'Page one')], 0, 40, 2)
  })
  renderPage()
  await screen.findByText('Page one Perera')
  expect((screen.getByRole('button', { name: 'Previous' }) as HTMLButtonElement).disabled).toBe(true)
  fireEvent.click(screen.getByRole('button', { name: 'Next' }))
  expect(await screen.findByText('Page two Perera')).toBeTruthy()
  expect(lastQuery()).toContain('page=1')
  expect((screen.getByRole('button', { name: 'Next' }) as HTMLButtonElement).disabled).toBe(true)
  fireEvent.change(screen.getByLabelText('Search accounts'), { target: { value: 'page' } })
  fireEvent.change(screen.getByLabelText('Role'), { target: { value: 'DOCTOR' } })
  fireEvent.change(screen.getByLabelText('Account status'), { target: { value: 'ACTIVE' } })
  await waitFor(() => expect(lastQuery()).toContain('q=page'))
  expect(lastQuery()).toContain('page=0')
  expect(lastQuery()).toContain('role=DOCTOR')
  expect(lastQuery()).toContain('accountStatus=ACTIVE')
})

test('recovers an out-of-range page once and handles zero results without a retry loop', async () => {
  vi.mocked(adminApi.staff)
    .mockResolvedValueOnce(response([staff('s1', 'First')], 0, 40, 2))
    .mockResolvedValueOnce(response([], 1, 0, 0))
    .mockResolvedValueOnce(response([], 0, 0, 0))
  renderPage()
  await screen.findByText('First Perera')
  fireEvent.click(screen.getByRole('button', { name: 'Next' }))
  expect(await screen.findByText('No staff records available.')).toBeTruthy()
  await new Promise(resolve => setTimeout(resolve, 400))
  expect(adminApi.staff).toHaveBeenCalledTimes(3)
  expect(lastQuery()).toContain('page=0')
  expect(screen.queryByText(/Page 0 of/)).toBeNull()
})

test('ignores stale responses during rapid filter changes and clears a previous request error after success', async () => {
  let resolveFirst: ((value: ReturnType<typeof response>) => void) | undefined
  vi.mocked(adminApi.staff)
    .mockImplementationOnce(() => new Promise(resolve => { resolveFirst = resolve }))
    .mockRejectedValueOnce(new Error('Service temporarily unavailable'))
    .mockResolvedValueOnce(response([staff('s2', 'Fresh')]))
  renderPage()
  await waitFor(() => expect(adminApi.staff).toHaveBeenCalledTimes(1))
  fireEvent.change(screen.getByLabelText('Search accounts'), { target: { value: 'failed' } })
  expect((await screen.findByRole('alert')).textContent).toContain('Service temporarily unavailable')
  fireEvent.change(screen.getByLabelText('Search accounts'), { target: { value: 'fresh' } })
  resolveFirst?.(response([staff('s1', 'Stale')]))
  expect(await screen.findByText('Fresh Perera')).toBeTruthy()
  expect(screen.queryByText('Stale Perera')).toBeNull()
  expect(screen.queryByRole('alert')).toBeNull()
  expect(lastQuery()).toContain('q=fresh')
})

test('uses the Account response after deactivation and refreshes pagination from the active filters', async () => {
  let current = account
  vi.mocked(adminApi.staff).mockImplementation(async (_token, query) => {
    const page = new URLSearchParams(query).get('page')
    return page === '1' ? response([staff('s21', 'Second', current)], 1, 21, 2) : response([staff('s1', 'First', current)], 0, 21, 2)
  })
  vi.mocked(adminApi.enabled).mockImplementation(async (_token, _staffId, enabled) => {
    current = { ...current, enabled }
    return current
  })
  renderPage()
  await screen.findByText('First Perera')
  fireEvent.click(screen.getByRole('button', { name: 'Next' }))
  await screen.findByText('Second Perera')
  fireEvent.click(screen.getByRole('button', { name: 'Manage' }))
  fireEvent.click(screen.getByRole('button', { name: 'Deactivate account' }))
  fireEvent.click(screen.getByRole('button', { name: 'Confirm' }))
  await waitFor(() => expect(adminApi.enabled).toHaveBeenCalledWith('token', 's21', false))
  expect(await screen.findByRole('button', { name: 'Activate account' })).toBeTruthy()
  await waitFor(() => expect(lastQuery()).toContain('page=0'))
  expect(screen.getByText('Page 1 of 2')).toBeTruthy()
})

test('does not restore an obsolete selected account when a role mutation finishes after filters change', async () => {
  let resolveRoles: ((value: Account) => void) | undefined
  vi.mocked(adminApi.staff).mockImplementation(async (_token, query) => new URLSearchParams(query).get('q') === 'other'
    ? response([staff('s2', 'Other')])
    : response([staff('s1', 'Asha')]))
  vi.mocked(adminApi.roles).mockImplementation(() => new Promise(resolve => { resolveRoles = resolve }))
  renderPage()
  await screen.findByText('Asha Perera')
  fireEvent.click(screen.getByRole('button', { name: 'Manage' }))
  fireEvent.click(screen.getByRole('button', { name: 'Save roles' }))
  fireEvent.change(screen.getByLabelText('Search accounts'), { target: { value: 'other' } })
  resolveRoles?.({ ...account, roles: ['NURSE'] })
  expect(await screen.findByText('Other Perera')).toBeTruthy()
  expect(screen.queryByText('Manage account')).toBeNull()
  expect(lastQuery()).toContain('q=other')
})
