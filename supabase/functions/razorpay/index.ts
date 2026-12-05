// Edge Function "razorpay" — called by the logged-in buyer's browser.
//   action "create": creates (or reuses) a Razorpay order for one of the buyer's pending orders
//   action "verify": checks the checkout signature and unlocks the order instantly
// The Razorpay Key Secret lives in public.private_settings (set from Admin → Settings), never in the browser.
import { createClient } from "npm:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const json = (o: unknown, s = 200) =>
  new Response(JSON.stringify(o), { status: s, headers: { ...cors, "Content-Type": "application/json" } });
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
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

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

    const { data: prof } = await db.from("profiles").select("access").eq("id", user.id).maybeSingle();
    const body = await req.json().catch(() => ({}));
    if (body.action === "create" && prof && prof.access !== "active") return json({ error: "Your account is restricted - purchases are disabled. Please contact support." }, 403);
    const orderId = String(body.order_id || "");
    if (!UUID.test(orderId)) return json({ error: "Bad order id" }, 400);

    const [{ data: sec }, { data: set }] = await Promise.all([
      db.from("private_settings").select("key,value"),
      db.from("site_settings").select("key,value").in("key", ["razorpay_key_id", "razorpay_enabled"]),
    ]);
    const S: Record<string, string> = {}, P: Record<string, string> = {};
    (set || []).forEach((r) => (S[r.key] = r.value));
    (sec || []).forEach((r) => (P[r.key] = r.value));
    const keyId = (S.razorpay_key_id || "").trim(), keySecret = P.razorpay_key_secret || "";
    if (S.razorpay_enabled !== "1" || !keyId || !keySecret) return json({ error: "Online payment is not enabled" }, 400);

    const { data: order } = await db.from("orders").select("id,user_id,total,status").eq("id", orderId).maybeSingle();
    if (!order || order.user_id !== user.id) return json({ error: "Order not found" }, 404);
    const { data: pay } = await db.from("payments").select("id,amount,status,razorpay_order_id").eq("order_id", orderId).maybeSingle();
    if (!pay) return json({ error: "Payment record missing" }, 404);

    if (body.action === "create") {
      if (order.status !== "pending") return json({ error: "Order is not pending" }, 400);
      let rzOrder = pay.razorpay_order_id as string | null;
      if (!rzOrder) {
        const res = await fetch("https://api.razorpay.com/v1/orders", {
          method: "POST",
          headers: { Authorization: "Basic " + btoa(keyId + ":" + keySecret), "Content-Type": "application/json" },
          body: JSON.stringify({ amount: order.total * 100, currency: "INR", receipt: order.id, notes: { order_id: order.id } }),
        });
        const j = await res.json().catch(() => ({}));
        if (!res.ok || !j.id) return json({ error: j?.error?.description || "Razorpay order failed" }, 502);
        rzOrder = j.id as string;
        await db.from("payments").update({ razorpay_order_id: rzOrder, provider: "razorpay" }).eq("id", pay.id).is("razorpay_order_id", null);
        const { data: again } = await db.from("payments").select("razorpay_order_id").eq("id", pay.id).single();
        rzOrder = again?.razorpay_order_id || rzOrder;
      }
      return json({
        key_id: keyId, rz_order_id: rzOrder, amount: order.total * 100, currency: "INR",
        email: user.email || "", name: user.user_metadata?.full_name || "",
      });
    }

    if (body.action === "verify") {
      const rzOrder = String(body.razorpay_order_id || ""), rzPay = String(body.razorpay_payment_id || ""), sig = String(body.razorpay_signature || "");
      if (!rzOrder || !rzPay || !sig || rzOrder !== pay.razorpay_order_id) return json({ error: "Bad payment data" }, 400);
      const expect = await hmacHex(keySecret, rzOrder + "|" + rzPay);
      if (!safeEq(expect, sig.toLowerCase())) return json({ error: "Signature mismatch" }, 400);
      const { error } = await db.rpc("rzp_confirm", { p_rz_order: rzOrder, p_rz_payment: rzPay, p_amount: null });
      if (error) return json({ error: error.message }, 500);
      return json({ status: "paid" });
    }
    return json({ error: "Unknown action" }, 400);
  } catch (e) {
    return json({ error: String((e as Error)?.message || e) }, 500);
  }
});
