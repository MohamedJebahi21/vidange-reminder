import type { AppState, Vehicle } from './types.js'
import { getLatestRecord, getMaintenanceSummary } from './types.js'

export const APP_TAG = 'vidange-reminder'
export const CHANNEL_ID = 'maintenance-reminders'
export type ReminderKind = 'km_first' | 'km_second' | 'km_due' | 'date_approaching' | 'date_due' | 'overdue'
export interface PlannedReminder {
  id: number
  title: string
  body: string
  at: number
  extra: { app: string; vehicleId: string; cycle: string; kind: ReminderKind }
}
function stableId(value: string) {
  let hash = 2166136261
  for (let i = 0; i < value.length; i++) hash = Math.imul(hash ^ value.charCodeAt(i), 16777619)
  return 1000000000 + ((hash >>> 0) % 1100000000)
}
function message(language: AppState['language'], kind: ReminderKind, name: string, threshold: number) {
  const number = new Intl.NumberFormat(language).format(threshold)
  const titles = {
    fr: { km_first: 'Vidange bientôt', km_second: 'Vidange bientôt', km_due: 'Vidange à effectuer', date_approaching: 'Vidange bientôt', date_due: 'Vidange à effectuer', overdue: 'Vidange en retard' },
    en: { km_first: 'Oil change coming up', km_second: 'Oil change coming up', km_due: 'Oil change due', date_approaching: 'Oil change coming up', date_due: 'Oil change due', overdue: 'Oil change overdue' },
    ar: { km_first: 'اقترب موعد تغيير الزيت', km_second: 'اقترب موعد تغيير الزيت', km_due: 'حان موعد تغيير الزيت', date_approaching: 'اقترب موعد تغيير الزيت', date_due: 'حان موعد تغيير الزيت', overdue: 'تغيير الزيت متأخر' },
  }
  const body = kind.startsWith('km_') && kind !== 'km_due'
    ? language === 'fr' ? name + ' : seuil de rappel de ' + number + ' km atteint.' : language === 'ar' ? name + ': تم بلوغ حد التذكير ' + number + ' كم.' : name + ': the ' + number + ' km reminder threshold has been reached.'
    : name + ' — ' + titles[language][kind]
  return { title: titles[language][kind], body }
}
export function planReminders(state: AppState, now = new Date()): PlannedReminder[] {
  const plans: PlannedReminder[] = []
  const first = Math.max(0, state.reminders.kmFirst, state.reminders.kmSecond)
  const second = Math.max(0, Math.min(state.reminders.kmFirst, state.reminders.kmSecond))
  const days = Math.max(0, state.reminders.daysBefore)
  if (![first, second, days].every(Number.isFinite)) return []
  for (const vehicle of state.vehicles) {
    if (!(vehicle.kmInterval > 0 && vehicle.monthInterval > 0 && Number.isFinite(vehicle.currentMileage))) continue
    const latest = getLatestRecord(vehicle.id, state.records)
    const cycle = JSON.stringify([latest?.id ?? vehicle.createdAt, latest?.date, latest?.mileage ?? vehicle.initialMileage, vehicle.kmInterval, vehicle.monthInterval])
    const summary = getMaintenanceSummary(vehicle, state.records, now)
    if (!Number.isFinite(summary.nextDate.getTime())) continue
    const add = (kind: ReminderKind, at: Date, threshold = 0) => {
      const settingsKey = kind === 'km_first' || kind === 'km_second' ? threshold : kind === 'date_approaching' ? days : ''
      plans.push({ id: stableId(vehicle.id + ':' + cycle + ':' + kind + ':' + settingsKey),
        ...message(state.language, kind, vehicle.name, threshold),
        at: Math.max(at.getTime(), now.getTime() + 2000), extra: { app: APP_TAG, vehicleId: vehicle.id, cycle, kind } })
    }
    const tomorrow = new Date(now); tomorrow.setDate(tomorrow.getDate() + 1); tomorrow.setHours(9, 0, 0, 0)
    const dateOverdue = new Date(summary.nextDate); dateOverdue.setDate(dateOverdue.getDate() + 1)
    if (summary.remainingKm < 0 || dateOverdue <= now) {
      add('overdue', now)
      continue
    }
    if (summary.remainingKm === 0) {
      add('km_due', now)
      add('overdue', tomorrow < dateOverdue ? tomorrow : dateOverdue)
      continue
    }
    if (summary.nextDate <= now) {
      add('date_due', now)
      add('overdue', dateOverdue)
      continue
    }
    if (summary.remainingKm <= first && first > 0) add('km_first', now, first)
    if (summary.remainingKm <= second && second > 0 && second !== first) add('km_second', now, second)
    const approaching = new Date(summary.nextDate); approaching.setDate(approaching.getDate() - days)
    if (days > 0) add('date_approaching', approaching)
    add('date_due', summary.nextDate)
    add('overdue', dateOverdue)
  }
  return plans.sort((a, b) => a.at - b.at || a.id - b.id)
}
