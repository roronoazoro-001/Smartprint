export type JobStatus = 'PENDING' | 'PRINTING' | 'COMPLETED' | 'FAILED' | 'CANCELLED'

export interface PrintJob {
  id: string
  employee: string
  documentName: string
  fileName: string
  printerId: number
  printerName: string
  copies: number
  pageRange: string
  paperSize: 'A4' | 'A3' | 'Letter'
  colorMode: 'Color' | 'Black & White'
  pageCount: number
  status: JobStatus
  submittedAt: string
  startedAt?: string
  completedAt?: string
}

export interface Printer {
  id: number
  name: string
  location: string
  connection: 'SIMULATION' | 'USB' | 'NETWORK'
  status: 'READY' | 'BUSY' | 'UNAVAILABLE'
  supportsColor: boolean
  default: boolean
}

export interface HardwareEvent {
  id: number
  time: string
  direction: 'TX' | 'SYSTEM'
  event: string
  detail: string
}

export type UserRole = 'Administrator' | 'Office Manager' | 'Employee'

export interface OfficeUser {
  id: number
  name: string
  email: string
  department: string
  role: UserRole
  status: 'ACTIVE' | 'INACTIVE'
}

export interface UserProfile {
  name: string
  email: string
}

export interface SmartPrintState {
  jobs: PrintJob[]
  printers: Printer[]
  hardwareEvents: HardwareEvent[]
  users: OfficeUser[]
  profile: UserProfile
  paused: boolean
  resetVersion: number
}

export const STORAGE_KEY = 'smartprint-state-v1'

export function createSeedState(): SmartPrintState {
  const now = Date.now()
  return {
    resetVersion: 1,
    paused: false,
    printers: [
      { id: 1, name: 'Office Laser HP', location: 'Floor 2 - Print Hub', connection: 'SIMULATION', status: 'READY', supportsColor: true, default: true },
      { id: 2, name: 'Reception Color MFP', location: 'Reception', connection: 'SIMULATION', status: 'READY', supportsColor: true, default: false },
      { id: 3, name: 'Legal Printer', location: 'Conference Room', connection: 'USB', status: 'UNAVAILABLE', supportsColor: false, default: false },
    ],
    jobs: [
      { id: 'JOB-101', employee: 'Sarah Chen', documentName: 'Q4 Marketing Report', fileName: 'q4-marketing.pdf', printerId: 1, printerName: 'Office Laser HP', copies: 2, pageRange: 'ALL', paperSize: 'A4', colorMode: 'Color', pageCount: 18, status: 'COMPLETED', submittedAt: new Date(now - 1000 * 60 * 95).toISOString(), startedAt: new Date(now - 1000 * 60 * 93).toISOString(), completedAt: new Date(now - 1000 * 60 * 91).toISOString() },
      { id: 'JOB-102', employee: 'Alex Rivera', documentName: 'Engineering Diagram', fileName: 'diagram.pdf', printerId: 2, printerName: 'Reception Color MFP', copies: 1, pageRange: '1-12', paperSize: 'A3', colorMode: 'Black & White', pageCount: 12, status: 'COMPLETED', submittedAt: new Date(now - 1000 * 60 * 52).toISOString(), startedAt: new Date(now - 1000 * 60 * 50).toISOString(), completedAt: new Date(now - 1000 * 60 * 48).toISOString() },
      { id: 'JOB-103', employee: 'Marcus Vance', documentName: 'Board Presentation', fileName: 'board-deck.pdf', printerId: 1, printerName: 'Office Laser HP', copies: 3, pageRange: 'ALL', paperSize: 'A4', colorMode: 'Black & White', pageCount: 24, status: 'PENDING', submittedAt: new Date(now - 1000 * 60 * 14).toISOString() },
      { id: 'JOB-104', employee: 'Sarah Chen', documentName: 'Employee Handbook', fileName: 'handbook.pdf', printerId: 1, printerName: 'Office Laser HP', copies: 10, pageRange: 'ALL', paperSize: 'A4', colorMode: 'Black & White', pageCount: 32, status: 'PENDING', submittedAt: new Date(now - 1000 * 60 * 8).toISOString() },
    ],
    hardwareEvents: [
      { id: 1, time: new Date(now - 90000).toISOString(), direction: 'SYSTEM', event: 'SYSTEM_READY', detail: 'ESP32 firmware simulation initialized' },
      { id: 2, time: new Date(now - 55000).toISOString(), direction: 'TX', event: 'JOB_COMPLETED', detail: 'JOB-102 completed successfully' },
    ],
    users: [
      { id: 1, name: 'Marcus Vance', email: 'marcus.vance@northstar.example', department: 'Operations', role: 'Administrator', status: 'ACTIVE' },
      { id: 2, name: 'Sarah Chen', email: 'sarah.chen@northstar.example', department: 'Marketing', role: 'Office Manager', status: 'ACTIVE' },
      { id: 3, name: 'Alex Rivera', email: 'alex.rivera@northstar.example', department: 'Engineering', role: 'Employee', status: 'ACTIVE' },
      { id: 4, name: 'Priya Nair', email: 'priya.nair@northstar.example', department: 'Finance', role: 'Employee', status: 'ACTIVE' },
      { id: 5, name: 'Jordan Lee', email: 'jordan.lee@northstar.example', department: 'People', role: 'Employee', status: 'INACTIVE' },
    ],
    profile: { name: 'Marcus Vance', email: 'marcus.vance@northstar.example' },
  }
}

export function loadState(): SmartPrintState {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) return createSeedState()
    const parsed = JSON.parse(raw) as Partial<SmartPrintState>
    if (!Array.isArray(parsed.jobs) || !Array.isArray(parsed.printers)) return createSeedState()
    return { ...createSeedState(), ...parsed } as SmartPrintState
  } catch {
    return createSeedState()
  }
}

export function saveState(state: SmartPrintState) {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(state))
}

export class PrintQueue<T extends PrintJob> {
  private items: T[] = []
  enqueue(job: T) { if (!this.items.some(item => item.id === job.id)) this.items.push(job) }
  dequeue() { return this.items.shift() }
  peek() { return this.items[0] }
  isEmpty() { return this.items.length === 0 }
  size() { return this.items.length }
  snapshot() { return [...this.items] }
  rebuild(jobs: T[]) { this.items = [...jobs] }
}

export class PrintManager {
  private state: SmartPrintState

  constructor(state: SmartPrintState) {
    this.state = state
  }
  getQueue() {
    const queue = new PrintQueue<PrintJob>()
    queue.rebuild(this.state.jobs.filter(job => job.status === 'PENDING').sort((a, b) => +new Date(a.submittedAt) - +new Date(b.submittedAt)))
    return queue
  }
}
