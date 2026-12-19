import type { PlannedReminder } from './reminder-plan.js'
export interface ReminderGateway {
  pending(): Promise<number[]>
  cancel(ids: number[]): Promise<void>
  schedule(plans: PlannedReminder[]): Promise<void>
  update(plans: PlannedReminder[]): Promise<void>
}
export interface ReminderLedger {
  read(): Record<string, number>
  write(value: Record<string, number>): void
}
// Serialize reconciliation to prevent state changes / resume / StrictMode racing.
export function createReminderReconciler(gateway: ReminderGateway, ledger: ReminderLedger) {
  let queue: Promise<void> = Promise.resolve()
  return (plans: PlannedReminder[], now: number, limit = 60) => {
    const run = async () => {
      const saved = ledger.read()
      const pending = new Set(await gateway.pending())
      // A successfully scheduled reminder whose timestamp has passed is treated as
      // delivered even after dismissal. Future alarms lost by the OS are restored.
      const desired = plans.filter(p => pending.has(p.id) || !(saved[p.id] <= now)).slice(0, limit)
      const desiredIds = new Set(desired.map(p => p.id))
      const stale = [...pending].filter(id => !desiredIds.has(id))
      if (stale.length) await gateway.cancel(stale)
      for (const id of stale) if (saved[id] > now) delete saved[id]
      const updates = desired.filter(p => pending.has(p.id)).map(p => ({ ...p,
        at: saved[p.id] && (saved[p.id] <= now + 5000 || p.extra.kind === 'overdue') ? Math.min(saved[p.id], p.at) : p.at }))
      // Do not postpone imminent alarms on each UI update.
      const futureUpdates = updates.filter(p => p.at > now + 5000)
      if (futureUpdates.length) await gateway.update(futureUpdates)
      for (const p of futureUpdates) saved[p.id] = p.at
      const additions = desired.filter(p => !pending.has(p.id))
      if (additions.length) await gateway.schedule(additions)
      for (const p of additions) saved[p.id] = p.at
      // Only retain relevant cycles; removed vehicles and old service cycles expire.
      const relevant = new Set(plans.map(p => String(p.id)))
      ledger.write(Object.fromEntries(Object.entries(saved).filter(([id]) => relevant.has(id))))
    }
    const result = queue.then(run)
    queue = result.catch(() => undefined)
    return result
  }
}
