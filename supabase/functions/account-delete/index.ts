// Edge Function "account-delete" — lets a logged-in user permanently delete their own account,
// to satisfy Google Play's account-deletion policy (must be available in-app AND on the web).
//   - No order history at all  -> the auth user is deleted outright (profile row cascades away).
//   - Has order/payment history -> kept for accounting/legal records, but every personally
//     identifying field is scrubbed (email, name, avatar) and the login is permanently banned,
//     so the account can never be used or signed into again. This is explained in the Privacy Policy.
import { createClient } from "npm:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const json = (o: unknown, s = 200) =>
  new Response(JSON.stringify(o), { status: s, headers: { ...cors, "Content-Type": "application/json" } });

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response(null, { status: 204, headers: cors });
  if (req.method !== "POST") return json({ error: "POST only" }, 405);
  try {
    const db = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, {
      auth: { persistSession: false },
    });
    const token = (req.headers.get("authorization") || "").replace(/^Bearer\s+/i, "");
    const { data: ud } = await db.auth.getUser(token);
    const user = ud?.user;
    if (!user) return json({ error: "Login required" }, 401);

    const { data: hasOrders } = await db.from("orders").select("id").eq("user_id", user.id).limit(1);

    if (!hasOrders || hasOrders.length === 0) {
      const { error } = await db.auth.admin.deleteUser(user.id);
      if (error) return json({ error: error.message }, 500);
      return json({ ok: true, mode: "deleted" });
    }

    const anonEmail = `deleted-${user.id}@deleted.techwindow.in`;
    const { error: pErr } = await db.from("profiles").update({
      email: anonEmail, full_name: "Deleted user", avatar_url: "",
      access: "deleted", access_reason: "Account deletion requested by user", access_at: new Date().toISOString(),
    }).eq("id", user.id);
    if (pErr) return json({ error: pErr.message }, 500);

    const { error: aErr } = await db.auth.admin.updateUserById(user.id, {
      email: anonEmail, password: crypto.randomUUID() + crypto.randomUUID(),
      user_metadata: {}, ban_duration: "876000h",
    });
    if (aErr) return json({ error: aErr.message }, 500);

    return json({ ok: true, mode: "anonymized" });
  } catch (e) {
    return json({ error: String((e as Error)?.message || e) }, 500);
  }
});
