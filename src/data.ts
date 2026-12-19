import { createClient } from '@supabase/supabase-js'
import type { AppState } from './types'

const supabaseUrl = import.meta.env.VITE_SUPABASE_URL
const supabaseAnonKey = import.meta.env.VITE_SUPABASE_ANON_KEY
export const supabase = supabaseUrl && supabaseAnonKey ? createClient(supabaseUrl, supabaseAnonKey) : null

const STORAGE_KEY = 'vidange-reminder-state-v1'

export function loadState(): AppState | null {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) return null
    const state = JSON.parse(raw) as AppState
    // Capture the pre-migration odometer once, preserving existing local records.
    state.vehicles = state.vehicles.map(vehicle => ({ ...vehicle, initialMileage: vehicle.initialMileage ?? vehicle.currentMileage }))
    return state
  } catch {
    return null
  }
}

export function saveState(state: AppState) {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(state))
}

export async function syncStateToSupabase(state: AppState, userId?: string) {
  if (!supabase) return
  const session = userId ? null : (await supabase.auth.getSession()).data.session
  const resolvedUserId = userId || session?.user.id
  if (!resolvedUserId) return
  const vehicles = state.vehicles.map((vehicle) => ({
    id: vehicle.id,
    user_id: resolvedUserId,
    name: vehicle.name,
    brand: vehicle.brand,
    model: vehicle.model,
    year: vehicle.year,
    fuel: vehicle.fuel,
    current_mileage: vehicle.currentMileage,
    registration: vehicle.registration || null,
    km_interval: vehicle.kmInterval,
    month_interval: vehicle.monthInterval,
    oil_type: vehicle.oilType || null,
  }))
  const records = state.records.map((record) => ({
    id: record.id,
    user_id: resolvedUserId,
    vehicle_id: record.vehicleId,
    date: record.date,
    mileage: record.mileage,
    oil_brand: record.oilBrand || null,
    oil_type: record.oilType || null,
    viscosity: record.viscosity || null,
    filter_replaced: record.filterReplaced,
    cost: record.cost ?? null,
    garage: record.garage || null,
    notes: record.notes || null,
  }))
  if (vehicles.length) await supabase.from('vehicles').upsert(vehicles)
  if (records.length) await supabase.from('maintenance_records').upsert(records)
}
export async function signIn(email: string, password: string) {
  if (!supabase) return { error: new Error('Supabase is not configured') }
  return supabase.auth.signInWithPassword({ email, password })
}
export async function signUp(email: string, password: string) {
  if (!supabase) return { error: new Error('Supabase is not configured') }
  return supabase.auth.signUp({ email, password })
}
export async function signOut() {
  if (!supabase) return
  await supabase.auth.signOut()
}

