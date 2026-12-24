type Config = { url?: string; serviceKey?: string };

/** Validate the caller with Auth before using the server-only admin credential. */
export async function handleDeleteAccount(request: Request, config: Config, send: typeof fetch = fetch): Promise<Response> {
  const reply = (status: number, message: string) => new Response(JSON.stringify({ message }), {
    status,
    headers: { 'content-type': 'application/json', 'cache-control': 'no-store' },
  });
  if (request.method !== 'POST') return reply(405, 'Method not allowed');
  const authorization = request.headers.get('authorization') ?? '';
  if (!/^Bearer\s+\S+$/i.test(authorization)) return reply(401, 'Sign in required');
  const { url: base, serviceKey } = config;
  if (!base || !serviceKey) return reply(503, 'Account deletion is unavailable');
  try {
    const verified = await send(`${base}/auth/v1/user`, {
      headers: { apikey: serviceKey, authorization },
      signal: AbortSignal.timeout(10000),
    });
    if (!verified.ok) return reply(401, 'Sign in again to delete your account');
    const user = await verified.json();
    if (typeof user.id !== 'string' || !/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(user.id)) {
      return reply(401, 'Invalid account');
    }
    const deleted = await send(`${base}/auth/v1/admin/users/${user.id}`, {
      method: 'DELETE',
      headers: { apikey: serviceKey, authorization: `Bearer ${serviceKey}` },
      signal: AbortSignal.timeout(10000),
    });
    if (!deleted.ok) return reply(503, 'Account deletion could not be completed');
    // Foreign keys on auth.users cascade to vehicles, records and settings.
    return reply(200, 'Account deleted');
  } catch {
    return reply(503, 'Account deletion could not be confirmed. Contact support if sign-in no longer works.');
  }
}
