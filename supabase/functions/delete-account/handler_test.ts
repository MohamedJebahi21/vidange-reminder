import { handleDeleteAccount } from './handler.ts';

const config = { url: 'https://test.invalid', serviceKey: 'server-only' };
const user = '11111111-1111-4111-8111-111111111111';
const request = () => new Request('https://test.invalid/functions/v1/delete-account', {
  method: 'POST', headers: { authorization: 'Bearer user-token' }, body: '{"user_id":"ignored"}',
});
function assert(value: boolean, message: string) { if (!value) throw new Error(message); }

Deno.test('rejects unauthenticated callers before contacting Auth', async () => {
  const send = (() => { throw new Error('Unexpected fetch'); }) as typeof fetch;
  assert((await handleDeleteAccount(new Request('https://test.invalid', { method: 'POST' }), config, send)).status === 401, 'Expected 401');
});
Deno.test('deletes only the verified caller, never a supplied ID', async () => {
  const calls: Array<[string, RequestInit | undefined]> = [];
  const send = (async (url: string | URL | Request, init?: RequestInit) => {
    calls.push([String(url), init]);
    return calls.length === 1 ? Response.json({ id: user }) : Response.json({});
  }) as typeof fetch;
  assert((await handleDeleteAccount(request(), config, send)).status === 200, 'Expected success');
  assert(calls.length === 2 && calls[1][0].endsWith('/admin/users/' + user) && calls[1][1]?.method === 'DELETE', 'Wrong account deleted');
  assert(new Headers(calls[0][1]?.headers).get('authorization') === 'Bearer user-token', 'Missing caller token');
});
Deno.test('invalid identity and server failures never report success', async () => {
  const invalid = (async () => Response.json({ id: '../admin' })) as typeof fetch;
  assert((await handleDeleteAccount(request(), config, invalid)).status === 401, 'Invalid ID accepted');
  const offline = (async () => { throw new Error('offline'); }) as typeof fetch;
  assert((await handleDeleteAccount(request(), config, offline)).status === 503, 'Failure hidden');
});
