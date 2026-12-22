// Edge Function "course-video" — the only place that ever talks to Cloudflare R2.
// R2 credentials live only here (as Supabase secrets), never in the browser or the app.
//   action "sign":        buyer/admin -> a ~4-minute presigned GET URL for one lesson's video
//                          (only if this user is admin or has a PAID order for that course)
//   action "upload-url":  admin only  -> a short presigned PUT URL to upload a new lesson video
//   action "delete-object": admin only -> deletes the R2 object for a lesson being removed
// R2 has zero egress fees, unlike Supabase Storage, which is why video streaming lives here.
import { createClient } from "npm:@supabase/supabase-js@2";
import { deleteR2Object, presignR2, r2ConfigFromEnv } from "./r2.ts";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const json = (o: unknown, s = 200) =>
  new Response(JSON.stringify(o), { status: s, headers: { ...cors, "Content-Type": "application/json" } });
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

    const { data: prof } = await db.from("profiles").select("role").eq("id", user.id).maybeSingle();
    const isAdmin = prof?.role === "admin";
    const body = await req.json().catch(() => ({}));
    const r2 = r2ConfigFromEnv();

    if (body.action === "sign") {
      const lessonId = String(body.lesson_id || "");
      if (!UUID.test(lessonId)) return json({ error: "Bad lesson id" }, 400);
      const { data: lesson } = await db.from("course_lessons").select("id,product_id,storage_path").eq("id", lessonId).maybeSingle();
      if (!lesson) return json({ error: "Lesson not found" }, 404);
      if (!isAdmin) {
        const { data: owns } = await db
          .from("order_items").select("id, orders!inner(user_id,status)")
          .eq("product_id", lesson.product_id).eq("orders.user_id", user.id).eq("orders.status", "paid").limit(1);
        if (!owns || owns.length === 0) return json({ error: "Aapne is course ka payment nahi kiya hai." }, 403);
      }
      const url = await presignR2(r2, "GET", lesson.storage_path, 240);
      return json({ url });
    }

    if (body.action === "upload-url") {
      if (!isAdmin) return json({ error: "Admin only" }, 403);
      const productId = String(body.product_id || "");
      if (!UUID.test(productId)) return json({ error: "Bad product id" }, 400);
      const filename = String(body.filename || "video.mp4").replace(/[^\w.\-]/g, "_");
      const storagePath = `${productId}/${Date.now()}-${filename}`;
      const url = await presignR2(r2, "PUT", storagePath, 600);
      return json({ url, storage_path: storagePath });
    }

    if (body.action === "delete-object") {
      if (!isAdmin) return json({ error: "Admin only" }, 403);
      const path = String(body.storage_path || "");
      if (!path) return json({ error: "Bad path" }, 400);
      await deleteR2Object(r2, path);
      return json({ ok: true });
    }

    return json({ error: "Unknown action" }, 400);
  } catch (e) {
    return json({ error: String((e as Error)?.message || e) }, 500);
  }
});
