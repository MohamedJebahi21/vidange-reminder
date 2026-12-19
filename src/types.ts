export type FuelType = 'Petrol' | 'Diesel' | 'Hybrid' | 'Electric' | 'LPG'
export type Theme = 'dark' | 'light'
export type Language = 'fr' | 'en' | 'ar'

export interface Vehicle {
  id: string
  name: string
  brand: string
  model: string
  year: string
  fuel: FuelType
  initialMileage?: number
  currentMileage: number
  registration?: string
  kmInterval: number
  monthInterval: number
  oilType?: string
  createdAt: string
}

export interface MaintenanceRecord {
  id: string
  vehicleId: string
  date: string
  mileage: number
  oilBrand?: string
  oilType?: string
  viscosity?: string
  filterReplaced: boolean
  cost?: number
  garage?: string
  notes?: string
}

export interface ReminderSettings {
  kmFirst: number
  kmSecond: number
  daysBefore: number
  pushEnabled: boolean
  localEnabled: boolean
}

export interface AppState {
  vehicles: Vehicle[]
  records: MaintenanceRecord[]
  selectedVehicleId?: string
  reminders: ReminderSettings
  theme: Theme
  language: Language
  currency: string
  onboardingDone: boolean
}

export const initialState: AppState = {
  vehicles: [],
  records: [],
  reminders: { kmFirst: 1000, kmSecond: 500, daysBefore: 30, pushEnabled: true, localEnabled: true },
  theme: 'dark',
  language: 'fr',
  currency: 'TND',
  onboardingDone: false,
}

export function uid(prefix: string) {
  return `${prefix}_${crypto.randomUUID()}`
}

export function getLatestRecord(vehicleId: string, records: MaintenanceRecord[]) {
  return records
    .filter((record) => record.vehicleId === vehicleId)
    .sort((a, b) => new Date(b.date).getTime() - new Date(a.date).getTime())[0]
}

// Date-only maintenance records are calendar dates in the device's local timezone.
export function calendarDate(value: string): Date {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value)
  return match ? new Date(Number(match[1]), Number(match[2]) - 1, Number(match[3])) : new Date(value)
}

export function addCalendarMonths(date: Date, months: number): Date {
  const result = new Date(date)
  const day = result.getDate()
  result.setDate(1)
  result.setMonth(result.getMonth() + months)
  const lastDay = new Date(result.getFullYear(), result.getMonth() + 1, 0).getDate()
  result.setDate(Math.min(day, lastDay))
  return result
}

export function getMaintenanceSummary(vehicle: Vehicle, records: MaintenanceRecord[], now = new Date()) {
  const latest = getLatestRecord(vehicle.id, records)
  const baseline = calendarDate(latest?.date ?? vehicle.createdAt)
  const nextMileage = (latest?.mileage ?? vehicle.initialMileage ?? vehicle.currentMileage) + vehicle.kmInterval
  const nextDate = addCalendarMonths(baseline, vehicle.monthInterval)
  const remainingKm = nextMileage - vehicle.currentMileage
  const remainingDays = Math.ceil((nextDate.getTime() - now.getTime()) / 86400000)
  const kmProgress = 1 - remainingKm / vehicle.kmInterval
  const duration = nextDate.getTime() - baseline.getTime()
  const timeProgress = duration > 0 ? (now.getTime() - baseline.getTime()) / duration : 1
  const progress = Math.min(1, Math.max(0, kmProgress, timeProgress))
  const overdue = remainingKm <= 0 || nextDate.getTime() <= now.getTime()
  const approaching = !overdue && (remainingKm <= 1000 || remainingDays <= 30)
  return { latest, nextMileage, nextDate, remainingKm, remainingDays, progress,
    status: overdue ? ('overdue' as const) : approaching ? ('approaching' as const) : ('up_to_date' as const) }
}
