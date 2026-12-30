import { useEffect, useMemo, useState } from 'react'
import { api, type Employee, type StaffSchedule } from '../../lib/api'

const DEFAULT_PASSWORD = '12345678'
const DEFAULT_EMPLOYEE_CODE = 'NV-X7K4Q'
const DAY_NAMES = ['Chủ nhật', 'Thứ 2', 'Thứ 3', 'Thứ 4', 'Thứ 5', 'Thứ 6', 'Thứ 7']

export function AdminEmployees() {
  const [employees, setEmployees] = useState<Employee[]>([])
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [deletingId, setDeletingId] = useState<number | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [showCreateForm, setShowCreateForm] = useState(false)
  const [editingEmployee, setEditingEmployee] = useState<Employee | null>(null)
  const [selectedEmployee, setSelectedEmployee] = useState<Employee | null>(null)
  const [success, setSuccess] = useState<string | null>(null)

  const [schedules, setSchedules] = useState<StaffSchedule[]>([])
  const [schedulesLoading, setSchedulesLoading] = useState(false)
  const [scheduleSaving, setScheduleSaving] = useState(false)
  const [newScheduleDay, setNewScheduleDay] = useState(1)
  const [newScheduleStart, setNewScheduleStart] = useState('08:00')
  const [newScheduleEnd, setNewScheduleEnd] = useState('17:00')
  const [scheduleMsg, setScheduleMsg] = useState<string | null>(null)

  const [email, setEmail] = useState('')
  const [fullName, setFullName] = useState('')
  const [phone, setPhone] = useState('')
  const [employeeCode, setEmployeeCode] = useState('')
  const [position, setPosition] = useState('')
  const [password, setPassword] = useState(DEFAULT_PASSWORD)

  const canSubmitCreate = useMemo(
    () => email.trim().length > 0 && fullName.trim().length > 0,
    [email, fullName],
  )

  const canSubmitEdit = useMemo(
    () => editingEmployee != null && email.trim().length > 0 && fullName.trim().length > 0,
    [editingEmployee, email, fullName],
  )

  const loadEmployees = async () => {
    setLoading(true)
    setError(null)
    try {
      const data = await api.admin.employees()
      setEmployees(data)
      setSelectedEmployee((current) => data.find((emp) => emp.id === current?.id) ?? data[0] ?? null)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Không thể tải danh sách nhân viên')
      setEmployees([])
      setSelectedEmployee(null)
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    void loadEmployees()
  }, [])

  const loadSchedules = async (empId: number) => {
    setSchedulesLoading(true)
    try {
      const data = await api.admin.employeeSchedules(empId)
      setSchedules(data)
    } catch {
      setSchedules([])
    } finally {
      setSchedulesLoading(false)
    }
  }

  useEffect(() => {
    if (selectedEmployee) {
      void loadSchedules(selectedEmployee.id)
    } else {
      setSchedules([])
    }
    setScheduleMsg(null)
  }, [selectedEmployee?.id])

  async function addSchedule() {
    if (!selectedEmployee) return
    setScheduleSaving(true)
    setScheduleMsg(null)
    try {
      await api.admin.createEmployeeSchedule(selectedEmployee.id, {
        dayOfWeek: newScheduleDay,
        startTime: newScheduleStart,
        endTime: newScheduleEnd,
      })
      await loadSchedules(selectedEmployee.id)
      setScheduleMsg('Đã phân ca làm việc thành công.')
    } catch (err) {
      setScheduleMsg(err instanceof Error ? err.message : 'Không thể phân ca làm việc')
    } finally {
      setScheduleSaving(false)
    }
  }

  async function removeSchedule(scheduleId: number) {
    if (!selectedEmployee) return
    setScheduleSaving(true)
    setScheduleMsg(null)
    try {
      await api.admin.deleteEmployeeSchedule(selectedEmployee.id, scheduleId)
      await loadSchedules(selectedEmployee.id)
      setScheduleMsg('Đã xóa ca trực.')
    } catch (err) {
      setScheduleMsg(err instanceof Error ? err.message : 'Không thể xóa ca trực')
    } finally {
      setScheduleSaving(false)
    }
  }

  function startCreate() {
    setEditingEmployee(null)
    setEmail('')
    setFullName('')
    setPhone('')
    setEmployeeCode(DEFAULT_EMPLOYEE_CODE)
    setPosition('')
    setPassword(DEFAULT_PASSWORD)
    setShowCreateForm(true)
    setSuccess(null)
    setError(null)
  }

  function startEdit(emp: Employee) {
    setEditingEmployee(emp)
    setEmail(emp.email)
    setFullName(emp.fullName)
    setPhone(emp.phone ?? '')
    setEmployeeCode(emp.employeeCode)
    setPosition(emp.position ?? '')
    setPassword('')
    setShowCreateForm(true)
    setSuccess(null)
    setError(null)
  }

  function closeForm() {
    setShowCreateForm(false)
    setEditingEmployee(null)
    setSuccess(null)
    setError(null)
  }

  async function submit(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault()
    setSaving(true)
    setError(null)
    setSuccess(null)
    try {
      if (editingEmployee) {
        await api.admin.updateEmployee(editingEmployee.id, {
          email,
          password: password.trim() || undefined,
          fullName,
          phone,
          employeeCode,
          position,
        })
        setSuccess('Đã cập nhật thông tin nhân viên.')
      } else {
        const created = await api.admin.createEmployee({
          email,
          password,
          fullName,
          phone,
          employeeCode,
          position,
        })
        setSuccess(`Đã tạo nhân viên. Tài khoản đăng nhập: ${created.email} / ${password}`)
      }
      closeForm()
      await loadEmployees()
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Không thể lưu nhân viên')
    } finally {
      setSaving(false)
    }
  }

  async function deleteEmployee(emp: Employee) {
    if (!window.confirm(`Xóa nhân viên ${emp.fullName}?`)) return
    setDeletingId(emp.id)
    setError(null)
    try {
      await api.admin.deleteEmployee(emp.id)
      setSuccess('Đã xóa nhân viên.')
      await loadEmployees()
      if (selectedEmployee?.id === emp.id) setSelectedEmployee(null)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Không thể xóa nhân viên')
    } finally {
      setDeletingId(null)
    }
  }

  return (
    <div className="page">
      <div className="row-between" style={{ marginBottom: '0.75rem' }}>
        <div>
          <h1 className="page-title" style={{ marginBottom: 0 }}>Quản lý nhân viên</h1>
          <p className="page-desc" style={{ marginTop: '0.35rem' }}>Tạo, xem, sửa và xóa tài khoản staff.</p>
        </div>
        <div style={{ display: 'flex', gap: '0.5rem' }}>
          <button type="button" className="btn btn-ghost" onClick={() => void loadEmployees()}>
            Làm mới
          </button>
          <button type="button" className="btn btn-primary" onClick={showCreateForm ? closeForm : startCreate}>
            {showCreateForm ? 'Đóng form' : 'Thêm nhân viên'}
          </button>
        </div>
      </div>

      {showCreateForm ? (
        <div className="card" style={{ marginBottom: '1rem' }}>
          <h2 style={{ fontSize: '1rem', marginTop: 0 }}>{editingEmployee ? 'Sửa thông tin nhân viên' : 'Thông tin nhân viên'}</h2>
          <form onSubmit={submit}>
            <div className="grid-2">
              <div className="field">
                <label>Họ và tên</label>
                <input value={fullName} onChange={(e) => setFullName(e.target.value)} placeholder="Nguyễn Văn A" required />
              </div>
              <div className="field">
                <label>Email</label>
                <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} placeholder="staff@garagepro.vn" required />
              </div>
            </div>
            <div className="grid-2">
              <div className="field">
                <label>Số điện thoại</label>
                <input value={phone} onChange={(e) => setPhone(e.target.value)} placeholder="0909 000 111" />
              </div>
              <div className="field">
                <label>Chức vụ</label>
                <input value={position} onChange={(e) => setPosition(e.target.value)} placeholder="Kỹ thuật viên" />
              </div>
            </div>
            <div className="grid-2">
              <div className="field">
                <label>Mã nhân viên</label>
                <input value={employeeCode} onChange={(e) => setEmployeeCode(e.target.value)} placeholder={DEFAULT_EMPLOYEE_CODE} required />
              </div>
              <div className="field">
                <label>{editingEmployee ? 'Mật khẩu mới (bỏ trống nếu không đổi)' : 'Mật khẩu mặc định'}</label>
                <input value={password} onChange={(e) => setPassword(e.target.value)} placeholder={DEFAULT_PASSWORD} required={!editingEmployee} />
              </div>
            </div>
            <div className="muted" style={{ marginTop: '-0.25rem', marginBottom: '1rem' }}>
              Mã nhân viên dùng mẫu có sẵn, mật khẩu mặc định là 12345678.
            </div>
            {editingEmployee ? (
              <div className="muted" style={{ marginTop: '-0.25rem', marginBottom: '1rem' }}>
                Nếu không muốn đổi mật khẩu, hãy để trống ô này.
              </div>
            ) : null}
            {error ? <p className="muted">{error}</p> : null}
            {success ? <p className="muted">{success}</p> : null}
            <div className="row-between">
              <span className="muted">Tài khoản có thể cập nhật sau khi tạo.</span>
              <button type="submit" className="btn btn-primary" disabled={saving || (editingEmployee ? !canSubmitEdit : !canSubmitCreate)}>
                {saving ? 'Đang lưu...' : editingEmployee ? 'Lưu thay đổi' : 'Xác nhận tạo nhân viên'}
              </button>
            </div>
          </form>
        </div>
      ) : null}

      <div className="grid-2" style={{ alignItems: 'start' }}>
        <div className="card">
          <h2 style={{ fontSize: '1rem', marginTop: 0 }}>Danh sách nhân viên</h2>
          {loading ? <p className="muted">Đang tải...</p> : null}
          {!loading && employees.length === 0 ? <p className="muted">Chưa có nhân viên nào.</p> : null}
          <div className="stack">
            {employees.map((emp) => (
              <div
                key={emp.id}
                className="card card-muted"
                style={{
                  padding: '0.9rem 1rem',
                  textAlign: 'left',
                  border: selectedEmployee?.id === emp.id ? '1px solid var(--accent)' : '1px solid var(--border)',
                  width: '100%',
                }}
              >
                <div style={{ display: 'flex', justifyContent: 'space-between', gap: '0.75rem', alignItems: 'start' }}>
                  <button
                    type="button"
                    onClick={() => setSelectedEmployee(emp)}
                    style={{
                      background: 'transparent',
                      border: 0,
                      padding: 0,
                      textAlign: 'left',
                      flex: 1,
                      cursor: 'pointer',
                      color: 'inherit',
                    }}
                  >
                    <div style={{ fontWeight: 600 }}>{emp.fullName}</div>
                    <div className="muted" style={{ fontSize: '0.92rem', marginTop: '0.25rem' }}>
                      {emp.employeeCode} · {emp.position ?? 'Chưa có chức vụ'}
                    </div>
                    <div className="muted" style={{ fontSize: '0.92rem', marginTop: '0.25rem' }}>
                      {emp.email}
                    </div>
                  </button>
                  <div style={{ display: 'flex', gap: '0.5rem' }}>
                    <button type="button" className="btn btn-ghost" onClick={() => setSelectedEmployee(emp)}>
                      Xem
                    </button>
                    <button type="button" className="btn btn-ghost" onClick={() => startEdit(emp)}>
                      Sửa
                    </button>
                    <button type="button" className="btn btn-danger" onClick={() => void deleteEmployee(emp)} disabled={deletingId === emp.id}>
                      {deletingId === emp.id ? 'Đang xóa...' : 'Xóa'}
                    </button>
                  </div>
                </div>
              </div>
            ))}
          </div>
        </div>

        <div className="card card-muted">
          <h2 style={{ fontSize: '1rem', marginTop: 0 }}>Xem thông tin nhân viên</h2>
          {selectedEmployee ? (
            <>
              <div className="field">
                <label>Họ và tên</label>
                <input value={selectedEmployee.fullName} readOnly />
              </div>
              <div className="grid-2">
                <div className="field">
                  <label>Email</label>
                  <input value={selectedEmployee.email} readOnly />
                </div>
                <div className="field">
                  <label>Số điện thoại</label>
                  <input value={selectedEmployee.phone ?? ''} readOnly />
                </div>
              </div>
              <div className="grid-2">
                <div className="field">
                  <label>Mã nhân viên</label>
                  <input value={selectedEmployee.employeeCode} readOnly />
                </div>
                <div className="field">
                  <label>Chức vụ</label>
                  <input value={selectedEmployee.position ?? ''} readOnly />
                </div>
              </div>
              <div className="row-between" style={{ marginTop: '1rem' }}>
                <button type="button" className="btn btn-ghost" onClick={() => startEdit(selectedEmployee)}>
                  Chỉnh sửa
                </button>
                <button type="button" className="btn btn-danger" onClick={() => void deleteEmployee(selectedEmployee)} disabled={deletingId === selectedEmployee.id}>
                  {deletingId === selectedEmployee.id ? 'Đang xóa...' : 'Xóa nhân viên'}
                </button>
              </div>
            </>
          ) : (
            <p className="muted">Chọn một nhân viên bên trái để xem chi tiết.</p>
          )}
        </div>
      </div>

      {/* Khung phân ca làm việc dàn ngang toàn chiều rộng */}
      <div className="card" style={{ marginTop: '1.25rem' }}>
        <div className="row-between" style={{ flexWrap: 'wrap', gap: '0.75rem', marginBottom: '1rem' }}>
          <div>
            <h2 style={{ fontSize: '1.05rem', margin: 0, fontWeight: 700, color: 'var(--text)' }}>
              Phân ca làm việc tuần {selectedEmployee ? `— ${selectedEmployee.fullName} (${selectedEmployee.employeeCode})` : ''}
            </h2>
            <p className="muted" style={{ fontSize: '0.88rem', margin: '0.25rem 0 0' }}>
              Gán ca trực Thứ 2 đến Chủ nhật cho nhân sự theo giờ làm việc quy định tại gara.
            </p>
          </div>
          {selectedEmployee && (
            <span
              style={{
                fontSize: '0.85rem',
                color: 'var(--accent)',
                background: 'var(--accent-dim, #f0eaf7)',
                padding: '0.3rem 0.75rem',
                borderRadius: '6px',
                fontWeight: 600,
              }}
            >
              Tổng số: {schedules.length} ca trực
            </span>
          )}
        </div>

        {selectedEmployee ? (
          <>
            {scheduleMsg && (
              <div
                style={{
                  padding: '0.6rem 0.85rem',
                  borderRadius: 'var(--radius-sm)',
                  marginBottom: '1rem',
                  fontSize: '0.88rem',
                  background: scheduleMsg.includes('thành công') ? '#f0fdf4' : '#fef2f2',
                  color: scheduleMsg.includes('thành công') ? '#166534' : '#991b1b',
                  border: scheduleMsg.includes('thành công') ? '1px solid #bbf7d0' : '1px solid #fecaca',
                  fontWeight: 500,
                }}
              >
                {scheduleMsg}
              </div>
            )}

            {/* Thanh nhập phân ca nằm ngang */}
            <div
              style={{
                display: 'flex',
                flexWrap: 'wrap',
                alignItems: 'flex-end',
                gap: '1rem',
                padding: '1rem 1.25rem',
                background: 'var(--bg-subtle)',
                borderRadius: 'var(--radius-sm)',
                border: '1px solid var(--border-subtle)',
                marginBottom: '1.25rem',
              }}
            >
              <div className="field" style={{ margin: 0, minWidth: '160px', flex: 1 }}>
                <label style={{ fontSize: '0.82rem', fontWeight: 600 }}>Thứ / Ngày trong tuần</label>
                <select
                  value={newScheduleDay}
                  onChange={(e) => setNewScheduleDay(Number(e.target.value))}
                  style={{ fontSize: '0.9rem', padding: '0.45rem 0.7rem' }}
                >
                  {DAY_NAMES.map((name, index) => (
                    <option key={name} value={index}>
                      {name}
                    </option>
                  ))}
                </select>
              </div>

              <div className="field" style={{ margin: 0, minWidth: '130px', flex: 1 }}>
                <label style={{ fontSize: '0.82rem', fontWeight: 600 }}>Từ giờ</label>
                <input
                  type="time"
                  value={newScheduleStart}
                  onChange={(e) => setNewScheduleStart(e.target.value)}
                  style={{ fontSize: '0.9rem', padding: '0.45rem 0.7rem' }}
                />
              </div>

              <div className="field" style={{ margin: 0, minWidth: '130px', flex: 1 }}>
                <label style={{ fontSize: '0.82rem', fontWeight: 600 }}>Đến giờ</label>
                <input
                  type="time"
                  value={newScheduleEnd}
                  onChange={(e) => setNewScheduleEnd(e.target.value)}
                  style={{ fontSize: '0.9rem', padding: '0.45rem 0.7rem' }}
                />
              </div>

              <div style={{ margin: 0 }}>
                <button
                  type="button"
                  className="btn btn-primary"
                  style={{
                    fontSize: '0.9rem',
                    padding: '0.52rem 1.25rem',
                    display: 'flex',
                    alignItems: 'center',
                    gap: '0.35rem',
                    whiteSpace: 'nowrap',
                  }}
                  onClick={() => void addSchedule()}
                  disabled={scheduleSaving}
                >
                  {scheduleSaving ? 'Đang lưu...' : '+ Phân ca làm việc'}
                </button>
              </div>
            </div>

            {/* Bảng danh sách ca trực dàn ngang */}
            <div className="table-wrap">
              <table className="data">
                <thead>
                  <tr>
                    <th style={{ width: '22%' }}>Thứ / Ngày</th>
                    <th style={{ width: '45%' }}>Khung giờ ca trực</th>
                    <th style={{ width: '20%' }}>Trạng thái</th>
                    <th style={{ width: '13%', textAlign: 'right' }}>Thao tác</th>
                  </tr>
                </thead>
                <tbody>
                  {schedulesLoading ? (
                    <tr>
                      <td colSpan={4} className="muted" style={{ textAlign: 'center', padding: '1.5rem' }}>
                        Đang tải danh sách ca trực...
                      </td>
                    </tr>
                  ) : schedules.length === 0 ? (
                    <tr>
                      <td colSpan={4} className="muted" style={{ textAlign: 'center', padding: '1.5rem' }}>
                        Chưa có ca làm việc nào được phân công cho nhân viên này.
                      </td>
                    </tr>
                  ) : (
                    schedules.map((s) => (
                      <tr key={s.id}>
                        <td style={{ fontWeight: 600 }}>
                          <span
                            style={{
                              background: 'var(--bg-subtle)',
                              padding: '0.2rem 0.55rem',
                              borderRadius: '4px',
                              border: '1px solid var(--border)',
                            }}
                          >
                            {DAY_NAMES[s.dayOfWeek] ?? `Thứ ${s.dayOfWeek}`}
                          </span>
                        </td>
                        <td>
                          <span
                            style={{
                              fontFamily: 'var(--font-mono)',
                              fontWeight: 600,
                              fontSize: '0.95rem',
                              color: 'var(--accent)',
                            }}
                          >
                            {s.startTime} – {s.endTime}
                          </span>
                        </td>
                        <td>
                          <span
                            style={{
                              display: 'inline-flex',
                              alignItems: 'center',
                              gap: '0.35rem',
                              fontSize: '0.82rem',
                              color: '#166534',
                              background: '#dcfce7',
                              padding: '0.2rem 0.5rem',
                              borderRadius: '4px',
                              fontWeight: 600,
                            }}
                          >
                            ● Đã gán ca
                          </span>
                        </td>
                        <td style={{ textAlign: 'right' }}>
                          <button
                            type="button"
                            className="btn btn-ghost"
                            style={{
                              color: 'var(--danger)',
                              padding: '0.25rem 0.65rem',
                              fontSize: '0.85rem',
                              borderColor: 'var(--danger)',
                            }}
                            onClick={() => void removeSchedule(s.id)}
                            disabled={scheduleSaving}
                          >
                            Xóa ca
                          </button>
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </>
        ) : (
          <div
            style={{
              textAlign: 'center',
              padding: '2.5rem 1rem',
              color: 'var(--text-muted)',
              background: 'var(--bg-subtle)',
              borderRadius: 'var(--radius-sm)',
            }}
          >
            <p style={{ margin: 0, fontSize: '0.95rem' }}>
              👈 Vui lòng chọn một nhân viên ở danh sách bên trên để quản lý và phân ca làm việc tuần.
            </p>
          </div>
        )}
      </div>
    </div>
  )
}
