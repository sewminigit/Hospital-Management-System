import { useCallback, useEffect, useRef, useState } from 'react'
import { adminApi, type AuditEvent, type AuditFilters, type Page } from '../../api/adminApi'
import { useAuth } from '../../auth/useAuth'
import '../dashboard/dashboard.css'
import '../staff/staff.css'
import './audit.css'

const pageSize = 20

function safeDetails(details: string | null) {
  return !details
    ? '—'
    : /password|token|secret|authorization|cookie/i.test(details)
      ? 'Sensitive details redacted.'
      : details
}

function timestamp(value: string) {
  return new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'medium' }).format(new Date(value))
}

export function AuditLogsPage() {
  const { accessToken } = useAuth()
  const [result, setResult] = useState<Page<AuditEvent> | null>(null)
  const [page, setPage] = useState(0)
  const [filters, setFilters] = useState<AuditFilters>({})
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const request = useRef(0)

  const load = useCallback(async () => {
    if (!accessToken) return
    const id = ++request.current
    setLoading(true)
    setError('')
    try {
      const response = await adminApi.audit(accessToken, page, pageSize, filters)
      if (id !== request.current) return

      setResult(response)
      if (page > 0 && page >= Math.max(response.totalPages, 1)) {
        setPage(Math.max(response.totalPages - 1, 0))
      }
    } catch (requestError) {
      if (id === request.current) setError((requestError as Error).message)
    } finally {
      if (id === request.current) setLoading(false)
    }
  }, [accessToken, filters, page])

  useEffect(() => {
    const timer = window.setTimeout(() => void load(), 0)
    return () => window.clearTimeout(timer)
  }, [load])

  const events = result?.content ?? []
  const currentPage = result?.page ?? page
  const first = result?.totalElements ? currentPage * pageSize + 1 : 0
  const last = result ? Math.min((currentPage + 1) * pageSize, result.totalElements) : 0

  function updateFilter(name: keyof AuditFilters, value: string) {
    setPage(0)
    setFilters(current => ({ ...current, [name]: value || undefined }))
  }

  function dateFilter(name: 'from' | 'to', value: string) {
    const timestampValue = value
      ? new Date(`${value}T${name === 'from' ? '00:00:00.000' : '23:59:59.999'}Z`).toISOString()
      : ''
    updateFilter(name, timestampValue)
  }

  return <section className="admin-page audit-page">
    <div className="page-heading">
      <div>
        <p className="eyebrow">Administration</p>
        <h1>Security audit logs</h1>
        <p className="muted">Review security-sensitive account and access activity.</p>
      </div>
      <button className="secondary-button" onClick={() => void load()} disabled={loading}>Refresh</button>
    </div>
    {error && <p className="message error" role="alert">{error}</p>}
    <div className="audit-filters">
      <label htmlFor="audit-event-type">Event type
        <select id="audit-event-type" value={filters.eventType ?? ''} onChange={event => updateFilter('eventType', event.target.value)}>
          <option value="">All events</option>
          <option value="LOGIN">Login</option>
          <option value="LOGOUT">Logout</option>
          <option value="PASSWORD_RESET">Password reset</option>
          <option value="PASSWORD_CHANGE">Password change</option>
          <option value="ACCOUNT_ACTIVATED">Account activated</option>
          <option value="ACCOUNT_DEACTIVATED">Account deactivated</option>
          <option value="ROLES_ASSIGNED">Roles assigned</option>
          <option value="ACCOUNT_PROVISIONED">Account provisioned</option>
        </select>
      </label>
      <label htmlFor="audit-outcome">Outcome
        <select id="audit-outcome" value={filters.outcome ?? ''} onChange={event => updateFilter('outcome', event.target.value)}>
          <option value="">All outcomes</option>
          <option value="SUCCESS">Success</option>
          <option value="FAILURE">Failure</option>
        </select>
      </label>
      <label htmlFor="audit-from">From
        <input id="audit-from" type="date" onChange={event => dateFilter('from', event.target.value)} />
      </label>
      <label htmlFor="audit-to">To
        <input id="audit-to" type="date" onChange={event => dateFilter('to', event.target.value)} />
      </label>
    </div>
    <div className="table-wrap" aria-busy={loading}>
      {loading ? <p className="audit-state" role="status">Loading audit events…</p>
        : events.length === 0 ? <p className="audit-state">No audit events are available.</p>
          : <table>
            <caption className="sr-only">Security audit events</caption>
            <thead><tr><th scope="col">Timestamp</th><th scope="col">Actor</th><th scope="col">Target</th><th scope="col">Event</th><th scope="col">Outcome</th><th scope="col">Details</th></tr></thead>
            <tbody>{events.map(event => <tr key={event.id}>
              <td>{timestamp(event.createdAt)}</td>
              <td>{event.actor?.email ?? <span className="muted">Not recorded</span>}</td>
              <td>{event.target?.email ?? <span className="muted">Not recorded</span>}</td>
              <td>{event.eventType}</td>
              <td><span className={`audit-outcome ${event.outcome.toLowerCase()}`}>{event.outcome}</span></td>
              <td>{safeDetails(event.details)}</td>
            </tr>)}</tbody>
          </table>}
    </div>
    {result && result.totalPages > 1 && <div className="audit-pagination">
      <span>Showing {first}–{last} of {result.totalElements}</span>
      <div>
        <button className="secondary-button" disabled={loading || currentPage === 0} onClick={() => setPage(current => Math.max(0, current - 1))}>Previous</button>
        <span>Page {currentPage + 1} of {result.totalPages}</span>
        <button className="secondary-button" disabled={loading || currentPage + 1 >= result.totalPages} onClick={() => setPage(current => current + 1)}>Next</button>
      </div>
    </div>}
  </section>
}
