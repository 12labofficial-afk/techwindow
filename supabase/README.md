# Tech Window — Supabase setup (10 minutes)

1. **Create project** at https://supabase.com → New project.
2. **SQL Editor → New query** → paste all of `supabase/schema.sql` → Run.
   (Creates tables, security rules (RLS), order functions, image bucket and your current products/reviews/settings.)
3. **Google login:** Supabase → Authentication → Providers → Google → enable.
   - In Google Cloud Console create an *OAuth client (Web)*; set its **Authorized redirect URI** to the URL shown in the Supabase Google provider page.
   - Paste the Google Client ID + Secret into Supabase.
   - Authentication → URL Configuration → set **Site URL** to your website URL and add it (plus `http://localhost:*` if testing) to **Redirect URLs**.
   - Authentication → Providers → **Email: turn OFF** (so nobody can sign up with email/password).
4. **Connect the site:** open `config.js`, fill `SUPABASE_URL` and `SUPABASE_ANON_KEY` (Project Settings → API).
   Never use the `service_role` key here.
5. **Make yourself admin:** open the site, click *Login with Google* once, then in SQL Editor run
   `update public.profiles set role = 'admin' where email = 'YOUR_GMAIL@gmail.com';`
   Now `/admin/` works for you. Other admins can be added from Admin → Users.

## How it works
- **Products, reviews, YouTube video link, payment text, social links** are all edited in `/admin/` — nothing is hard-coded any more
  (`seed.js` is only a fallback copy shown if Supabase is unreachable).
- **Orders:** the buyer's browser calls `place_order()`; the *server* recomputes prices. Each order creates an `orders`, `order_items` and `payments` row.
- **Payments:** currently manual UPI — buyer pays, submits the UTR number, admin presses **Mark paid** in Admin → Orders; that unlocks the product's private link in the buyer's *My Orders*.
  An automatic gateway (Razorpay etc.) needs its own secret keys and a server function — can be added later.

## Razorpay (automatic payments)
1. Edge Functions are in `supabase/functions/` — deploy `razorpay` (JWT verification ON) and `razorpay-webhook` (JWT verification **OFF**).
2. Admin → Settings → Razorpay: paste Key ID, Key Secret, choose a Webhook Secret, tick *Enable*.
3. Razorpay Dashboard → Settings → Webhooks → add the Webhook URL shown in Admin, same secret, events `payment.captured`, `order.paid`, `refund.processed`.

## Live chat + admin notifications
- Customers use the **Help** button (bottom-right); admins reply in **Admin → Live Chat** (realtime).
- Deploy the Edge Function `chat-notify` (JWT verification ON). Then open Admin → Live Chat → **Enable notifications** once per browser/phone: this creates the VAPID keys automatically and subscribes the device.
- iPhone: add the site to the Home Screen first (iOS 16.4+), then enable notifications inside the installed app.

## Customer push alerts (live chat replies)
Logged-in customers can turn on reply alerts from the 🔔 button / strip inside the chat panel. Their device subscription is stored in `push_subs`
(`save_push_sub`, any logged-in user, max 5 devices each). When an admin replies, the site calls the `chat-notify` Edge Function (`action: reply`),
which pushes to that customer's devices only; tapping the notification opens `/?chat=1`. iPhone/iPad needs the site added to the Home Screen (iOS 16.4+).

## User management (Admin -> Users)
Search users, open **Manage** for details + full purchase history, make/remove admin, **Restrict** (can browse + chat, cannot buy) or **Ban** (cannot buy or chat).
All changes go through `admin_set_role` / `admin_set_access` (admin-only, checked on the server): you can't demote/ban yourself, and admins must be demoted before being restricted.
Restricted/banned users see a notice bar on the site; `place_order`, `chat_send` and the `razorpay` function enforce it.
