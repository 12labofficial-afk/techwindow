// Edge Function "razorpay-webhook" — Razorpay calls this after a payment/refund (no browser involved).
// It checks the X-Razorpay-Signature header against the Webhook Secret saved in Admin → Settings,
// then marks the order paid / refunded automatically. Deploy with JWT verification OFF.
import { createClient } from "npm:@supabase/supabase-js@2";

const enc = new TextEncoder();
async function hmacHex(secret: string, msg: string) {
  const k = await crypto.subtle.importKey("raw", enc.encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const s = await crypto.subtle.sign("HMAC", k, enc.encode(msg));
  return [...new Uint8Array(s)].map((b) => b.toString(16).padStart(2, "0")).join("");
}
function safeEq(a: string, b: string) {
  if (a.length !== b.length) return false;
  let r = 0;
  for (let i = 0; i < a.length; i++) r |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return r === 0;
}
const out = (o: unknown, s = 200) => new Response(JSON.stringify(o), { status: s, headers: { "Content-Type": "application/json" } });

Deno.serve(async (req) => {
  if (req.method !== "POST") return out({ error: "POST only" }, 405);
  try {
    const db = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, { auth: { persistSession: false } });
    const raw = await req.text();
    const sig = (req.headers.get("x-razorpay-signature") || "").toLowerCase();
    const { data: s } = await db.from("private_settings").select("value").eq("key", "razorpay_webhook_secret").maybeSingle();
    const secret = s?.value || "";
    if (!secret) return out({ error: "Webhook secret not configured" }, 500);
    if (!sig || !safeEq(await hmacHex(secret, raw), sig)) return out({ error: "Bad signature" }, 400);

    const ev = JSON.parse(raw);
    const type: string = ev.event || "";
    const pe = ev.payload?.payment?.entity;
    if ((type === "payment.captured" || type === "order.paid") && pe?.order_id && pe?.id) {
      if (pe.status && pe.status !== "captured") return out({ ignored: "not captured" });
      const { data, error } = await db.rpc("rzp_confirm", { p_rz_order: pe.order_id, p_rz_payment: pe.id, p_amount: pe.amount });
      if (error) return out({ ignored: error.message }); // e.g. amount mismatch: do not make Razorpay retry forever
      return out({ ok: true, order: data });
    }
    if (type === "refund.processed" || type === "refund.created") {
      const re = ev.payload?.refund?.entity;
      if (type === "refund.processed" && re?.payment_id) {
        const { data } = await db.rpc("rzp_refund", { p_rz_payment: re.payment_id, p_amount: re.amount });
        return out({ ok: true, order: data });
      }
    }
    return out({ ignored: type });
  } catch (e) {
    return out({ error: String((e as Error)?.message || e) }, 500);
  }
});
