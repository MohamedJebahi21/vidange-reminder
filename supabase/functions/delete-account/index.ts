import { handleDeleteAccount } from './handler.ts';

Deno.serve((request: Request) => handleDeleteAccount(request, {
  url: Deno.env.get('SUPABASE_URL'),
  serviceKey: Deno.env.get('SUPABASE_SERVICE_ROLE_KEY'),
}));
