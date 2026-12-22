-- =====================================================================
-- Tech Window — Supabase schema
-- Already applied to the live project. Re-run only on a fresh/empty project (SQL Editor → New query)
-- Safe to re-run on an empty project. (Re-running creates duplicate seed rows.)
-- =====================================================================
create extension if not exists pgcrypto;

-- ---------- profiles (one row per Google user) ----------
create table public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  email text,
  full_name text,
  avatar_url text,
  role text not null default 'user' check (role in ('user','admin')),
  access text not null default 'active' check (access in ('active','restricted','banned','deleted')),
  access_reason text,
  access_at timestamptz,
  created_at timestamptz not null default now()
);

create or replace function public.is_admin() returns boolean
language sql security definer stable set search_path = public as $$
  select exists (select 1 from public.profiles where id = auth.uid() and role = 'admin');
$$;

create or replace function public.handle_new_user() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  insert into public.profiles (id, email, full_name, avatar_url)
  values (new.id, new.email,
          coalesce(new.raw_user_meta_data->>'full_name', new.raw_user_meta_data->>'name'),
          coalesce(new.raw_user_meta_data->>'avatar_url', new.raw_user_meta_data->>'picture'))
  on conflict (id) do nothing;
  return new;
end $$;
create trigger on_auth_user_created after insert on auth.users
  for each row execute function public.handle_new_user();

-- ---------- catalog ----------
create table public.products (
  id uuid primary key default gen_random_uuid(),
  title text not null,
  category text not null default 'General',
  label text default '',
  description text default '',
  points text[] not null default '{}',
  image_url text default '',
  original_price integer not null default 0 check (original_price >= 0),
  price integer not null check (price >= 0),
  popularity integer not null default 0,
  is_new boolean not null default false,
  is_active boolean not null default true,
  sort_order integer not null default 0,
  created_at timestamptz not null default now()
);

-- private download / access link, visible only to admin and to buyers with a PAID order
create table public.product_files (
  product_id uuid primary key references public.products(id) on delete cascade,
  url text not null
);

create table public.testimonials (
  id uuid primary key default gen_random_uuid(),
  name text not null,
  source text default 'YouTube',
  body text not null,
  is_active boolean not null default true,
  sort_order integer not null default 0,
  created_at timestamptz not null default now()
);

create table public.banners (
  id uuid primary key default gen_random_uuid(),
  image_url text not null,
  link_url text default '',
  title text default '',
  is_active boolean not null default true,
  sort_order integer not null default 0,
  created_at timestamptz not null default now()
);

create table public.site_settings (
  key text primary key,
  value text not null default ''
);

-- ---------- orders / payments ----------
create table public.orders (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete restrict,
  total integer not null,
  status text not null default 'pending' check (status in ('pending','paid','cancelled','refunded')),
  created_at timestamptz not null default now()
);
create table public.order_items (
  id uuid primary key default gen_random_uuid(),
  order_id uuid not null references public.orders(id) on delete cascade,
  product_id uuid references public.products(id) on delete set null,
  title text not null,           -- snapshot, so history survives product edits/deletes
  price integer not null
);
create table public.payments (
  id uuid primary key default gen_random_uuid(),
  order_id uuid not null references public.orders(id) on delete cascade,
  user_id uuid not null references public.profiles(id) on delete restrict,
  amount integer not null,
  provider text not null default 'manual',
  status text not null default 'pending' check (status in ('pending','success','failed','refunded')),
  txn_ref text default '',
  created_at timestamptz not null default now(),
  paid_at timestamptz
);
create index on public.orders (user_id, created_at desc);
create index on public.order_items (order_id);
create index on public.order_items (product_id);
create index on public.payments (order_id);
create index on public.payments (user_id);

-- ---------- Row Level Security ----------
alter table public.profiles      enable row level security;
alter table public.products      enable row level security;
alter table public.product_files enable row level security;
alter table public.testimonials  enable row level security;
alter table public.banners       enable row level security;
alter table public.site_settings enable row level security;
alter table public.orders        enable row level security;
alter table public.order_items   enable row level security;
alter table public.payments      enable row level security;

-- profiles: read own (or all if admin). No client-side writes except admin (role changes).
create policy "profiles read own/admin" on public.profiles for select using (id = (select auth.uid()) or public.is_admin());
-- no client-side writes to profiles: role / access changes go through admin_set_role / admin_set_access (below)
revoke update, insert, delete on public.profiles from anon, authenticated;

-- catalog: public read of active items, admin full control
create policy "products public read" on public.products for select using (is_active or public.is_admin());
create policy "products admin write" on public.products for all using (public.is_admin()) with check (public.is_admin());

create policy "files buyer/admin read" on public.product_files for select using (
  public.is_admin() or exists (
    select 1 from public.order_items oi join public.orders o on o.id = oi.order_id
    where oi.product_id = product_files.product_id and o.user_id = (select auth.uid()) and o.status = 'paid')
);
create policy "files admin write" on public.product_files for all using (public.is_admin()) with check (public.is_admin());

create policy "testimonials public read" on public.testimonials for select using (is_active or public.is_admin());
create policy "banners public read" on public.banners for select using (is_active or public.is_admin());
create policy "banners admin write" on public.banners for all using (public.is_admin()) with check (public.is_admin());
create policy "testimonials admin write" on public.testimonials for all using (public.is_admin()) with check (public.is_admin());

create policy "settings public read" on public.site_settings for select using (true);
create policy "settings admin write" on public.site_settings for all using (public.is_admin()) with check (public.is_admin());

-- orders / items / payments: owner or admin can read; ALL writes go through the functions below
create policy "orders read own/admin" on public.orders for select using (user_id = (select auth.uid()) or public.is_admin());
create policy "items read own/admin"  on public.order_items for select using (
  public.is_admin() or exists (select 1 from public.orders o where o.id = order_id and o.user_id = (select auth.uid())));
create policy "payments read own/admin" on public.payments for select using (user_id = (select auth.uid()) or public.is_admin());

-- ---------- order functions (prices are computed on the server, never trusted from the browser) ----------
create or replace function public.place_order(p_ids uuid[]) returns uuid
language plpgsql security definer set search_path = public as $$
declare v_uid uuid := auth.uid(); v_total integer; v_order uuid; v_n integer;
begin
  if v_uid is null then raise exception 'Login required'; end if;
  if public.my_access() <> 'active' then raise exception 'Your account is restricted - purchases are disabled. Please contact support.'; end if;
  if (select count(*) from public.orders where user_id = v_uid and status = 'pending') >= 10 then
    raise exception 'Too many unpaid orders - please complete or wait for earlier ones to be confirmed';
  end if;
  select coalesce(sum(p.price),0), count(*) into v_total, v_n
  from public.products p
  where p.id = any(p_ids) and p.is_active
    and not exists (select 1 from public.order_items oi join public.orders o on o.id = oi.order_id
                    where oi.product_id = p.id and o.user_id = v_uid and o.status = 'paid');
  if v_n = 0 then raise exception 'Nothing to order (inactive or already purchased)'; end if;
  insert into public.orders(user_id, total) values (v_uid, v_total) returning id into v_order;
  insert into public.order_items(order_id, product_id, title, price)
    select v_order, p.id, p.title, p.price from public.products p
    where p.id = any(p_ids) and p.is_active
      and not exists (select 1 from public.order_items oi join public.orders o on o.id = oi.order_id
                      where oi.product_id = p.id and o.user_id = v_uid and o.status = 'paid');
  insert into public.payments(order_id, user_id, amount, provider, status) values (v_order, v_uid, v_total, 'manual', 'pending');
  return v_order;
end $$;

create or replace function public.submit_payment_ref(p_order uuid, p_ref text) returns void
language plpgsql security definer set search_path = public as $$
begin
  update public.payments set txn_ref = left(coalesce(p_ref,''), 120)
  where order_id = p_order and user_id = auth.uid() and status = 'pending';
end $$;

create or replace function public.admin_set_order_status(p_order uuid, p_status text) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not public.is_admin() then raise exception 'Admin only'; end if;
  if p_status not in ('pending','paid','cancelled','refunded') then raise exception 'Bad status'; end if;
  update public.orders set status = p_status where id = p_order;
  update public.payments set
    status  = case p_status when 'paid' then 'success' when 'refunded' then 'refunded' when 'cancelled' then 'failed' else 'pending' end,
    paid_at = case when p_status = 'paid' then now() else null end
  where order_id = p_order;
end $$;

-- Seminar: a single special "product" (category = 'Seminar', excluded from the shop) shown as a big banner on
-- the home page below the YouTube video. Price 0 = free (claim_free unlocks instantly); price > 0 = paid
-- (unlocked the normal way, through place_order + Razorpay, same as any other product).
create or replace function public.claim_free(p_id uuid) returns uuid
language plpgsql security definer set search_path = public as $$
declare v_uid uuid := auth.uid(); v_price integer; v_title text; v_order uuid;
begin
  if v_uid is null then raise exception 'Login required'; end if;
  if public.my_access() <> 'active' then raise exception 'Your account is restricted - purchases are disabled. Please contact support.'; end if;
  select price, title into v_price, v_title from public.products where id = p_id and is_active;
  if not found then raise exception 'Not found'; end if;
  if v_price <> 0 then raise exception 'This item is not free'; end if;
  select o.id into v_order from public.order_items oi join public.orders o on o.id = oi.order_id
    where oi.product_id = p_id and o.user_id = v_uid and o.status = 'paid' limit 1;
  if v_order is not null then return v_order; end if;
  insert into public.orders(user_id, total, status) values (v_uid, 0, 'paid') returning id into v_order;
  insert into public.order_items(order_id, product_id, title, price) values (v_order, p_id, v_title, 0);
  insert into public.payments(order_id, user_id, amount, provider, status, paid_at) values (v_order, v_uid, 0, 'free', 'success', now());
  return v_order;
end $$;

revoke execute on function public.handle_new_user()                  from public, anon, authenticated;
revoke execute on function public.place_order(uuid[])                from public, anon;
revoke execute on function public.submit_payment_ref(uuid, text)     from public, anon;
revoke execute on function public.admin_set_order_status(uuid, text) from public, anon;
revoke execute on function public.claim_free(uuid)                   from public, anon;
grant  execute on function public.place_order(uuid[])                to authenticated;
grant  execute on function public.submit_payment_ref(uuid, text)     to authenticated;
grant  execute on function public.admin_set_order_status(uuid, text) to authenticated;
grant  execute on function public.claim_free(uuid)                   to authenticated;

-- ---------- storage bucket for product images ----------
insert into storage.buckets (id, name, public) values ('product-images', 'product-images', true) on conflict (id) do nothing;
-- (public bucket: images are served by URL without a SELECT policy, which also prevents listing)
create policy "images admin insert" on storage.objects for insert with check (bucket_id = 'product-images' and public.is_admin());
create policy "images admin update" on storage.objects for update using (bucket_id = 'product-images' and public.is_admin());
create policy "images admin delete" on storage.objects for delete using (bucket_id = 'product-images' and public.is_admin());

-- ---------- secure course-video streaming (native app) ----------
-- Private bucket: never served by a plain URL. The native app gets a short-lived signed URL,
-- minted on demand by Supabase Storage itself, only for a user with a paid order for that course.
insert into storage.buckets (id, name, public, file_size_limit)
values ('course-videos', 'course-videos', false, 2147483648)
on conflict (id) do update set public = false, file_size_limit = 2147483648;

-- one product (category = 'Courses') can have many lesson videos
create table public.course_lessons (
  id uuid primary key default gen_random_uuid(),
  product_id uuid not null references public.products(id) on delete cascade,
  title text not null default '',
  storage_path text not null,   -- object path inside course-videos, e.g. '<product_id>/01-intro.mp4'
  sort_order integer not null default 0,
  created_at timestamptz not null default now()
);
create index course_lessons_product_idx on public.course_lessons(product_id, sort_order);
alter table public.course_lessons enable row level security;

create policy "lessons buyer/admin read" on public.course_lessons for select using (
  public.is_admin() or exists (
    select 1 from public.order_items oi join public.orders o on o.id = oi.order_id
    where oi.product_id = course_lessons.product_id and o.user_id = (select auth.uid()) and o.status = 'paid')
);
create policy "lessons admin write" on public.course_lessons for all using (public.is_admin()) with check (public.is_admin());
revoke all on public.course_lessons from anon;
grant  all on public.course_lessons to authenticated; -- RLS above still restricts writes to admin

-- storage.objects RLS for course-videos: same "paid order" rule, matched by the
-- <product_id>/... folder prefix in the object path
create policy "course videos admin all" on storage.objects for all
  using (bucket_id = 'course-videos' and public.is_admin())
  with check (bucket_id = 'course-videos' and public.is_admin());
create policy "course videos buyer read" on storage.objects for select using (
  bucket_id = 'course-videos' and exists (
    select 1 from public.order_items oi join public.orders o on o.id = oi.order_id
    where o.user_id = auth.uid() and o.status = 'paid'
      and oi.product_id::text = (storage.foldername(name))[1])
);

-- native app: list of courses the logged-in user has actually paid for
create or replace function public.my_courses() returns setof public.products
language sql security definer set search_path = public stable as $$
  select p.* from public.products p
  where p.category = 'Courses' and exists (
    select 1 from public.order_items oi join public.orders o on o.id = oi.order_id
    where oi.product_id = p.id and o.user_id = auth.uid() and o.status = 'paid')
  order by p.sort_order;
$$;
revoke execute on function public.my_courses() from public, anon;
grant  execute on function public.my_courses() to authenticated;

-- ---------- make YOURSELF admin (after you have logged in once with Google) ----------
-- update public.profiles set role = 'admin' where email = 'YOUR_GMAIL@gmail.com';

-- ===== Seed data (current site content). Edit later from the Admin panel. =====
insert into public.products(title,category,label,description,points,image_url,original_price,price,popularity,is_new,sort_order) values('Complete 2D Animation Online Course','Courses','Complete','',array['Mobile Based Learning','Step by Step Classes','Chromatoons, SaralToons, AutoDraft AI & More'],'https://techwindow.in/wp-content/uploads/2025/11/20251121_174336-768x430.jpg',1999,999,95,true,0);
insert into public.products(title,category,label,description,points,image_url,original_price,price,popularity,is_new,sort_order) values('All in One 2D Animation Sample Pack','Sample Pack','All in One','',array['Characters (100+)','Backgrounds (100+)','Props & PNG Materials','Green Screen & Project Files'],'',999,199,90,true,1);
insert into public.products(title,category,label,description,points,image_url,original_price,price,popularity,is_new,sort_order) values('100+ Premium Shop Backgrounds HD','Backgrounds','100+ Premium','',array['100+ High Quality Backgrounds','2D Animation Ready','Green Screen & Full HD'],'https://techwindow.in/wp-content/uploads/2026/07/0kuM-1024x576.png',999,99,88,false,2);
insert into public.products(title,category,label,description,points,image_url,original_price,price,popularity,is_new,sort_order) values('100+ Premium City Backgrounds HD','Backgrounds','100+ Premium','',array['100+ High Quality Backgrounds','2D Animation Ready','Green Screen & Full HD'],'https://techwindow.in/wp-content/uploads/2026/07/file_00000000ebdc8211a96634f33f021e08-1024x576.png',999,99,80,false,3);
insert into public.products(title,category,label,description,points,image_url,original_price,price,popularity,is_new,sort_order) values('100+ Premium Jungle & Caves Backgrounds HD','Backgrounds','100+ Premium','',array['100+ High Quality Backgrounds','2D Animation Ready','Green Screen & Full HD'],'https://techwindow.in/wp-content/uploads/2026/07/GHA-1024x577.png',999,99,70,false,4);
insert into public.products(title,category,label,description,points,image_url,original_price,price,popularity,is_new,sort_order) values('100+ Premium Royal Backgrounds HD','Backgrounds','100+ Premium','',array['100+ High Quality Backgrounds','2D Animation Ready','Green Screen & Full HD'],'https://techwindow.in/wp-content/uploads/2026/07/file_0000000091548208a6417662c658a8ea-1024x576.png',999,99,66,false,5);
insert into public.products(title,category,label,description,points,image_url,original_price,price,popularity,is_new,sort_order) values('350+ Premium Horror Backgrounds HD','Backgrounds','350+ Premium','',array['350+ High Quality Backgrounds','2D Animation Ready','Green Screen & Full HD'],'https://techwindow.in/wp-content/uploads/2026/07/Wp-p-1024x540.png',3499,349,75,false,6);
insert into public.products(title,category,label,description,points,image_url,original_price,price,popularity,is_new,sort_order) values('Bablu | Premium Royal Character Pack (4 Poses)','Characters','Bablu | Premium','',array['4 Different Poses','High Quality 2D Character','Transparent PNG + Project File'],'https://techwindow.in/wp-content/uploads/2026/08/20260810_125837-1024x573.jpg',1999,199,85,true,7);
insert into public.products(title,category,label,description,points,image_url,original_price,price,popularity,is_new,sort_order) values('Bansi | Premium Character Pack (4 Poses)','Characters','Bansi | Premium','',array['4 Different Poses','High Quality 2D Character','Transparent PNG + Project File'],'https://techwindow.in/wp-content/uploads/2026/09/IMG_20260913_220117-1024x576.jpg',1999,199,60,true,8);
insert into public.products(title,category,label,description,points,image_url,original_price,price,popularity,is_new,sort_order) values('Banwari Kaka | Premium Character Pack (4 Poses)','Characters','Banwari | Premium','',array['4 Different Poses','High Quality 2D Character','Transparent PNG + Project File'],'https://techwindow.in/wp-content/uploads/2026/08/20260810_125837-1024x573.jpg',1999,199,58,false,9);
insert into public.products(title,category,label,description,points,image_url,original_price,price,popularity,is_new,sort_order) values('Bapan Da | Premium Bengali Character (4 Poses)','Characters','Bapan | Premium','',array['4 Different Poses','High Quality 2D Character','Transparent PNG + Project File'],'https://techwindow.in/wp-content/uploads/2026/09/IMG_20260924_020802-1024x576.jpg',1999,199,55,true,10);
insert into public.products(title,category,label,description,points,image_url,original_price,price,popularity,is_new,sort_order) values('Basanti | Premium Character Pack (4 Poses)','Characters','Basanti | Premium','',array['4 Different Poses','High Quality 2D Character','Transparent PNG + Project File'],'https://techwindow.in/wp-content/uploads/2026/09/aIMG_20260924_020836-1024x576.jpg',1999,199,52,true,11);
insert into public.products(title,category,label,description,points,image_url,original_price,price,popularity,is_new,sort_order) values('BHOLA | Premium Character Pack (4 Poses)','Characters','Bhola | Premium','',array['4 Different Poses','High Quality 2D Character','Transparent PNG + Project File'],'https://techwindow.in/wp-content/uploads/2026/08/20260808_171110-1024x573.jpg',1999,199,50,false,12);
insert into public.products(title,category,label,description,points,image_url,original_price,price,popularity,is_new,sort_order) values('Animate CC Complete Course','Courses','Complete','',array['Adobe Animate CC from scratch','Step by Step Classes','Project Files Included'],'https://techwindow.in/wp-content/uploads/2025/11/20251121_171303-768x430.jpg',2999,1499,62,false,13);
insert into public.testimonials(name,source,body,sort_order) values('Toonix Craft','YouTube','TechWindow ka 2D animation course amazing hai! Simple lessons ki wajah se maine sirf kuch hafton mein apna pehla animation bana liya.',0);
insert into public.testimonials(name,source,body,sort_order) values('Sunday Toons','YouTube','TechWindow’s 2D animation course is a game changer! The lessons are clear, hands-on, and fun. I created my first animated short in just 3 weeks.',1);
insert into public.testimonials(name,source,body,sort_order) values('RkR Moral Cartoon','YouTube','I’ve taken many online courses, but TechWindow stands out. The mentors are truly helpful and the content is beginner-friendly yet powerful.',2);
insert into public.testimonials(name,source,body,sort_order) values('Hiba Moral Story','YouTube','Loved the practical approach of the classes. The course helped me build a solid foundation in animation and storytelling. Highly recommended!',3);
insert into public.site_settings(key,value) values('hero_video_url','https://youtu.be/6trwE-6_ijw') on conflict (key) do nothing;
insert into public.site_settings(key,value) values('hero_badge','The Animation Zone') on conflict (key) do nothing;
insert into public.site_settings(key,value) values('hero_title','Create **2D Animation** faster with premium assets') on conflict (key) do nothing;
insert into public.site_settings(key,value) values('hero_text','Backgrounds, characters, green screens, sample packs and complete Hindi courses for ChromaToons, SaralToons, AutoDraft AI & Adobe Animate.') on conflict (key) do nothing;
insert into public.site_settings(key,value) values('payment_note','Pay via UPI, then paste your transaction / UTR number on your order. Your access unlocks after the admin confirms the payment.') on conflict (key) do nothing;
insert into public.site_settings(key,value) values('upi_id','') on conflict (key) do nothing;
insert into public.site_settings(key,value) values('whatsapp','') on conflict (key) do nothing;
insert into public.site_settings(key,value) values('yt_channel_id','') on conflict (key) do nothing;
insert into public.site_settings(key,value) values('yt_handle','') on conflict (key) do nothing;
insert into public.site_settings(key,value) values('yt_api_key','') on conflict (key) do nothing;
insert into public.site_settings(key,value) values('social_facebook','') on conflict (key) do nothing;
insert into public.site_settings(key,value) values('social_instagram','') on conflict (key) do nothing;
insert into public.site_settings(key,value) values('social_youtube','') on conflict (key) do nothing;
insert into public.site_settings(key,value) values('social_x','') on conflict (key) do nothing;
insert into public.site_settings(key,value) values('social_whatsapp','') on conflict (key) do nothing;
insert into public.site_settings(key,value) values('social_telegram','') on conflict (key) do nothing;
insert into public.site_settings(key,value) values('footer_text','© Tech Window 2025 · The Animation Zone') on conflict (key) do nothing;

-- ---------- Razorpay (automatic online payments) ----------
alter table public.payments add column if not exists razorpay_order_id text;
alter table public.payments add column if not exists razorpay_payment_id text;
create unique index if not exists payments_rzp_order_uq on public.payments (razorpay_order_id) where razorpay_order_id is not null;
create unique index if not exists payments_rzp_payment_uq on public.payments (razorpay_payment_id) where razorpay_payment_id is not null;

-- private, write-only (from the admin panel) secrets; never readable by the browser
create table if not exists public.private_settings (key text primary key, value text not null default '');
alter table public.private_settings enable row level security;
revoke all on public.private_settings from anon, authenticated;

create or replace function public.admin_set_secret(p_key text, p_value text) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not public.is_admin() then raise exception 'Admin only'; end if;
  if p_key not in ('razorpay_key_secret','razorpay_webhook_secret') then raise exception 'Unknown key'; end if;
  if coalesce(trim(p_value),'') = '' then delete from public.private_settings where key = p_key;
  else insert into public.private_settings(key,value) values (p_key, trim(p_value))
       on conflict (key) do update set value = excluded.value; end if;
end $$;

create or replace function public.admin_secret_status() returns jsonb
language plpgsql security definer set search_path = public as $$
begin
  if not public.is_admin() then raise exception 'Admin only'; end if;
  return jsonb_build_object(
    'razorpay_key_secret', exists(select 1 from public.private_settings where key='razorpay_key_secret' and value<>''),
    'razorpay_webhook_secret', exists(select 1 from public.private_settings where key='razorpay_webhook_secret' and value<>''));
end $$;

-- called only by the Edge Functions (service role)
create or replace function public.rzp_confirm(p_rz_order text, p_rz_payment text, p_amount integer) returns uuid
language plpgsql security definer set search_path = public as $$
declare v_pay public.payments;
begin
  select * into v_pay from public.payments where razorpay_order_id = p_rz_order for update;
  if not found then return null; end if;
  if p_amount is not null and p_amount <> v_pay.amount * 100 then raise exception 'Amount mismatch'; end if;
  if v_pay.status = 'refunded' then return v_pay.order_id; end if;
  update public.payments set status='success', paid_at=coalesce(paid_at, now()), txn_ref=p_rz_payment, razorpay_payment_id=p_rz_payment, provider='razorpay'
   where id = v_pay.id;
  update public.orders set status='paid' where id = v_pay.order_id and status in ('pending','cancelled');
  return v_pay.order_id;
end $$;

create or replace function public.rzp_refund(p_rz_payment text, p_amount integer) returns uuid
language plpgsql security definer set search_path = public as $$
declare v_pay public.payments;
begin
  select * into v_pay from public.payments where razorpay_payment_id = p_rz_payment for update;
  if not found then return null; end if;
  if p_amount is not null and p_amount < v_pay.amount * 100 then return v_pay.order_id; end if;
  update public.payments set status='refunded' where id = v_pay.id;
  update public.orders set status='refunded' where id = v_pay.order_id;
  return v_pay.order_id;
end $$;

revoke execute on function public.rzp_confirm(text,text,integer) from public, anon, authenticated;
revoke execute on function public.rzp_refund(text,integer)       from public, anon, authenticated;
grant  execute on function public.rzp_confirm(text,text,integer) to service_role;
grant  execute on function public.rzp_refund(text,integer)       to service_role;
revoke execute on function public.admin_set_secret(text,text) from public, anon;
revoke execute on function public.admin_secret_status()       from public, anon;
grant  execute on function public.admin_set_secret(text,text) to authenticated;
grant  execute on function public.admin_secret_status()       to authenticated;

insert into public.site_settings(key,value) values ('razorpay_enabled','0'),('razorpay_key_id','') on conflict (key) do nothing;

-- ---------- Live chat + admin push alerts ----------
create table if not exists public.chat_threads (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null unique references public.profiles(id) on delete cascade,
  last_message text default '',
  last_at timestamptz not null default now(),
  unread_admin integer not null default 0,
  unread_user integer not null default 0,
  created_at timestamptz not null default now()
);
create table if not exists public.chat_messages (
  id uuid primary key default gen_random_uuid(),
  thread_id uuid not null references public.chat_threads(id) on delete cascade,
  sender text not null check (sender in ('user','admin')),
  body text not null check (char_length(body) between 1 and 1000),
  notified boolean not null default false,
  created_at timestamptz not null default now()
);
create index if not exists chat_messages_thread_idx on public.chat_messages (thread_id, created_at);
create index if not exists chat_threads_last_idx on public.chat_threads (last_at desc);
create table if not exists public.push_subs (
  endpoint text primary key,
  user_id uuid not null references public.profiles(id) on delete cascade,
  p256dh text not null, auth text not null,
  created_at timestamptz not null default now()
);
alter table public.chat_threads enable row level security;
alter table public.chat_messages enable row level security;
alter table public.push_subs enable row level security;
create policy "chat threads read" on public.chat_threads for select using (user_id = auth.uid() or public.is_admin());
create policy "chat messages read" on public.chat_messages for select using (
  exists (select 1 from public.chat_threads t where t.id = thread_id and (t.user_id = auth.uid() or public.is_admin())));
revoke all on public.push_subs from anon, authenticated;

create or replace function public.chat_send(p_body text) returns uuid
language plpgsql security definer set search_path = public as $$
declare v_uid uuid := auth.uid(); v_body text := left(trim(coalesce(p_body,'')), 1000); v_thread uuid; v_msg uuid;
begin
  if v_uid is null then raise exception 'Login required'; end if;
  if public.my_access() = 'banned' then raise exception 'Your account has been suspended.'; end if;
  if v_body = '' then raise exception 'Empty message'; end if;
  select id into v_thread from public.chat_threads where user_id = v_uid;
  if v_thread is null then insert into public.chat_threads(user_id) values (v_uid) returning id into v_thread; end if;
  if (select count(*) from public.chat_messages where thread_id = v_thread and sender='user' and created_at > now() - interval '1 minute') >= 10 then
    raise exception 'Too many messages - please wait a minute';
  end if;
  insert into public.chat_messages(thread_id, sender, body) values (v_thread, 'user', v_body) returning id into v_msg;
  update public.chat_threads set last_message = left(v_body,120), last_at = now(), unread_admin = unread_admin + 1 where id = v_thread;
  return v_msg;
end $$;

create or replace function public.admin_chat_send(p_thread uuid, p_body text) returns uuid
language plpgsql security definer set search_path = public as $$
declare v_body text := left(trim(coalesce(p_body,'')), 1000); v_msg uuid;
begin
  if not public.is_admin() then raise exception 'Admin only'; end if;
  if v_body = '' then raise exception 'Empty message'; end if;
  if not exists (select 1 from public.chat_threads where id = p_thread) then raise exception 'Thread not found'; end if;
  insert into public.chat_messages(thread_id, sender, body) values (p_thread, 'admin', v_body) returning id into v_msg;
  update public.chat_threads set last_message = left('Support: '||v_body,120), last_at = now(), unread_user = unread_user + 1, unread_admin = 0 where id = p_thread;
  return v_msg;
end $$;

create or replace function public.chat_mark_read(p_thread uuid) returns void
language plpgsql security definer set search_path = public as $$
begin
  if public.is_admin() then update public.chat_threads set unread_admin = 0 where id = p_thread;
  else update public.chat_threads set unread_user = 0 where id = p_thread and user_id = auth.uid(); end if;
end $$;

create or replace function public.save_push_sub(p_endpoint text, p_p256dh text, p_auth text) returns void
language plpgsql security definer set search_path = public as $$
begin
  if auth.uid() is null then raise exception 'Login required'; end if;
  if length(coalesce(p_endpoint,'')) < 10 or length(p_endpoint) > 1000 or p_endpoint !~ '^https://' then raise exception 'Bad endpoint'; end if;
  insert into public.push_subs(endpoint, user_id, p256dh, auth) values (p_endpoint, auth.uid(), p_p256dh, p_auth)
  on conflict (endpoint) do update set user_id = excluded.user_id, p256dh = excluded.p256dh, auth = excluded.auth;
  delete from public.push_subs where user_id = auth.uid() and endpoint not in (
    select endpoint from public.push_subs where user_id = auth.uid() order by created_at desc limit 5);
end $$;

create or replace function public.delete_push_sub(p_endpoint text) returns void
language plpgsql security definer set search_path = public as $$
begin
  if auth.uid() is null then raise exception 'Login required'; end if;
  delete from public.push_subs where endpoint = p_endpoint and (user_id = auth.uid() or public.is_admin());
end $$;

revoke execute on function public.chat_send(text), public.admin_chat_send(uuid,text), public.chat_mark_read(uuid), public.save_push_sub(text,text,text), public.delete_push_sub(text) from public, anon;
grant  execute on function public.chat_send(text), public.admin_chat_send(uuid,text), public.chat_mark_read(uuid), public.save_push_sub(text,text,text), public.delete_push_sub(text) to authenticated;
alter publication supabase_realtime add table public.chat_messages, public.chat_threads;


-- ---------- user management (admin): roles, restrict / ban, purchase summary ----------
create or replace function public.my_access() returns text
language sql security definer stable set search_path = public as $$
  select coalesce((select access from public.profiles where id = auth.uid()), 'active');
$$;

create or replace function public.admin_set_role(p_user uuid, p_role text) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not public.is_admin() then raise exception 'Admin only'; end if;
  if p_role not in ('user','admin') then raise exception 'Bad role'; end if;
  if p_user = auth.uid() and p_role <> 'admin' then raise exception 'You cannot remove your own admin rights'; end if;
  if p_role = 'admin' and exists (select 1 from public.profiles where id = p_user and access = 'banned') then
    raise exception 'Unban this user before making them admin'; end if;
  update public.profiles set role = p_role where id = p_user;
  if not found then raise exception 'User not found'; end if;
end $$;

create or replace function public.admin_set_access(p_user uuid, p_access text, p_reason text default null) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not public.is_admin() then raise exception 'Admin only'; end if;
  if p_access not in ('active','restricted','banned') then raise exception 'Bad access level'; end if;
  if p_user = auth.uid() then raise exception 'You cannot restrict your own account'; end if;
  if p_access <> 'active' and exists (select 1 from public.profiles where id = p_user and role = 'admin') then
    raise exception 'Remove admin rights first, then restrict this user'; end if;
  update public.profiles set access = p_access,
    access_reason = case when p_access = 'active' then null else left(nullif(trim(coalesce(p_reason,'')),''),300) end,
    access_at = case when p_access = 'active' then null else now() end
  where id = p_user;
  if not found then raise exception 'User not found'; end if;
end $$;

create or replace function public.admin_user_summary() returns table(user_id uuid, orders bigint, paid bigint, spent bigint, last_order timestamptz)
language plpgsql security definer stable set search_path = public as $$
begin
  if not public.is_admin() then raise exception 'Admin only'; end if;
  return query select o.user_id, count(*), count(*) filter (where o.status='paid'),
    coalesce(sum(o.total) filter (where o.status='paid'),0)::bigint, max(o.created_at)
  from public.orders o group by o.user_id;
end $$;

revoke execute on function public.admin_set_role(uuid,text), public.admin_set_access(uuid,text,text), public.admin_user_summary(), public.my_access() from public, anon;
grant  execute on function public.admin_set_role(uuid,text), public.admin_set_access(uuid,text,text), public.admin_user_summary(), public.my_access() to authenticated;


-- Hardening: clients never write orders/payments/chat/profiles directly (RPCs only);
-- anon has no write; nobody gets TRUNCATE/REFERENCES/TRIGGER.
revoke truncate, references, trigger on all tables in schema public from anon, authenticated;
revoke insert, update, delete on all tables in schema public from anon;
revoke insert, update, delete on orders, order_items, payments, chat_threads, chat_messages, profiles from authenticated;
update storage.buckets set file_size_limit = 52428800 where id='product-images';
