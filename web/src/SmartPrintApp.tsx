import { useEffect, useMemo, useRef, useState } from 'react'
import { Activity, AlertTriangle, Archive, BarChart3, Bell, CheckCircle2, ChevronRight, CirclePause, CirclePlay, Clock3, Download, LayoutDashboard, Mail, MonitorCog, Plus, Printer, RefreshCw, Search, Settings, ShieldCheck, Trash2, Upload, UserPlus, UserRound, X } from 'lucide-react'
import { Area, AreaChart, Bar, BarChart, Cell, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { createSeedState, loadState, saveState, PrintManager, type OfficeUser, type PrintJob, type Printer as PrinterType, type SmartPrintState, type UserRole } from './storage'
import './smartprint.css'
import './professional.css'

type Page = 'command' | 'submit' | 'queue' | 'history' | 'users' | 'hardware' | 'reports' | 'printers' | 'settings'

const navItems: { id: Page; label: string; icon: typeof LayoutDashboard }[] = [
  { id: 'command', label: 'Command Center', icon: LayoutDashboard },
  { id: 'submit', label: 'Submit Print Job', icon: Upload },
  { id: 'queue', label: 'FIFO Queue', icon: Activity },
  { id: 'history', label: 'Print History', icon: Archive },
  { id: 'users', label: 'User Management', icon: UserRound },
  { id: 'hardware', label: 'ESP32 Hardware', icon: MonitorCog },
  { id: 'reports', label: 'Reports', icon: BarChart3 },
  { id: 'printers', label: 'Printers', icon: Printer },
]

function formatTime(value?: string) {
  if (!value) return '—'
  return new Intl.DateTimeFormat('en', { month: 'short', day: '2-digit', hour: '2-digit', minute: '2-digit' }).format(new Date(value))
}

export default function SmartPrintApp() {
  const [state, setState] = useState<SmartPrintState>(() => loadState())
  const [page, setPage] = useState<Page>('command')
  const [toast, setToast] = useState('')
  const [hardwareAlert, setHardwareAlert] = useState(false)
  const processingRef = useRef(false)

  useEffect(() => saveState(state), [state])
  useEffect(() => {
    if (!toast) return
    const timer = window.setTimeout(() => setToast(''), 3000)
    return () => window.clearTimeout(timer)
  }, [toast])

  const addHardwareEvent = (draft: SmartPrintState, event: string, detail: string, direction: 'TX' | 'SYSTEM' = 'TX') => {
    draft.hardwareEvents = [{ id: Date.now(), time: new Date().toISOString(), direction, event, detail }, ...draft.hardwareEvents].slice(0, 100)
  }

  const submitJob = (job: Omit<PrintJob, 'id' | 'status' | 'submittedAt' | 'printerName'>) => {
    setState(current => {
      const printer = current.printers.find(p => p.id === job.printerId)
      const maxNumber = current.jobs.reduce((max, item) => Math.max(max, Number(item.id.replace('JOB-', '')) || 100), 100)
      const next: PrintJob = { ...job, id: `JOB-${maxNumber + 1}`, printerName: printer?.name || 'Unknown Printer', status: 'PENDING', submittedAt: new Date().toISOString() }
      const draft = { ...current, jobs: [...current.jobs, next] }
      addHardwareEvent(draft, 'JOB_ENQUEUED', `${next.id} added to FIFO queue`)
      return draft
    })
    setToast('Print job submitted successfully')
    setPage('queue')
  }

  const processNext = () => {
    if (processingRef.current || state.paused) return
    const queue = new PrintManager(state).getQueue()
    const next = queue.peek()
    if (!next) { setToast('The FIFO queue is empty'); return }
    processingRef.current = true

    setState(current => {
      const draft = { ...current, printers: current.printers.map(p => p.id === next.printerId ? { ...p, status: 'BUSY' as const } : p), jobs: current.jobs.map(j => j.id === next.id ? { ...j, status: 'PRINTING' as const, startedAt: new Date().toISOString() } : j) }
      addHardwareEvent(draft, 'JOB_START', `${next.id} — ${next.documentName}`)
      return draft
    })

    window.setTimeout(() => {
      setState(current => {
        const failed = current.printers.find(p => p.id === next.printerId)?.status === 'UNAVAILABLE'
        const draft = {
          ...current,
          jobs: current.jobs.map(j => j.id === next.id ? { ...j, status: failed ? 'FAILED' as const : 'COMPLETED' as const, completedAt: new Date().toISOString() } : j),
          printers: current.printers.map(p => p.id === next.printerId ? { ...p, status: failed ? 'UNAVAILABLE' as const : 'READY' as const } : p),
        }
        addHardwareEvent(draft, failed ? 'JOB_FAILED' : 'JOB_COMPLETED', `${next.id} ${failed ? 'failed' : 'completed successfully'}`)
        return draft
      })
      if (state.printers.find(p => p.id === next.printerId)?.status === 'UNAVAILABLE') setHardwareAlert(true)
      processingRef.current = false
    }, 2200)
  }

  const cancelJob = (id: string) => {
    setState(current => {
      const draft = { ...current, jobs: current.jobs.map(j => j.id === id && j.status === 'PENDING' ? { ...j, status: 'CANCELLED' as const, completedAt: new Date().toISOString() } : j) }
      addHardwareEvent(draft, 'JOB_CANCELLED', `${id} cancelled by operator`)
      return draft
    })
  }

  const togglePause = () => {
    setState(current => {
      const paused = !current.paused
      const draft = { ...current, paused }
      addHardwareEvent(draft, paused ? 'QUEUE_PAUSED' : 'QUEUE_RESUMED', paused ? 'FIFO processing paused' : 'FIFO processing resumed')
      return draft
    })
  }

  const resetData = () => {
    if (!window.confirm('Reset all SmartPrint demo data? This cannot be undone.')) return
    localStorage.removeItem('smartprint-state-v1')
    setState(createSeedState())
    setPage('command')
    setToast('Demo data reset')
  }

  const queue = useMemo(() => new PrintManager(state).getQueue().snapshot(), [state])
  const printing = state.jobs.find(j => j.status === 'PRINTING')

  return (
    <div className="smart-shell">
      <aside className="sidebar">
        <div className="brand"><div className="brand-mark"><Printer size={20} /></div><div><strong>SMARTPRINT</strong><span>Office Queue Manager</span></div></div>
        <nav>
          <p className="nav-label">OPERATIONS</p>
          {navItems.slice(0, 6).map(item => {
            const Icon = item.icon
            return <button key={item.id} className={`nav-item ${page === item.id ? 'active' : ''}`} aria-label={item.label} title={item.label} onClick={() => setPage(item.id)}><Icon size={18} /><span>{item.label}</span>{item.id === 'queue' && <b>{queue.length}</b>}</button>
          })}
          <p className="nav-label infra">INFRASTRUCTURE</p>
          {navItems.slice(6).map(item => {
            const Icon = item.icon
            return <button key={item.id} className={`nav-item ${page === item.id ? 'active' : ''}`} aria-label={item.label} title={item.label} onClick={() => setPage(item.id)}><Icon size={18} /><span>{item.label}</span></button>
          })}
          <button className={`nav-item ${page === 'settings' ? 'active' : ''}`} aria-label="Settings" title="Settings" onClick={() => setPage('settings')}><Settings size={18} /><span>Settings</span></button>
        </nav>
        <div className="sidebar-foot"><div className="health"><span /> ALL SYSTEMS NOMINAL</div><small>ESP32 · LOCAL SIMULATION</small></div>
      </aside>

      <main className="main-area">
        <header className="topbar">
          <div><p>Operations Console / {navItems.find(i => i.id === page)?.label || 'Settings'}</p><h1>{navItems.find(i => i.id === page)?.label || 'Settings'}</h1></div>
          <div className="top-actions"><span className="simulation-pill"><span /> ESP32 SIMULATION</span><button className="icon-btn" onClick={() => setState(loadState())} title="Reload saved data"><RefreshCw size={16} /></button><div className="avatar">{state.profile.name.split(/\s+/).map(part => part[0]).join('').slice(0, 2).toUpperCase()}</div></div>
        </header>

        <div className="content">
          {page === 'command' && <CommandCenter state={state} queue={queue} printing={printing} onNavigate={setPage} onProcess={processNext} />}
          {page === 'submit' && <SubmitPage printers={state.printers} onSubmit={submitJob} />}
          {page === 'queue' && <QueuePage state={state} queue={queue} printing={printing} onProcess={processNext} onCancel={cancelJob} onPause={togglePause} />}
          {page === 'history' && <HistoryPage jobs={state.jobs} />}
          {page === 'users' && <UsersPage state={state} setState={setState} />}
          {page === 'hardware' && <HardwarePage state={state} printing={printing} alert={hardwareAlert} onPause={togglePause} onAck={() => { setHardwareAlert(false); setToast('Alert acknowledged') }} />}
          {page === 'reports' && <ReportsPage state={state} />}
          {page === 'printers' && <PrintersPage state={state} setState={setState} />}
          {page === 'settings' && <SettingsPage state={state} setState={setState} resetData={resetData} />}
        </div>
      </main>
      {toast && <div className="toast"><CheckCircle2 size={18} /> {toast}</div>}
    </div>
  )
}

function MetricCard({ label, value, icon: Icon, tone }: { label: string; value: number; icon: typeof Printer; tone: string }) {
  return <article className="metric-card"><div className={`metric-icon ${tone}`}><Icon size={20} /></div><div><p>{label}</p><strong>{value}</strong></div></article>
}

function CommandCenter({ state, queue, printing, onNavigate, onProcess }: { state: SmartPrintState; queue: PrintJob[]; printing?: PrintJob; onNavigate: (p: Page) => void; onProcess: () => void }) {
  const counts = {
    total: state.jobs.length,
    pending: state.jobs.filter(j => j.status === 'PENDING').length,
    printing: state.jobs.filter(j => j.status === 'PRINTING').length,
    completed: state.jobs.filter(j => j.status === 'COMPLETED').length,
    failed: state.jobs.filter(j => j.status === 'FAILED').length,
  }
  const available = state.printers.filter(p => p.status === 'READY').length
  const recent = [...state.jobs].sort((a, b) => +new Date(b.submittedAt) - +new Date(a.submittedAt)).slice(0, 5)
  return <>
    <div className="metric-grid">
      <MetricCard label="Total Print Jobs" value={counts.total} icon={Archive} tone="blue" />
      <MetricCard label="Pending" value={counts.pending} icon={Clock3} tone="amber" />
      <MetricCard label="Currently Printing" value={counts.printing} icon={CirclePlay} tone="cyan" />
      <MetricCard label="Completed" value={counts.completed} icon={CheckCircle2} tone="green" />
      <MetricCard label="Failed" value={counts.failed} icon={AlertTriangle} tone="red" />
      <MetricCard label="Available Printers" value={available} icon={Printer} tone="violet" />
    </div>

    <div className="dashboard-grid">
      <section className="panel current-panel">
        <div className="panel-head"><div><p>CURRENT PRINT</p><h2>{printing ? printing.documentName : 'Queue Idle'}</h2></div>{printing && <span className="status printing">PRINTING</span>}</div>
        {printing ? <div className="current-job"><div className="progress-ring"><Printer size={28} /></div><div><span>{printing.id}</span><strong>{printing.employee}</strong><small>{printing.printerName} · {printing.copies} copies</small></div></div> : <div className="empty-current"><Printer size={38} /><p>No job is currently printing</p></div>}
        <button className="primary-btn" onClick={onProcess} disabled={state.paused || !!printing}>{state.paused ? 'Queue Paused' : 'Process Next Job'}<ChevronRight size={17} /></button>
      </section>

      <section className="panel pipeline-panel">
        <div className="panel-head"><div><p>FIFO PIPELINE</p><h2>Queue Status</h2></div><span className="queue-count">{queue.length} waiting</span></div>
        <div className="pipeline">
          {queue.slice(0, 5).map((job, index) => <div className="pipeline-row" key={job.id}><b>{String(index + 1).padStart(2, '0')}</b><div><strong>{job.documentName}</strong><small>{job.employee} · {job.id}</small></div><span>{job.status}</span></div>)}
          {queue.length === 0 && <div className="empty-state"><CheckCircle2 size={30} /><p>FIFO queue is empty</p></div>}
        </div>
      </section>

      <section className="panel activity-panel">
        <div className="panel-head"><div><p>RECENT ACTIVITY</p><h2>Operations Stream</h2></div><button className="text-btn" onClick={() => onNavigate('history')}>View all</button></div>
        {recent.map(job => <div className="activity-row" key={job.id}><span className={`activity-dot ${job.status.toLowerCase()}`} /><div><strong>{job.documentName}</strong><small>{job.id} · {job.employee}</small></div><b>{formatTime(job.submittedAt)}</b></div>)}
      </section>

      <section className="panel printer-panel">
        <div className="panel-head"><div><p>PRINTER STATUS</p><h2>Office Printers</h2></div><button className="text-btn" onClick={() => onNavigate('printers')}>Manage</button></div>
        {state.printers.map(printer => <div className="printer-row" key={printer.id}><div className="printer-mini"><Printer size={17} /></div><div><strong>{printer.name}</strong><small>{printer.location}</small></div><span className={`status ${printer.status === 'READY' ? 'ready' : printer.status === 'BUSY' ? 'printing' : 'failed'}`}>{printer.status}</span></div>)}
      </section>
    </div>
  </>
}

function SubmitPage({ printers, onSubmit }: { printers: PrinterType[]; onSubmit: (job: Omit<PrintJob, 'id' | 'status' | 'submittedAt' | 'printerName'>) => void }) {
  const [employee, setEmployee] = useState('')
  const [documentName, setDocumentName] = useState('')
  const [fileName, setFileName] = useState('')
  const [printerId, setPrinterId] = useState(printers.find(p => p.default)?.id || printers[0]?.id || 1)
  const [copies, setCopies] = useState(1)
  const [pageRange, setPageRange] = useState('ALL')
  const [paperSize, setPaperSize] = useState<PrintJob['paperSize']>('A4')
  const [colorMode, setColorMode] = useState<PrintJob['colorMode']>('Black & White')
  const [error, setError] = useState('')

  const submit = (event: React.FormEvent) => {
    event.preventDefault()
    if (!employee.trim() || !documentName.trim() || !fileName) { setError('Employee, document name and PDF upload are required.'); return }
    if (!Number.isInteger(copies) || copies < 1) { setError('Copies must be at least 1.'); return }
    setError('')
    onSubmit({ employee: employee.trim(), documentName: documentName.trim(), fileName, printerId: Number(printerId), copies, pageRange: pageRange.trim() || 'ALL', paperSize, colorMode, pageCount: pageRange === 'ALL' ? 10 : pageRange.split(',').reduce((sum, range) => sum + Math.max(1, range.includes('-') ? Number(range.split('-')[1]) - Number(range.split('-')[0]) + 1 : 1), 0) })
  }

  return <section className="panel submit-panel"><div className="panel-head"><div><p>NEW REQUEST</p><h2>Submit Print Job</h2></div><span className="simulation-pill"><span /> SIMULATION</span></div>
    <form onSubmit={submit} className="job-form">
      <div className="form-grid">
        <label>Employee Name<input value={employee} onChange={e => setEmployee(e.target.value)} placeholder="e.g. Sarah Chen" /></label>
        <label>Document Name<input value={documentName} onChange={e => setDocumentName(e.target.value)} placeholder="Quarterly report" /></label>
        <label className="upload-label">PDF Document<input type="file" accept="application/pdf" onChange={e => setFileName(e.target.files?.[0]?.name || '')} /><div className="upload-box"><Upload size={20} /><span>{fileName || 'Choose PDF file'}</span></div></label>
        <label>Printer<select value={printerId} onChange={e => setPrinterId(Number(e.target.value))}>{printers.map(p => <option key={p.id} value={p.id}>{p.name} · {p.connection === 'SIMULATION' ? 'SIMULATED' : p.connection}</option>)}</select></label>
        <label>Number of Copies<input type="number" min="1" max="500" value={copies} onChange={e => setCopies(Number(e.target.value))} /></label>
        <label>Page Range<input value={pageRange} onChange={e => setPageRange(e.target.value)} placeholder="ALL or 1-5,8" /></label>
        <label>Paper Size<select value={paperSize} onChange={e => setPaperSize(e.target.value as PrintJob['paperSize'])}><option>A4</option><option>A3</option><option>Letter</option></select></label>
        <label>Print Mode<select value={colorMode} onChange={e => setColorMode(e.target.value as PrintJob['colorMode'])}><option>Black &amp; White</option><option>Color</option></select></label>
      </div>
      {error && <div className="form-error"><AlertTriangle size={16} /> {error}</div>}
      <button className="primary-btn submit-btn" type="submit">Submit to FIFO Queue <ChevronRight size={17} /></button>
    </form>
  </section>
}

function QueuePage({ state, queue, printing, onProcess, onCancel, onPause }: { state: SmartPrintState; queue: PrintJob[]; printing?: PrintJob; onProcess: () => void; onCancel: (id: string) => void; onPause: () => void }) {
  return <div className="queue-layout">
    <section className="panel"><div className="panel-head"><div><p>FIFO ENGINE</p><h2>Waiting Queue</h2></div><div className="queue-actions"><button className="secondary-btn" onClick={onPause}>{state.paused ? <CirclePlay size={16} /> : <CirclePause size={16} />}{state.paused ? 'Resume' : 'Pause'}</button><button className="primary-btn" onClick={onProcess} disabled={state.paused || !!printing}>Process Next</button></div></div>
      <div className="queue-table-head"><span>POSITION</span><span>JOB / DOCUMENT</span><span>EMPLOYEE</span><span>COPIES</span><span>STATUS</span><span>ACTION</span></div>
      {queue.map((job, index) => <div className="queue-table-row" key={job.id}><b>{String(index + 1).padStart(2, '0')}</b><div><strong>{job.documentName}</strong><small>{job.id} · {job.printerName}</small></div><span>{job.employee}</span><span>{job.copies}</span><span className="status pending">PENDING</span><button className="row-action" onClick={() => onCancel(job.id)} title="Cancel"><X size={16} /></button></div>)}
      {queue.length === 0 && <div className="empty-state"><Activity size={34} /><p>No pending jobs in the FIFO queue</p></div>}
    </section>
    <section className="panel processing-card"><p>CURRENTLY PROCESSING</p>{printing ? <><div className="processing-orb"><Printer size={30} /></div><h2>{printing.documentName}</h2><strong>{printing.id}</strong><small>{printing.employee}</small></> : <><div className="processing-orb idle"><Printer size={30} /></div><h2>Queue Idle</h2><small>Press Process Next to begin</small></>}</section>
  </div>
}

function HistoryPage({ jobs }: { jobs: PrintJob[] }) {
  const [search, setSearch] = useState('')
  const [status, setStatus] = useState('ALL')
  const [date, setDate] = useState('')
  const filtered = jobs.filter(job => {
    const needle = search.toLowerCase()
    return (status === 'ALL' || job.status === status) && (!needle || `${job.id} ${job.documentName} ${job.employee} ${job.printerName}`.toLowerCase().includes(needle)) && (!date || job.submittedAt.slice(0, 10) === date)
  }).sort((a, b) => +new Date(b.submittedAt) - +new Date(a.submittedAt))
  const exportCsv = () => {
    const rows = [['Job ID','Document','Employee','Printer','Submitted','Completed','Copies','Status'], ...filtered.map(j => [j.id,j.documentName,j.employee,j.printerName,j.submittedAt,j.completedAt || '',j.copies,j.status])]
    const csv = rows.map(row => row.map(value => `"${String(value).replace(/"/g,'""')}"`).join(',')).join('\n')
    const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv' }))
    const link = document.createElement('a'); link.href = url; link.download = 'smartprint-history.csv'; link.click(); URL.revokeObjectURL(url)
  }
  return <section className="panel"><div className="panel-head"><div><p>JOB ARCHIVE</p><h2>Print History</h2></div><button className="secondary-btn" onClick={exportCsv}><Download size={16} /> Export CSV</button></div>
    <div className="history-tools"><div className="search-box"><Search size={16} /><input value={search} onChange={e => setSearch(e.target.value)} placeholder="Search jobs, employees or printers" /></div><select value={status} onChange={e => setStatus(e.target.value)}><option>ALL</option><option>PENDING</option><option>PRINTING</option><option>COMPLETED</option><option>FAILED</option><option>CANCELLED</option></select><input type="date" value={date} onChange={e => setDate(e.target.value)} /></div>
    <div className="history-table"><div className="history-head"><span>JOB ID</span><span>DOCUMENT</span><span>EMPLOYEE</span><span>PRINTER</span><span>SUBMITTED</span><span>COPIES</span><span>STATUS</span></div>{filtered.map(job => <div className="history-row" key={job.id}><b>{job.id}</b><div><strong>{job.documentName}</strong><small>{formatTime(job.completedAt)}</small></div><span>{job.employee}</span><span>{job.printerName}</span><span>{formatTime(job.submittedAt)}</span><span>{job.copies}</span><span className={`status ${job.status === 'COMPLETED' ? 'ready' : job.status === 'FAILED' || job.status === 'CANCELLED' ? 'failed' : job.status === 'PRINTING' ? 'printing' : 'pending'}`}>{job.status}</span></div>)}</div>
  </section>
}

function HardwarePage({ state, printing, alert, onPause, onAck }: { state: SmartPrintState; printing?: PrintJob; alert: boolean; onPause: () => void; onAck: () => void }) {
  const queueLength = state.jobs.filter(j => j.status === 'PENDING').length
  const status = state.paused ? 'PAUSED' : printing ? 'PRINTING' : alert ? 'ERROR' : 'READY'
  return <div className="hardware-layout"><section className="panel lcd-panel"><div className="panel-head"><div><p>ESP32 SIMULATION</p><h2>Hardware Console</h2></div><span className="status ready"><span /> SIMULATED</span></div>
    <div className="lcd"><div>SMART PRINT MANAGER</div><div>{printing ? `JOB: ${printing.id}` : 'NO ACTIVE JOB'}</div><div>STATUS: {status}</div><div>QUEUE: {String(queueLength).padStart(2,'0')}</div></div>
    <div className="led-grid"><div><span className="led green active" /><strong>READY</strong></div><div><span className={`led yellow ${state.paused ? 'active' : ''}`} /><strong>PAUSED</strong></div><div><span className={`led red ${alert ? 'active' : ''}`} /><strong>ERROR / BUSY</strong></div></div>
    <div className="buzzer"><Bell size={18} /><div><small>BUZZER</small><strong>{printing ? 'SIMULATION ACTIVE' : 'IDLE'}</strong></div></div>
    <div className="hardware-actions"><button className="secondary-btn" onClick={onPause}>{state.paused ? <CirclePlay size={16} /> : <CirclePause size={16} />}{state.paused ? 'Resume Queue' : 'Pause Queue'}</button><button className="danger-btn" onClick={onAck}>Acknowledge Alert</button></div>
  </section>
  <section className="panel event-panel"><div className="panel-head"><div><p>SERIAL COMMUNICATION</p><h2>Event Log</h2></div><span className="status ready">LOCAL JSON</span></div><div className="event-log">{state.hardwareEvents.map(event => <div className="event-row" key={event.id}><b>{event.direction}</b><div><strong>{event.event}</strong><small>{event.detail}</small></div><time>{formatTime(event.time)}</time></div>)}</div></section></div>
}

function ReportsPage({ state }: { state: SmartPrintState }) {
  const completed = state.jobs.filter(j => j.status === 'COMPLETED')
  const pending = state.jobs.filter(j => j.status === 'PENDING').length
  const failed = state.jobs.filter(j => j.status === 'FAILED').length
  const pages = completed.reduce((sum, j) => sum + j.pageCount * j.copies, 0)
  const finished = completed.length + failed
  const success = finished ? Math.round(completed.length / finished * 100) : 0
  const statuses = ['PENDING','PRINTING','COMPLETED','FAILED','CANCELLED'].map(name => ({ name, value: state.jobs.filter(j => j.status === name).length }))
  const printerUsage = state.printers.map(p => ({ name: p.name.replace('Office ',''), value: state.jobs.filter(j => j.printerId === p.id).length }))
  const daily = Array.from({ length: 7 }, (_, i) => { const d = new Date(); d.setDate(d.getDate() - (6-i)); const key=d.toISOString().slice(0,10); return { day:d.toLocaleDateString('en',{weekday:'short'}), jobs:state.jobs.filter(j => j.submittedAt.slice(0,10)===key).length } })
  const colors = ['#f59e0b','#22d3ee','#22c55e','#ef4444','#64748b']
  return <><div className="metric-grid"><MetricCard label="Total Jobs" value={state.jobs.length} icon={Archive} tone="blue" /><MetricCard label="Completed" value={completed.length} icon={CheckCircle2} tone="green" /><MetricCard label="Pending" value={pending} icon={Clock3} tone="amber" /><MetricCard label="Failed" value={failed} icon={AlertTriangle} tone="red" /><MetricCard label="Total Pages" value={pages} icon={Printer} tone="cyan" /><MetricCard label="Success Rate" value={success} icon={Activity} tone="violet" /></div>
    <div className="reports-grid"><section className="panel chart-panel"><div className="panel-head"><div><p>DAILY ACTIVITY</p><h2>Jobs by Day</h2></div></div><ResponsiveContainer width="100%" height={240}><AreaChart data={daily}><XAxis dataKey="day" stroke="#64748b" /><YAxis allowDecimals={false} stroke="#64748b" /><Tooltip /><Area type="monotone" dataKey="jobs" stroke="#3b82f6" fill="#1d4ed8" fillOpacity={0.22} /></AreaChart></ResponsiveContainer></section>
    <section className="panel chart-panel"><div className="panel-head"><div><p>QUEUE DISTRIBUTION</p><h2>Status Mix</h2></div></div><ResponsiveContainer width="100%" height={240}><PieChart><Pie data={statuses} dataKey="value" nameKey="name" innerRadius={55} outerRadius={82} paddingAngle={3}>{statuses.map((_, i) => <Cell key={i} fill={colors[i]} />)}</Pie><Tooltip /></PieChart></ResponsiveContainer></section>
    <section className="panel chart-panel wide"><div className="panel-head"><div><p>PRINTER UTILIZATION</p><h2>Jobs per Printer</h2></div></div><ResponsiveContainer width="100%" height={240}><BarChart data={printerUsage}><XAxis dataKey="name" stroke="#64748b" /><YAxis allowDecimals={false} stroke="#64748b" /><Tooltip /><Bar dataKey="value" fill="#3b82f6" radius={[6,6,0,0]} /></BarChart></ResponsiveContainer></section></div></>
}

function PrintersPage({ state, setState }: { state: SmartPrintState; setState: React.Dispatch<React.SetStateAction<SmartPrintState>> }) {
  const [editing, setEditing] = useState<PrinterType | null>(null)
  const [name, setName] = useState('')
  const [location, setLocation] = useState('')
  const [connection, setConnection] = useState<PrinterType['connection']>('SIMULATION')
  const openNew = () => { setEditing({ id: 0, name:'',location:'',connection:'SIMULATION',status:'READY',supportsColor:true,default:false }); setName(''); setLocation('') }
  const openEdit = (p: PrinterType) => { setEditing(p); setName(p.name); setLocation(p.location); setConnection(p.connection) }
  const save = () => {
    if (!editing || !name.trim()) return
    setState(current => {
      const printers = [...current.printers]
      if (editing.id === 0) printers.push({ ...editing, id: Math.max(0,...printers.map(p=>p.id))+1, name:name.trim(), location:location.trim(), connection, status:'READY' })
      else Object.assign(printers.find(p=>p.id===editing.id)!, { name:name.trim(), location:location.trim(), connection })
      return { ...current, printers }
    }); setEditing(null)
  }
  const remove = (id: number) => setState(current => ({ ...current, printers: current.printers.filter(p => p.id !== id) }))
  const setDefault = (id: number) => setState(current => ({ ...current, printers: current.printers.map(p => ({ ...p, default:p.id===id })) }))
  const toggleStatus = (id: number) => setState(current => ({ ...current, printers: current.printers.map(p => p.id===id ? { ...p, status:p.status==='READY'?'UNAVAILABLE':'READY' } : p) }))
  return <section className="panel"><div className="panel-head"><div><p>DEVICE REGISTRY</p><h2>Printers</h2></div><button className="primary-btn" onClick={openNew}><Plus size={16} /> Add Printer</button></div>
    <div className="printer-grid">{state.printers.map(p => <article className="printer-card" key={p.id}><div className="printer-card-top"><div className="printer-icon"><Printer size={22} /></div>{p.default && <span className="default-badge">DEFAULT</span>}</div><h3>{p.name}</h3><p>{p.location}</p><div className="printer-meta"><span className={`status ${p.status==='READY'?'ready':p.status==='BUSY'?'printing':'failed'}`}>{p.status}</span><span>{p.connection}</span></div><div className="printer-controls"><button onClick={() => openEdit(p)}>Edit</button><button onClick={() => toggleStatus(p.id)}>Toggle availability</button><button onClick={() => setDefault(p.id)} disabled={p.default}>Set default</button><button className="delete" onClick={() => remove(p.id)}><Trash2 size={14} /></button></div></article>)}</div>
    {editing && <div className="modal-backdrop"><div className="modal"><div className="modal-head"><h2>{editing.id ? 'Edit Printer' : 'Add Printer'}</h2><button onClick={() => setEditing(null)}><X size={18} /></button></div><label>Printer Name<input value={name} onChange={e=>setName(e.target.value)} /></label><label>Location<input value={location} onChange={e=>setLocation(e.target.value)} /></label><label>Connection Type<select value={connection} onChange={e=>setConnection(e.target.value as PrinterType['connection'])}><option>SIMULATION</option><option>USB</option><option>NETWORK</option></select></label><button className="primary-btn" onClick={save}>Save Printer</button></div></div>}
  </section>
}

function UsersPage({ state, setState }: { state: SmartPrintState; setState: React.Dispatch<React.SetStateAction<SmartPrintState>> }) {
  const [search, setSearch] = useState('')
  const [adding, setAdding] = useState(false)
  const [draft, setDraft] = useState({ name: '', email: '', department: '', role: 'Employee' as UserRole })
  const visibleUsers = state.users.filter(user => `${user.name} ${user.email} ${user.department} ${user.role}`.toLowerCase().includes(search.toLowerCase()))

  const updateUser = (id: number, patch: Partial<OfficeUser>) => setState(current => ({ ...current, users: current.users.map(user => user.id === id ? { ...user, ...patch } : user) }))
  const addUser = (event: React.FormEvent) => {
    event.preventDefault()
    if (!draft.name.trim() || !draft.email.trim() || !draft.department.trim()) return
    setState(current => ({ ...current, users: [...current.users, { ...draft, id: Math.max(0, ...current.users.map(user => user.id)) + 1, name: draft.name.trim(), email: draft.email.trim(), department: draft.department.trim(), status: 'ACTIVE' }] }))
    setDraft({ name: '', email: '', department: '', role: 'Employee' })
    setAdding(false)
  }

  return <section className="panel users-panel">
    <div className="panel-head"><div><p>ACCESS DIRECTORY</p><h2>User Management</h2></div><button className="primary-btn" onClick={() => setAdding(true)}><UserPlus size={16} /> Add User</button></div>
    <div className="user-tools"><div className="user-search"><Search size={16} /><input value={search} onChange={event => setSearch(event.target.value)} placeholder="Search people, departments or roles" /></div><span className="user-count">{visibleUsers.length} of {state.users.length} people</span></div>
    <div className="user-table"><div className="user-table-head"><span>USER</span><span>DEPARTMENT</span><span>ROLE</span><span>STATUS</span><span>ACTIONS</span></div>
      {visibleUsers.map(user => <div className="user-row" key={user.id}>
        <div className="user-identity"><span className="user-avatar">{user.name.split(/\s+/).map(part => part[0]).join('').slice(0, 2).toUpperCase()}</span><div><strong>{user.name}</strong><small><Mail size={12} /> {user.email}</small></div></div>
        <span>{user.department}</span>
        <select aria-label={`Role for ${user.name}`} value={user.role} onChange={event => updateUser(user.id, { role: event.target.value as UserRole })}><option>Administrator</option><option>Office Manager</option><option>Employee</option></select>
        <button className={`user-status ${user.status.toLowerCase()}`} onClick={() => updateUser(user.id, { status: user.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE' })}>{user.status}</button>
        <button className="row-action" title={`Remove ${user.name}`} aria-label={`Remove ${user.name}`} onClick={() => setState(current => ({ ...current, users: current.users.filter(item => item.id !== user.id) }))}><Trash2 size={15} /></button>
      </div>)}
      {visibleUsers.length === 0 && <div className="empty-state"><UserRound size={30} /><p>No users match this search</p></div>}
    </div>
    <div className="user-role-note"><ShieldCheck size={15} /> Roles and account status are saved in this browser.</div>
    {adding && <div className="modal-backdrop"><form className="modal user-modal" onSubmit={addUser}><div className="modal-head"><h2>Add User</h2><button type="button" onClick={() => setAdding(false)} aria-label="Close"><X size={18} /></button></div>
      <label>Full Name<input required value={draft.name} onChange={event => setDraft({ ...draft, name: event.target.value })} /></label>
      <label>Email Address<input required type="email" value={draft.email} onChange={event => setDraft({ ...draft, email: event.target.value })} /></label>
      <label>Department<input required value={draft.department} onChange={event => setDraft({ ...draft, department: event.target.value })} /></label>
      <label>Role<select value={draft.role} onChange={event => setDraft({ ...draft, role: event.target.value as UserRole })}><option>Employee</option><option>Office Manager</option><option>Administrator</option></select></label>
      <button className="primary-btn" type="submit"><UserPlus size={16} /> Create User</button>
    </form></div>}
  </section>
}

function SettingsPage({ state, setState, resetData }: { state: SmartPrintState; setState: React.Dispatch<React.SetStateAction<SmartPrintState>>; resetData: () => void }) {
  const [name, setName] = useState(state.profile.name)
  const [email, setEmail] = useState(state.profile.email)
  const saveProfile = (event: React.FormEvent) => {
    event.preventDefault()
    if (!name.trim() || !email.trim()) return
    setState(current => ({ ...current, profile: { name: name.trim(), email: email.trim() } }))
  }
  return <section className="panel settings-panel">
    <div className="panel-head"><div><p>PREFERENCES</p><h2>Settings</h2></div></div>
    <div className="settings-section"><h3>Operator Profile</h3><form className="profile-form" onSubmit={saveProfile}><label>Display Name<input value={name} onChange={event => setName(event.target.value)} required /></label><label>Email Address<input type="email" value={email} onChange={event => setEmail(event.target.value)} required /></label><div className="profile-actions"><button className="primary-btn" type="submit">Save Profile</button></div></form></div>
    <div className="settings-section"><h3>Application</h3><div className="settings-card"><div><strong>Local Data Storage</strong><p>Jobs, printers, users and preferences are stored automatically in this browser.</p></div><span className="status ready">LOCAL STORAGE</span></div><div className="settings-card"><div><strong>ESP32 Integration</strong><p>Simulation is active. Physical USB serial integration requires compatible hardware and browser support.</p></div><span className="status printing">SIMULATION</span></div><div className="settings-card danger"><div><strong>Reset Demo Data</strong><p>Restore the original sample printers, users and print history in this browser.</p></div><button className="danger-btn" onClick={resetData}>Reset Demo Data</button></div></div>
  </section>
}
