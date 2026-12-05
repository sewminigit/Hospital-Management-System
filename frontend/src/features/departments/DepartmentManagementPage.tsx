import { useCallback, useEffect, useMemo, useState } from 'react'
import type { FormEvent } from 'react'
import { adminApi, type Department } from '../../api/adminApi'
import { useAuth } from '../../auth/useAuth'
import '../dashboard/dashboard.css'
import './departments.css'

type DepartmentForm = { code: string; name: string; active: boolean }
const blankForm: DepartmentForm = { code: '', name: '', active: true }

export function DepartmentManagementPage() {
  const { accessToken } = useAuth()
  const [departments, setDepartments] = useState<Department[]>([])
  const [form, setForm] = useState<DepartmentForm>(blankForm)
  const [editing, setEditing] = useState<Department | null>(null)
  const [query, setQuery] = useState('')
  const [status, setStatus] = useState<'ALL' | 'ACTIVE' | 'INACTIVE'>('ALL')
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const [statusTarget, setStatusTarget] = useState<Department | null>(null)

  const load = useCallback(async () => {
    if (!accessToken) return
    setLoading(true)
    setError('')
    try { setDepartments(await adminApi.departments(accessToken)) }
    catch (requestError) { setError((requestError as Error).message) }
    finally { setLoading(false) }
  }, [accessToken])

  useEffect(() => {
    const timer = window.setTimeout(() => void load(), 0)
    return () => window.clearTimeout(timer)
  }, [load])

  const filtered = useMemo(() => {
    const term = query.trim().toLowerCase()
    return departments.filter(department => (status === 'ALL' || (status === 'ACTIVE') === department.active) && (!term || department.code.toLowerCase().includes(term) || department.name.toLowerCase().includes(term)))
  }, [departments, query, status])

  function startEdit(department: Department) {
    setEditing(department)
    setForm({ code: department.code, name: department.name, active: department.active })
    setMessage('')
    setError('')
  }

  function cancelEdit() {
    setEditing(null)
    setForm(blankForm)
    setError('')
  }

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (!accessToken) return
    const body = { code: form.code.trim(), name: form.name.trim(), active: editing ? editing.active : form.active }
    if (!body.code || !body.name) { setError('Department code and name are required.'); return }
    setSaving(true)
    setError('')
    try {
      if (editing) await adminApi.updateDepartment(accessToken, editing.id, body)
      else await adminApi.createDepartment(accessToken, body)
      setMessage(editing ? 'Department details updated.' : 'Department created.')
      cancelEdit()
      await load()
    } catch (requestError) { setError((requestError as Error).message) }
    finally { setSaving(false) }
  }

  async function confirmStatusChange() {
    if (!accessToken || !statusTarget) return
    const department = statusTarget
    setSaving(true)
    setError('')
    try {
      await adminApi.updateDepartment(accessToken, department.id, { code: department.code, name: department.name, active: !department.active })
      setMessage(`${department.name} is now ${department.active ? 'inactive' : 'active'}.`)
      setStatusTarget(null)
      await load()
    } catch (requestError) { setError((requestError as Error).message) }
    finally { setSaving(false) }
  }

  return <section className="admin-page department-page">
    <div className="page-heading"><div><p className="eyebrow">Administration</p><h1>Departments</h1><p className="muted">Maintain the active departments available to staff records.</p></div><button className="secondary-button" onClick={() => void load()} disabled={loading}>Refresh</button></div>
    {message && <p className="message" role="status">{message}</p>}
    {error && <p className="message error" role="alert">{error}</p>}
    <div className="department-layout">
      <form className="admin-form department-form" onSubmit={submit} noValidate>
        <h2>{editing ? 'Edit department' : 'Add department'}</h2>
        <label htmlFor="department-code">Department code</label><input id="department-code" required maxLength={20} value={form.code} onChange={event => setForm({ ...form, code: event.target.value })} aria-describedby="department-code-hint" /><small id="department-code-hint">Up to 20 characters.</small>
        <label htmlFor="department-name">Department name</label><input id="department-name" required maxLength={100} value={form.name} onChange={event => setForm({ ...form, name: event.target.value })} />
        {!editing && <label className="checkbox-label"><input type="checkbox" checked={form.active} onChange={event => setForm({ ...form, active: event.target.checked })} /> Active and available for staff</label>}
        <div className="form-actions"><button className="login-submit" disabled={saving}>{saving ? 'Saving…' : editing ? 'Save changes' : 'Create department'}</button>{editing && <button type="button" className="secondary-button" onClick={cancelEdit} disabled={saving}>Cancel</button>}</div>
      </form>
      <div className="department-list" aria-busy={loading}>
        <div className="department-filters"><label htmlFor="department-search">Search departments<input id="department-search" value={query} onChange={event => setQuery(event.target.value)} placeholder="Code or name" /></label><label htmlFor="department-status">Status<select id="department-status" value={status} onChange={event => setStatus(event.target.value as typeof status)}><option value="ALL">All statuses</option><option value="ACTIVE">Active</option><option value="INACTIVE">Inactive</option></select></label></div>
        {loading ? <p className="department-state" role="status">Loading departments…</p> : filtered.length === 0 ? <p className="department-state">{departments.length === 0 ? 'No departments have been created yet.' : 'No departments match the selected filters.'}</p> : <div className="table-wrap"><table><caption className="sr-only">Departments</caption><thead><tr><th scope="col">Code</th><th scope="col">Department</th><th scope="col">Status</th><th scope="col"><span className="sr-only">Actions</span></th></tr></thead><tbody>{filtered.map(department => <tr key={department.id}><td className="department-code">{department.code}</td><td>{department.name}</td><td><span className={department.active ? 'status-pill active' : 'status-pill inactive'}>{department.active ? 'Active' : 'Inactive'}</span></td><td className="department-actions"><button onClick={() => startEdit(department)}>Edit</button><button className="status-button" onClick={() => setStatusTarget(department)}>{department.active ? 'Deactivate' : 'Activate'}</button></td></tr>)}</tbody></table></div>}
      </div>
    </div>
    {statusTarget && <div className="dialog-backdrop"><section className="confirm-dialog" role="alertdialog" aria-modal="true" aria-labelledby="status-dialog-title"><h2 id="status-dialog-title">{statusTarget.active ? 'Deactivate department?' : 'Activate department?'}</h2><p>{statusTarget.active ? `${statusTarget.name} will no longer be selectable for newly created staff records.` : `${statusTarget.name} will be available for new staff records.`}</p><div className="form-actions"><button className="login-submit" onClick={() => void confirmStatusChange()} disabled={saving}>{statusTarget.active ? 'Deactivate' : 'Activate'}</button><button className="secondary-button" onClick={() => setStatusTarget(null)} disabled={saving}>Cancel</button></div></section></div>}
  </section>
}
