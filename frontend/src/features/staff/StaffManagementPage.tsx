import { useCallback, useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { adminApi, type Department, type Staff } from '../../api/adminApi'
import { useAuth } from '../../auth/useAuth'
import '../dashboard/dashboard.css'
import './staff.css'

const blank = {
  staffId: '', firstName: '', lastName: '', email: '', phoneNumber: '',
  departmentId: '', designation: '', employmentStatus: 'ACTIVE', joiningDate: '',
}
const pageSize = 20

export function StaffManagementPage() {
  const { accessToken } = useAuth()
  const [departments, setDepartments] = useState<Department[]>([])
  const [rows, setRows] = useState<Staff[]>([])
  const [query, setQuery] = useState('')
  const [departmentId, setDepartmentId] = useState('')
  const [status, setStatus] = useState('')
  const [page, setPage] = useState(0)
  const [total, setTotal] = useState(0)
  const [pages, setPages] = useState(0)
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [form, setForm] = useState(blank)
  const [editing, setEditing] = useState<Staff | null>(null)
  const [message, setMessage] = useState('')
  const [reload, setReload] = useState(0)
  const request = useRef(0)

  const load = useCallback(async (id = ++request.current) => {
    if (!accessToken) return
    setLoading(true)
    try {
      const params = new URLSearchParams({ size: String(pageSize), page: String(page), sort: 'lastName' })
      if (query.trim()) params.set('q', query.trim())
      if (departmentId) params.set('departmentId', departmentId)
      if (status) params.set('status', status)

      const [departmentList, response] = await Promise.all([
        adminApi.departments(accessToken),
        adminApi.staff(accessToken, params.toString()),
      ])
      if (id !== request.current) return

      setDepartments(departmentList)
      const lastPage = Math.max(response.totalPages - 1, 0)
      if (page > lastPage) {
        setPage(lastPage)
        return
      }

      setRows(response.content)
      setTotal(response.totalElements)
      setPages(response.totalPages)
      setError('')
    } catch (requestError) {
      if (id === request.current) setError((requestError as Error).message)
    } finally {
      if (id === request.current) setLoading(false)
    }
  }, [accessToken, departmentId, page, query, status])

  useEffect(() => {
    const id = ++request.current
    const timer = window.setTimeout(() => void load(id), 300)
    return () => window.clearTimeout(timer)
  }, [load, reload])

  function filters(change: () => void) {
    change()
    setPage(0)
    setEditing(null)
  }

  function clear() {
    setQuery('')
    setDepartmentId('')
    setStatus('')
    setPage(0)
    setEditing(null)
  }

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (!accessToken || saving) return
    request.current++
    setSaving(true)
    setError('')
    try {
      if (editing) await adminApi.updateStaff(accessToken, editing.id, { ...form })
      else await adminApi.createStaff(accessToken, { ...form })
      setMessage(editing ? 'Staff profile updated.' : 'Staff member created.')
      setEditing(null)
      setForm(blank)
      setPage(0)
      setReload(current => current + 1)
    } catch (requestError) {
      setError((requestError as Error).message)
    } finally {
      setSaving(false)
    }
  }

  function edit(staff: Staff) {
    setMessage('')
    setError('')
    setEditing(staff)
    setForm({
      staffId: staff.staffId,
      firstName: staff.firstName,
      lastName: staff.lastName,
      email: staff.email,
      phoneNumber: staff.phoneNumber,
      departmentId: staff.department.id,
      designation: staff.designation,
      employmentStatus: staff.employmentStatus,
      joiningDate: staff.joiningDate,
    })
  }

  return <section className="admin-page">
    <p className="eyebrow">Administration</p>
    <h1>Staff management</h1>
    {message && <p className="message" role="status">{message}</p>}
    {error && <p className="message error" role="alert">{error}</p>}
    <div className="admin-split">
      <form onSubmit={submit} className="admin-form">
        <h2>{editing ? 'Edit staff' : 'Add staff'}</h2>
        {(['staffId', 'firstName', 'lastName', 'email', 'phoneNumber', 'designation', 'joiningDate'] as const).map(field => <label key={field}>
          {field.replace(/([A-Z])/g, ' $1')}
          <input
            required
            disabled={saving}
            type={field === 'email' ? 'email' : field === 'joiningDate' ? 'date' : 'text'}
            value={form[field]}
            onChange={event => setForm({ ...form, [field]: event.target.value })}
          />
        </label>)}
        <label>Department
          <select required disabled={saving} value={form.departmentId} onChange={event => setForm({ ...form, departmentId: event.target.value })}>
            <option value="">Select department</option>
            {departments.filter(department => department.active).map(department => <option value={department.id} key={department.id}>{department.name}</option>)}
          </select>
        </label>
        <label>Employment status
          <select disabled={saving} value={form.employmentStatus} onChange={event => setForm({ ...form, employmentStatus: event.target.value })}>
            <option>ACTIVE</option><option>ON_LEAVE</option><option>INACTIVE</option>
          </select>
        </label>
        <button className="login-submit" disabled={saving}>{editing ? 'Save changes' : 'Create staff'}</button>
      </form>
      <div>
        <div className="staff-filters">
          <label>Search staff<input value={query} onChange={event => filters(() => setQuery(event.target.value))} placeholder="Staff ID, name, or email" /></label>
          <label>Department
            <select value={departmentId} onChange={event => filters(() => setDepartmentId(event.target.value))}>
              <option value="">All departments</option>
              {departments.map(department => <option value={department.id} key={department.id}>{department.name}</option>)}
            </select>
          </label>
          <label>Employment status
            <select value={status} onChange={event => filters(() => setStatus(event.target.value))}>
              <option value="">All statuses</option><option value="ACTIVE">Active</option><option value="INACTIVE">Inactive</option><option value="ON_LEAVE">On leave</option>
            </select>
          </label>
          <button type="button" className="secondary-button" onClick={clear}>Clear filters</button>
        </div>
        {loading ? <p role="status">Loading staff…</p> : <div className="table-wrap">
          <table>
            <thead><tr><th>Staff ID</th><th>Name</th><th>Department</th><th>Status</th><th>Account</th><th /></tr></thead>
            <tbody>{rows.length === 0 ? <tr><td colSpan={6}>No staff found.</td></tr> : rows.map(staff => <tr key={staff.id}>
              <td>{staff.staffId}</td>
              <td>{staff.firstName} {staff.lastName}<small>{staff.email}</small></td>
              <td>{staff.department.name}</td><td>{staff.employmentStatus}</td>
              <td>{staff.account ? staff.account.enabled ? 'Active' : 'Disabled' : 'Not provisioned'}</td>
              <td><button onClick={() => edit(staff)}>Edit</button></td>
            </tr>)}</tbody>
          </table>
        </div>}
        {pages > 1 && <div className="list-pagination">
          <span>{total} results</span>
          <button disabled={page === 0 || loading} onClick={() => setPage(current => Math.max(0, current - 1))}>Previous</button>
          <span>Page {page + 1} of {pages}</span>
          <button disabled={page + 1 >= pages || loading} onClick={() => setPage(current => current + 1)}>Next</button>
        </div>}
      </div>
    </div>
  </section>
}
