// Edge Function "chat-notify" — Web Push to the admins' browsers/phones.
//   action "init"    (any user): creates the VAPID key pair once (private key stays in public.private_settings)
//   action "message" (buyer)   : after chat_send(), pushes "new message" to every subscribed ADMIN device
//   action "reply"   (admin)   : after admin_chat_send(), pushes the reply to the customer's own devices
//   action "test"    (any user): sends a test notification to the caller's own devices
import { createClient } from "npm:@supabase/supabase-js@2";
import webpush from "npm:web-push@3.6.7";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const json = (o: unknown, s = 200) =>
  new Response(JSON.stringify(o), { status: s, headers: { ...cors, "Content-Type": "application/json" } });
const b64u = (u: Uint8Array) => btoa(String.fromCharCode(...u)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response(null, { status: 204, headers: cors });
  if (req.method !== "POST") return json({ error: "POST only" }, 405);
  try {
    const url = Deno.env.get("SUPABASE_URL")!;
    const db = createClient(url, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, { auth: { persistSession: false } });
    const token = (req.headers.get("authorization") || "").replace(/^Bearer\s+/i, "");
    const { data: ud } = await db.auth.getUser(token);
    const user = ud?.user;
    if (!user) return json({ error: "Login required" }, 401);
    const { data: prof } = await db.from("profiles").select("role,full_name,email").eq("id", user.id).maybeSingle();
    const isAdmin = prof?.role === "admin";
    const body = await req.json().catch(() => ({}));

    // --- VAPID keys (created once, on first use by an admin) ---
    const loadKeys = async () => {
      const [{ data: a }, { data: b }] = await Promise.all([
        db.from("site_settings").select("value").eq("key", "vapid_public").maybeSingle(),
        db.from("private_settings").select("value").eq("key", "vapid_private").maybeSingle(),
      ]);
      return { pub: a?.value || "", priv: b?.value || "" };
    };
    let keys = await loadKeys();
    if (body.action === "init") {
      if (!keys.pub || !keys.priv) {
        const kp = await crypto.subtle.generateKey({ name: "ECDSA", namedCurve: "P-256" }, true, ["sign"]);
        const jwk = await crypto.subtle.exportKey("jwk", kp.privateKey);
        const raw = new Uint8Array(65);
        raw[0] = 4;
        raw.set(Uint8Array.from(atob(jwk.x!.replace(/-/g, "+").replace(/_/g, "/").padEnd(44, "=")), (c) => c.charCodeAt(0)), 1);
        raw.set(Uint8Array.from(atob(jwk.y!.replace(/-/g, "+").replace(/_/g, "/").padEnd(44, "=")), (c) => c.charCodeAt(0)), 33);
        const pub = b64u(raw), priv = jwk.d!;
        await db.from("private_settings").upsert({ key: "vapid_private", value: priv });
        await db.from("site_settings").upsert({ key: "vapid_public", value: pub });
        keys = { pub, priv };
      }
      return json({ public_key: keys.pub });
    }
    if (!keys.pub || !keys.priv) return json({ error: "Push not initialised yet — enable notifications once first" }, 400);
    webpush.setVapidDetails(url, keys.pub, keys.priv);

    const send = async (subs: { endpoint: string; p256dh: string; auth: string }[], payload: unknown) => {
      let sent = 0, removed = 0, failed = 0, lastStatus = 0;
      await Promise.all(subs.map(async (s) => {
        try {
          await webpush.sendNotification({ endpoint: s.endpoint, keys: { p256dh: s.p256dh, auth: s.auth } }, JSON.stringify(payload), { TTL: 3600, urgency: "high" });
          sent++;
        } catch (e) {
          const code = (e as { statusCode?: number }).statusCode || 0;
          lastStatus = code;
          if (code === 404 || code === 410) { await db.from("push_subs").delete().eq("endpoint", s.endpoint); removed++; } else failed++;
        }
      }));
      return { sent, removed, failed, lastStatus };
    };

    if (body.action === "test") {
      const { data: subs } = await db.from("push_subs").select("endpoint,p256dh,auth").eq("user_id", user.id);
      const r = await send(subs || [], { title: "Tech Window", body: "Test notification — chat alerts are working ✓", url: isAdmin ? "/admin/#chat" : "/?chat=1", tag: "tw-test", aud: isAdmin ? "admin" : "user" });
      return json(r);
    }

    if (body.action === "reply") {
      if (!isAdmin) return json({ error: "Admin only" }, 403);
      const id = String(body.message_id || "");
      if (!UUID.test(id)) return json({ error: "Bad message id" }, 400);
      const { data: m } = await db.from("chat_messages").select("id,body,sender,notified,created_at,thread_id").eq("id", id).maybeSingle();
      if (!m || m.sender !== "admin" || m.notified) return json({ skipped: true });
      if (Date.now() - new Date(m.created_at).getTime() > 5 * 60_000) return json({ skipped: true });
      const { data: claimed } = await db.from("chat_messages").update({ notified: true }).eq("id", id).eq("notified", false).select("id");
      if (!claimed || !claimed.length) return json({ skipped: true });
      const { data: th } = await db.from("chat_threads").select("id,user_id").eq("id", m.thread_id).maybeSingle();
      if (!th) return json({ skipped: true });
      const { data: subs } = await db.from("push_subs").select("endpoint,p256dh,auth").eq("user_id", th.user_id);
      const r = await send(subs || [], { title: "Tech Window Support", body: String(m.body).slice(0, 140), url: "/?chat=1", tag: "reply-" + th.id, aud: "user" });
      return json(r);
    }

    if (body.action === "message") {
      const id = String(body.message_id || "");
      if (!UUID.test(id)) return json({ error: "Bad message id" }, 400);
      const { data: m } = await db.from("chat_messages").select("id,body,sender,notified,created_at,thread_id").eq("id", id).maybeSingle();
      if (!m || m.sender !== "user" || m.notified) return json({ skipped: true });
      const { data: th } = await db.from("chat_threads").select("id,user_id").eq("id", m.thread_id).maybeSingle();
      if (!th || th.user_id !== user.id) return json({ error: "Not your message" }, 403);
      if (Date.now() - new Date(m.created_at).getTime() > 5 * 60_000) return json({ skipped: true });
      const { data: claimed } = await db.from("chat_messages").update({ notified: true }).eq("id", id).eq("notified", false).select("id");
      if (!claimed || !claimed.length) return json({ skipped: true });
      const { data: admins } = await db.from("profiles").select("id").eq("role", "admin");
      const { data: subs } = await db.from("push_subs").select("endpoint,p256dh,auth").in("user_id", (admins || []).map((a) => a.id));
      const name = prof?.full_name || prof?.email || "A customer";
      const r = await send(subs || [], { title: "💬 " + name, body: String(m.body).slice(0, 140), url: "/admin/#chat", tag: "chat-" + th.id, aud: "admin" });
      return json(r);
    }
    return json({ error: "Unknown action" }, 400);
  } catch (e) {
    return json({ error: String((e as Error)?.message || e) }, 500);
  }
});
