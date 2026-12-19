import { Capacitor } from '@capacitor/core'
import { LocalNotifications, type LocalNotificationSchema, type PermissionStatus } from '@capacitor/local-notifications'
import type { AppState } from './types'
import { APP_TAG, CHANNEL_ID, planReminders, type PlannedReminder } from './reminder-plan'
import { createReminderReconciler } from './reminder-sync'
const native = Capacitor.isNativePlatform()
export interface NotificationAccess { supported: boolean; granted: boolean; permission: string; native: boolean }
function permissionResult(status: PermissionStatus): NotificationAccess {
  return { supported: true, granted: status.display === 'granted', permission: status.display, native: true }
}

export async function checkNotificationAccess(): Promise<NotificationAccess> {
  if (native) return permissionResult(await LocalNotifications.checkPermissions())
  if (!('Notification' in window)) return { supported: false, granted: false, permission: 'unsupported', native: false }
  return { supported: true, granted: Notification.permission === 'granted', permission: Notification.permission, native: false }
}

export async function requestNotificationAccess(): Promise<NotificationAccess> {
  if (native) return permissionResult(await LocalNotifications.requestPermissions())
  if (!('Notification' in window)) return { supported: false, granted: false, permission: 'unsupported', native: false }
  return { supported: true, granted: await Notification.requestPermission() === 'granted', permission: Notification.permission, native: false }
}


function nativeNotification(p: PlannedReminder): LocalNotificationSchema {
  return { id: p.id, title: p.title, body: p.body, extra: p.extra,
    schedule: { at: new Date(p.at), allowWhileIdle: true }, isExactNotification: false,
    channelId: CHANNEL_ID, smallIcon: 'ic_stat_vidange', iconColor: '#a8dda9' }
}
const storageKey = 'vidange-reminder-notification-ledger-v1'
const reconcileNative = createReminderReconciler({
  pending: async () => (await LocalNotifications.getPending()).notifications.filter(n => n.extra?.app === APP_TAG).map(n => n.id),
  cancel: async ids => { await LocalNotifications.cancel({ notifications: ids.map(id => ({ id })) }) },
  schedule: async plans => { await LocalNotifications.schedule({ notifications: plans.map(nativeNotification) }) },
  update: async plans => { await LocalNotifications.update({ notifications: plans.map(nativeNotification) }) },
}, {
  read: () => { try { return JSON.parse(localStorage.getItem(storageKey) || '{}') } catch { return {} } },
  write: value => localStorage.setItem(storageKey, JSON.stringify(value)),
})
export async function reconcileReminderNotifications(state: AppState) {
  if (native) {
    const access = await checkNotificationAccess()
    const plans = state.reminders.localEnabled && access.granted ? planReminders(state) : []
    if (Capacitor.getPlatform() === 'android' && plans.length) await LocalNotifications.createChannel({ id: CHANNEL_ID, name: 'Vidange Reminder', description: 'Maintenance reminders', importance: 4, vibration: true })
    await reconcileNative(plans, Date.now())
    return
  }
  if (!state.reminders.pushEnabled || !(await checkNotificationAccess()).granted) return
  const now = Date.now()
  const immediate = planReminders(state, new Date(now)).filter(p => p.at <= now + 5000)
  const registration = 'serviceWorker' in navigator ? await navigator.serviceWorker.getRegistration() : undefined
  for (const notification of immediate) {
    const key = APP_TAG + ':web:' + notification.id
    if (localStorage.getItem(key)) continue
    const options = { body: notification.body, icon: '/icon.svg', tag: key }
    if (registration) await registration.showNotification(notification.title, options)
    else new Notification(notification.title, options)
    localStorage.setItem(key, '1')
  }
}
export function explainNotificationPermission(access: NotificationAccess, language: AppState['language']) {
  if (!access.supported) return language === 'fr' ? 'Les notifications ne sont pas disponibles sur cet appareil.' : language === 'ar' ? 'الإشعارات غير متاحة على هذا الجهاز.' : 'Notifications are unavailable on this device.'
  if (access.granted) return language === 'fr' ? 'Notifications autorisées.' : language === 'ar' ? 'تم السماح بالإشعارات.' : 'Notifications are allowed.'
  if (access.permission === 'denied') return language === 'fr' ? 'Autorisez les notifications dans les réglages de l’appareil.' : language === 'ar' ? 'اسمح بالإشعارات من إعدادات الجهاز.' : 'Allow notifications in your device settings.'
  return language === 'fr' ? 'Autorisez les notifications pour planifier vos rappels.' : language === 'ar' ? 'اسمح بالإشعارات لجدولة التذكيرات.' : 'Allow notifications to schedule reminders.'
}

