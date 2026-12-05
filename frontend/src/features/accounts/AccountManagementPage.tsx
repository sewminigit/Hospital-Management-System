import { useCallback, useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { adminApi, type Account, type Staff } from '../../api/adminApi'
import { useAuth } from '../../auth/useAuth'
import '../staff/staff.css'

const roles = ['ADMIN', 'DOCTOR', 'NURSE', 'RECEPTIONIST', 'BILLING_STAFF']
const pageSize = 20

export function AccountManagementPage() {
  const { accessToken } = useAuth()
  const [rows, setRows] = useState<Staff[]>([])
  const [selected, setSelected] = useState<Staff | null>(null)
  const [password, setPassword] = useState('')
  const [chosen, setChosen] = useState<string[]>([])
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const [confirm, setConfirm] = useState<'status' | 'reset' | null>(null)
  const [saving, setSaving] = useState(false)
  const [query, setQuery] = useState('')
  const [role, setRole] = useState('')
  const [accountStatus, setAccountStatus] = useState('')
  const [page, setPage] = useState(0)
  const [pages, setPages] = useState(0)
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(true)
  const [reload, setReload] = useState(0)
  const request = useRef(0)
  const selectedId = useRef<string | null>(null)

  const load = useCallback(async (id = ++request.current) => {
    if (!accessToken) return
    setLoading(true)
    try {
      const params = new URLSearchParams({ size: String(pageSize), page: String(page), sort: 'lastName' })
      if (query.trim()) params.set('q', query.trim())
      if (role) params.set('role', role)
      if (accountStatus) params.set('accountStatus', accountStatus)

      const response = await adminApi.staff(accessToken, params.toString())
      if (id !== request.current) return

      const lastPage = Math.max(response.totalPages - 1, 0)
      if (page > lastPage) {
        setPage(lastPage)
        return
      }

      setRows(response.content)
      setPages(response.totalPages)
      setTotal(response.totalElements)
      setError('')
    } catch (requestError) {
      if (id === request.current) {
        setMessage('')
        setError((requestError as Error).message)
      }
    } finally {
      if (id === request.current) setLoading(false)
    }
  }, [accessToken, accountStatus, page, query, role])

  useEffect(() => {
    const id = ++request.current
    const timer = window.setTimeout(() => void load(id), 300)
    return () => window.clearTimeout(timer)
  }, [load, reload])

  function begin() {
    setMessage('')
    setError('')
  }

  function filters(change: () => void) {
    selectedId.current = null
    change()
    setPage(0)
    setSelected(null)
  }

  function clear() {
    selectedId.current = null
    setQuery('')
    setRole('')
    setAccountStatus('')
    setPage(0)
    setSelected(null)
  }

  function choose(staff: Staff) {
    begin()
    selectedId.current = staff.id
    setSelected(staff)
    setChosen(staff.account?.roles ?? [])
    setPassword('')
    setConfirm(null)
  }

  function toggle(selectedRole: string) {
    setChosen(current => current.includes(selectedRole)
      ? current.filter(roleName => roleName !== selectedRole)
      : [...current, selectedRole])
  }

  function refreshed(id: string, account: Account) {
    request.current++
    if (selectedId.current === id) {
      setSelected(current => current?.id === id ? { ...current, account } : current)
      setChosen(account.roles)
    }
    setPage(0)
    setReload(current => current + 1)
  }

  async function provision(event: FormEvent) {
    event.preventDefault()
    if (!accessToken || !selected || saving) return
    begin()
    if (password.length < 12 || !chosen.length) {
      setError('Set a temporary password of at least 12 characters and at least one role.')
      return
    }

    setSaving(true)
    try {
      const account = await adminApi.provision(accessToken, selected.id, { initialPassword: password, roles: chosen })
      setPassword('')
      refreshed(selected.id, account)
      setMessage('Account provisioned. The user must change the temporary password at first sign-in.')
    } catch (requestError) {
      setError((requestError as Error).message)
    } finally {
      setSaving(false)
    }
  }

  async function rolesSave() {
    if (!accessToken || !selected || !chosen.length || saving) return
    begin()
    setSaving(true)
    try {
      const account = await adminApi.roles(accessToken, selected.id, { roles: chosen })
      refreshed(selected.id, account)
      setMessage('Roles updated. Active sessions were revoked.')
    } catch (requestError) {
      setError((requestError as Error).message)
    } finally {
      setSaving(false)
    }
  }

  async function confirmAction() {
    if (!accessToken || !selected || !confirm || saving) return
    begin()
    const action = confirm
    const id = selected.id
    setSaving(true)
    try {
      const account = action === 'status'
        ? await adminApi.enabled(accessToken, id, !selected.account?.enabled)
        : await adminApi.resetPassword(accessToken, id, password)
      setPassword('')
      setConfirm(null)
      refreshed(id, account)
      setMessage(action === 'status'
        ? 'Account status updated.'
        : 'Password reset; the user must change it at sign-in.')
    } catch (requestError) {
      setError((requestError as Error).message)
    } finally {
      setSaving(false)
    }
  }

  return <section className="admin-page">
    <p className="eyebrow">Administration</p>
    <h1>User accounts</h1>
    {message && <p className="message" role="status">{message}</p>}
    {error && <p className="message error" role="alert">{error}</p>}
    <div className="staff-filters">
      <label>Search accounts
        <input value={query} onChange={event => filters(() => setQuery(event.target.value))} placeholder="Staff ID, name, or email" />
      </label>
      <label>Role
        <select value={role} onChange={event => filters(() => setRole(event.target.value))}>
          <option value="">All roles</option>
          {roles.map(roleName => <option key={roleName}>{roleName}</option>)}
        </select>
      </label>
      <label>Account status
        <select value={accountStatus} onChange={event => filters(() => setAccountStatus(event.target.value))}>
          <option value="">All accounts</option>
          <option value="ACTIVE">Active</option>
          <option value="DISABLED">Disabled</option>
          <option value="NOT_PROVISIONED">Not provisioned</option>
        </select>
      </label>
      <button type="button" className="secondary-button" onClick={clear}>Clear filters</button>
    </div>
    <div className="admin-split">
      <div>
        {loading ? <p role="status">Loading accounts…</p> : <div className="table-wrap">
          <table>
            <thead><tr><th>Staff member</th><th>Account</th><th /></tr></thead>
            <tbody>{rows.length ? rows.map(staff => <tr key={staff.id}>
              <td>{staff.firstName} {staff.lastName}<small>{staff.email}</small></td>
              <td>{staff.account ? <>
                <span>{staff.account.enabled ? 'Active' : 'Disabled'}</span>
                <small>{staff.account.roles.join(', ')}</small>
                {staff.account.mustChangePassword && <small>Temporary password pending</small>}
              </> : 'Not provisioned'}</td>
              <td><button disabled={saving} onClick={() => choose(staff)}>{staff.account ? 'Manage' : 'Provision'}</button></td>
            </tr>) : <tr><td colSpan={3}>No staff records available.</td></tr>}</tbody>
          </table>
        </div>}
        {pages > 1 && <div className="list-pagination">
          <span>{total} results</span>
          <button disabled={page === 0 || loading} onClick={() => setPage(current => Math.max(0, current - 1))}>Previous</button>
          <span>Page {page + 1} of {pages}</span>
          <button disabled={page + 1 >= pages || loading} onClick={() => setPage(current => current + 1)}>Next</button>
        </div>}
      </div>
      {selected && <form className="admin-form" onSubmit={selected.account ? event => { event.preventDefault(); void rolesSave() } : provision}>
        <h2>{selected.account ? 'Manage account' : 'Provision account'}</h2>
        <p>{selected.firstName} {selected.lastName}</p>
        {roles.map(roleName => <label className="checkbox-label" key={roleName}>
          <input type="checkbox" disabled={saving} checked={chosen.includes(roleName)} onChange={() => toggle(roleName)} />
          {roleName.replace('_', ' ')}
        </label>)}
        {!selected.account && <>
          <label>Temporary password
            <input type="password" disabled={saving} value={password} onChange={event => setPassword(event.target.value)} autoComplete="new-password" />
          </label>
          <button className="login-submit" disabled={saving}>Provision account</button>
        </>}
        {selected.account && <>
          <button type="button" className="login-submit" disabled={saving} onClick={() => void rolesSave()}>Save roles</button>
          <button type="button" disabled={saving} onClick={() => setConfirm('status')}>{selected.account.enabled ? 'Deactivate' : 'Activate'} account</button>
          <label>New temporary password
            <input type="password" disabled={saving} value={password} onChange={event => setPassword(event.target.value)} autoComplete="new-password" />
          </label>
          <button type="button" disabled={saving} onClick={() => {
            begin()
            if (password.length < 12) setError('Use at least 12 characters.')
            else setConfirm('reset')
          }}>Reset password</button>
        </>}
      </form>}
    </div>
    {confirm && selected && <div className="dialog-backdrop">
      <section className="confirm-dialog" role="alertdialog" aria-modal="true">
        <h2>Confirm {confirm === 'status' ? 'account status change' : 'password reset'}</h2>
        <p>{confirm === 'status' ? 'This will revoke active sessions.' : 'This will require a password change at next sign-in.'}</p>
        <button className="login-submit" disabled={saving} onClick={() => void confirmAction()}>Confirm</button>
        <button disabled={saving} onClick={() => setConfirm(null)}>Cancel</button>
      </section>
    </div>}
  </section>
}
