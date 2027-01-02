// Edge Function "site-icon" — finds a site's logo and mirrors it into the public "avatars" bucket, so the
// home page never hotlinks a third-party host. Tries, in order: the page's own <link rel="icon"> tags
// (best first), /apple-touch-icon.png, /favicon.ico, then Google's favicon service. A site can declare
// an icon that does not exist (autodraft.in does), so every candidate must actually return an image.
import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "jsr:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const json = (o: unknown, s = 200) =>
  new Response(JSON.stringify(o), { status: s, headers: { ...cors, "Content-Type": "application/json" } });
const UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36";

function declaredIcons(html: string): string[] {
  const links = [...html.matchAll(/<link\b[^>]*>/gi)].map((m) => m[0]).filter((l) => /rel=["'][^"']*icon[^"']*["']/i.test(l));
  const href = (l: string) => (l.match(/href=["']([^"']+)["']/i) || [])[1];
  const score = (l: string) => {
    let s = 0;
    if (/rel=["'][^"']*apple-touch-icon/i.test(l)) s += 30;
    if (/type=["']image\/png["']/i.test(l) || /\.png(\?|$)/i.test(href(l) || "")) s += 20;
    if (/\.ico(\?|$)/i.test(href(l) || "")) s -= 10;
    const sizes = (l.match(/sizes=["'](\d+)x\d+["']/i) || [])[1];
    if (sizes) s += Math.min(Number(sizes), 256) / 10;
    return s;
  };
  return links.sort((a, b) => score(b) - score(a)).map(href).filter(Boolean) as string[];
}

async function candidates(pageUrl: string): Promise<string[]> {
  const u = new URL(pageUrl);
  let declared: string[] = [];
  try {
    const res = await fetch(u.toString(), { headers: { "User-Agent": UA }, signal: AbortSignal.timeout(8000) });
    if (res.ok) declared = declaredIcons(await res.text()).map((h) => new URL(h, res.url || u).toString());
  } catch {
    // fall through to the default paths below
  }
  return [...new Set([
    ...declared,
    `${u.origin}/apple-touch-icon.png`,
    `${u.origin}/favicon.ico`,
    `https://www.google.com/s2/favicons?domain=${u.hostname}&sz=128`,
  ])];
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response(null, { status: 204, headers: cors });
  if (req.method !== "POST") return json({ error: "POST only" }, 405);
  try {
    const body = await req.json().catch(() => ({}));
    const link = String(body.link || "");
    if (!/^https?:\/\//i.test(link)) return json({ error: "Bad link" }, 400);
    const host = new URL(link).host;

    for (const url of (await candidates(link)).slice(0, 8)) {
      try {
        const res = await fetch(url, { headers: { "User-Agent": UA }, signal: AbortSignal.timeout(8000) });
        const ct = res.headers.get("content-type") || "";
        if (!res.ok || !ct.startsWith("image/")) continue;
        const bytes = new Uint8Array(await res.arrayBuffer());
        if (bytes.byteLength < 20) continue;
        const ext = ct.includes("png") ? "png" : ct.includes("svg") ? "svg" : ct.includes("jpeg") ? "jpg" : "ico";
        const supabase = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
        const path = `tools/${host}.${ext}`;
        const { error } = await supabase.storage.from("avatars").upload(path, bytes, { contentType: ct, upsert: true });
        if (error) return json({ error: error.message }, 500);
        return json({ icon: `${Deno.env.get("SUPABASE_URL")}/storage/v1/object/public/avatars/${path}` });
      } catch {
        // try the next candidate
      }
    }
    return json({ error: "No icon found for this site" }, 404);
  } catch (e) {
    return json({ error: String((e as Error)?.message || e) }, 400);
  }
});
