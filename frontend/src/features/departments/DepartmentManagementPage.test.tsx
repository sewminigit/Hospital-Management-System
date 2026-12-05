import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { afterEach, expect, test, vi } from 'vitest'
import { adminApi } from '../../api/adminApi'
import { AuthContext } from '../../auth/auth-state'
import { DepartmentManagementPage } from './DepartmentManagementPage'

vi.mock('../../api/adminApi', () => ({ adminApi: { departments: vi.fn(), createDepartment: vi.fn(), updateDepartment: vi.fn() } }))

const active = { id: 'd1', code: 'CARD', name: 'Cardiology', active: true }
const inactive = { id: 'd2', code: 'LAB', name: 'Laboratory', active: false }
const session = { user: { id: 'admin', email: 'admin@synthetic.test', roles: ['ADMIN'], mustChangePassword: false }, accessToken: 'access-token', loading: false, login: async () => undefined, logout: async () => undefined, completePasswordChange: async () => undefined }

function renderPage() { return render(<AuthContext.Provider value={session}><DepartmentManagementPage /></AuthContext.Provider>) }

afterEach(() => vi.resetAllMocks())

test('loads departments, filters them, and creates a department', async () => {
  vi.mocked(adminApi.departments).mockResolvedValue([active, inactive])
  vi.mocked(adminApi.createDepartment).mockResolvedValue({})
  renderPage()

  await screen.findByText('Cardiology')
  fireEvent.change(screen.getByLabelText('Search departments'), { target: { value: 'lab' } })
  expect(screen.queryByText('Cardiology')).toBeNull()
  expect(screen.getByText('Laboratory')).toBeTruthy()
  fireEvent.change(screen.getByLabelText('Department code'), { target: { value: 'IMG' } })
  fireEvent.change(screen.getByLabelText('Department name'), { target: { value: 'Imaging' } })
  fireEvent.click(screen.getByRole('button', { name: 'Create department' }))
  await waitFor(() => expect(adminApi.createDepartment).toHaveBeenCalledWith('access-token', { code: 'IMG', name: 'Imaging', active: true }))
  expect(await screen.findByText('Department created.')).toBeTruthy()
})

test('requires confirmation before changing a department status', async () => {
  vi.mocked(adminApi.departments).mockResolvedValue([active])
  vi.mocked(adminApi.updateDepartment).mockResolvedValue({})
  renderPage()

  await screen.findByText('Cardiology')
  fireEvent.click(screen.getByRole('button', { name: 'Deactivate' }))
  expect(screen.getByRole('alertdialog')).toBeTruthy()
  expect(adminApi.updateDepartment).not.toHaveBeenCalled()
  fireEvent.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Deactivate' }))
  await waitFor(() => expect(adminApi.updateDepartment).toHaveBeenCalledWith('access-token', 'd1', { code: 'CARD', name: 'Cardiology', active: false }))
})
