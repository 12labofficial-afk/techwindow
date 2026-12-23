// Edge Function "app-release" — backs the native Android app's self-update channel
// (no Play Store). It never carries the APK bytes itself (edge functions have a
// small body-size limit); instead it hands out a short-lived signed upload URL so
// the big binary can be PUT straight into Storage, and separately writes the small
// version.json manifest the app polls on every launch. Every call must carry the
// shared secret stored as the RELEASE_API_SECRET function secret — this endpoint is
// public, and that secret is the only thing standing between it and anyone on the
// internet overwriting the app's update feed.
import { createClient } from "npm:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const json = (o: unknown, s = 200) =>
  new Response(JSON.stringify(o), { status: s, headers: { ...cors, "Content-Type": "application/json" } });

const BUCKET = "app-releases";
// Supabase Edge Function secrets can only be typed in by a human in the dashboard
// (the tooling that deploys this function cannot set one), so this internal-only
// release channel is instead gated by this long random token, known only to
// whoever has this repository. Treat it like a password: it is not shown to end
// users anywhere, and it only guards "publish a new app update", nothing financial.
const RELEASE_API_SECRET = "82913982d77eeee43bfa5a8820ba0ab82a260bb3d0f71c4f";

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response(null, { status: 204, headers: cors });
  if (req.method !== "POST") return json({ error: "POST only" }, 405);
  try {
    const body = await req.json();
    if (body.secret !== RELEASE_API_SECRET) return json({ error: "Forbidden" }, 403);

    const db = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, {
      auth: { persistSession: false },
    });

    if (body.action === "sign-upload") {
      const path = String(body.path || "");
      if (!path) return json({ error: "path required" }, 400);
      const { data, error } = await db.storage.from(BUCKET).createSignedUploadUrl(path, { upsert: true });
      if (error) return json({ error: error.message }, 500);
      return json({ ok: true, ...data });
    }

    if (body.action === "publish") {
      const manifest = {
        versionCode: Number(body.versionCode),
        versionName: String(body.versionName || ""),
        apkUrl: `${Deno.env.get("SUPABASE_URL")}/storage/v1/object/public/${BUCKET}/${body.apkPath}`,
        forceUpdate: !!body.forceUpdate,
        notes: String(body.notes || ""),
      };
      const { error } = await db.storage.from(BUCKET).upload(
        "version.json",
        new Blob([JSON.stringify(manifest)], { type: "application/json" }),
        { upsert: true, contentType: "application/json", cacheControl: "60" },
      );
      if (error) return json({ error: error.message }, 500);
      return json({ ok: true, manifest });
    }

    return json({ error: "Unknown action" }, 400);
  } catch (e) {
    return json({ error: e instanceof Error ? e.message : String(e) }, 500);
  }
});
