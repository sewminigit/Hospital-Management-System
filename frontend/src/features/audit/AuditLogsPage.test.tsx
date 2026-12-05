import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, expect, test, vi } from 'vitest'
import { adminApi, type AuditEvent, type Page } from '../../api/adminApi'
import { AuthContext } from '../../auth/auth-state'
import { AuditLogsPage } from './AuditLogsPage'

vi.mock('../../api/adminApi', () => ({ adminApi: { audit: vi.fn() } }))

const session = { user: { id: 'admin', email: 'admin@synthetic.test', roles: ['ADMIN'], mustChangePassword: false }, accessToken: 'access-token', loading: false, login: async () => undefined, logout: async () => undefined, completePasswordChange: async () => undefined }
const event = { id: 'event-1', eventType: 'ACCOUNT_DEACTIVATED', outcome: 'SUCCESS', details: 'staff=EMP-100', createdAt: '2026-11-27T06:30:00Z', actor: { id: 'admin', email: 'admin@synthetic.test' }, target: { id: 'doctor', email: 'doctor@synthetic.test' } }
const page = <T,>(content: T[], number = 0, total = content.length, totalPages = 1) => ({ content, page: number, size: 20, totalElements: total, totalPages })

function renderPage() { return render(<AuthContext.Provider value={session}><AuditLogsPage /></AuthContext.Provider>) }
afterEach(() => { cleanup(); vi.resetAllMocks() })

test('loads real audit events and requests the next available page', async () => {
  vi.mocked(adminApi.audit).mockResolvedValueOnce(page([event], 0, 21, 2)).mockResolvedValueOnce(page([{ ...event, id: 'event-2', eventType: 'ROLES_ASSIGNED' }], 1, 21, 2))
  renderPage()
  expect(await screen.findByText('ACCOUNT_DEACTIVATED')).toBeTruthy()
  expect(screen.getByText('staff=EMP-100')).toBeTruthy()
  expect(screen.getByText('admin@synthetic.test')).toBeTruthy()
  expect(screen.getByText('doctor@synthetic.test')).toBeTruthy()
  expect(screen.getByText('Showing 1–20 of 21')).toBeTruthy()
  fireEvent.click(screen.getByRole('button', { name: 'Next' }))
  await waitFor(() => expect(adminApi.audit).toHaveBeenLastCalledWith('access-token', 1, 20, {}))
  expect(await screen.findByText('ROLES_ASSIGNED')).toBeTruthy()
})

test('respects pagination boundaries and resets to the first page when filters change', async () => {
  vi.mocked(adminApi.audit).mockResolvedValue(page([event], 0, 40, 2))
  renderPage()
  await screen.findByText('ACCOUNT_DEACTIVATED')
  expect((screen.getByRole('button', { name: 'Previous' }) as HTMLButtonElement).disabled).toBe(true)
  fireEvent.click(screen.getByRole('button', { name: 'Next' }))
  await waitFor(() => expect(adminApi.audit).toHaveBeenLastCalledWith('access-token', 1, 20, {}))
  fireEvent.change(screen.getByLabelText('Outcome'), { target: { value: 'SUCCESS' } })
  await waitFor(() => expect(adminApi.audit).toHaveBeenLastCalledWith('access-token', 0, 20, { outcome: 'SUCCESS' }))
})

test('recovers an out-of-range audit page once when the result set becomes empty', async () => {
  vi.mocked(adminApi.audit)
    .mockResolvedValueOnce(page([event], 0, 40, 2))
    .mockResolvedValueOnce(page([], 1, 0, 0))
    .mockResolvedValueOnce(page([], 0, 0, 0))
  renderPage()
  await screen.findByText('ACCOUNT_DEACTIVATED')
  fireEvent.click(screen.getByRole('button', { name: 'Next' }))
  expect(await screen.findByText('No audit events are available.')).toBeTruthy()
  await waitFor(() => expect(adminApi.audit).toHaveBeenLastCalledWith('access-token', 0, 20, {}))
  expect(adminApi.audit).toHaveBeenCalledTimes(3)
})

test('ignores a stale audit response after filters change', async () => {
  let resolveStale: ((value: Page<AuditEvent>) => void) | undefined
  vi.mocked(adminApi.audit)
    .mockImplementationOnce(() => new Promise<Page<AuditEvent>>(resolve => { resolveStale = resolve }))
    .mockResolvedValueOnce(page([{ ...event, id: 'event-2', eventType: 'ROLES_ASSIGNED' }]))
  renderPage()
  await waitFor(() => expect(adminApi.audit).toHaveBeenCalledTimes(1))
  fireEvent.change(screen.getByLabelText('Outcome'), { target: { value: 'SUCCESS' } })
  expect(await screen.findByText('ROLES_ASSIGNED')).toBeTruthy()
  resolveStale?.(page([event]))
  expect(screen.queryByText('ACCOUNT_DEACTIVATED')).toBeNull()
})

test('sends event, outcome, and date filters to the audit API', async () => {
  vi.mocked(adminApi.audit).mockResolvedValue(page([]))
  renderPage()
  await screen.findByText('No audit events are available.')
  fireEvent.change(screen.getByLabelText('Event type'), { target: { value: 'PASSWORD_RESET' } })
  fireEvent.change(screen.getByLabelText('Outcome'), { target: { value: 'FAILURE' } })
  fireEvent.change(screen.getByLabelText('From'), { target: { value: '2026-01-01' } })
  fireEvent.change(screen.getByLabelText('To'), { target: { value: '2026-01-31' } })
  await waitFor(() => expect(adminApi.audit).toHaveBeenLastCalledWith('access-token', 0, 20, { eventType: 'PASSWORD_RESET', outcome: 'FAILURE', from: '2026-01-01T00:00:00.000Z', to: '2026-01-31T23:59:59.999Z' }))
})

test('shows empty and error states without rendering mock audit rows', async () => {
  vi.mocked(adminApi.audit).mockResolvedValueOnce(page([]))
  const view = renderPage()
  expect(await screen.findByText('No audit events are available.')).toBeTruthy()
  view.unmount()
  vi.mocked(adminApi.audit).mockRejectedValueOnce(new Error('Audit service is unavailable.'))
  renderPage()
  expect((await screen.findByRole('alert')).textContent).toContain('Audit service is unavailable.')
})

test('redacts sensitive event details before display', async () => {
  vi.mocked(adminApi.audit).mockResolvedValue(page([{ ...event, details: 'token=not-for-display' }]))
  renderPage()
  expect(await screen.findByText('Sensitive details redacted.')).toBeTruthy()
  expect(screen.queryByText('token=not-for-display')).toBeNull()
})
