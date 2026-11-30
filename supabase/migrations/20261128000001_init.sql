-- Co-helper initial schema (plan > Database), CH-03.
--
-- families: one per parent. devices: the parent's phone, which authenticates with a token whose
-- SHA-256 is stored. members: family phones running the app in family mode. actions: the
-- append-only, hash-chained log that the dashboard and the family read.
--
-- Only the Edge Functions touch these tables, with the service role key, which bypasses row level
-- security. RLS is on for every table and no policy is defined, so the anon and authenticated
-- keys can read and write nothing.
--
-- Apply once: `supabase db push`, or paste this whole file into the dashboard's SQL editor.

create extension if not exists pgcrypto;

create table public.families (
  id uuid primary key default gen_random_uuid(),
  parent_name text not null,
  home_language text not null
    check (home_language in ('hi', 'en', 'bn', 'ta', 'te', 'mr', 'gu', 'kn', 'ml', 'pa', 'or')),
  pair_code text unique not null,
  view_key text unique not null,
  spending_cap_inr int not null default 1500,
  created_at timestamptz default now()
);

create table public.devices (
  id uuid primary key default gen_random_uuid(),
  family_id uuid not null references public.families (id) on delete cascade,
  token_hash text unique not null,
  name text not null,
  last_seen_at timestamptz,
  created_at timestamptz default now()
);

create table public.members (
  id uuid primary key default gen_random_uuid(),
  family_id uuid not null references public.families (id) on delete cascade,
  display_name text not null,
  member_token_hash text unique not null,
  fcm_token text,
  created_at timestamptz default now(),
  updated_at timestamptz default now()
);

-- family_id has no foreign key, so deleting a family leaves its log in place.
create table public.actions (
  id bigserial primary key,
  family_id uuid not null,
  device_id uuid,
  seq int not null,
  event_id text not null,
  task_id text,
  kind text not null check (kind in (
    'task_started', 'task_step', 'confirmation_asked', 'confirmation_given', 'confirmation_denied',
    'action_blocked', 'task_done', 'task_failed', 'task_stopped', 'reminder_fired', 'reminder_taken',
    'reminder_missed', 'scam_flagged', 'setup_changed'
  )),
  risk text not null check (risk in ('none', 'low', 'high')),
  summary_en text not null,
  summary_parent text,
  parent_language text not null,
  payload jsonb not null default '{}',
  client_ts text,
  server_ts text not null,
  prev_hash text not null,
  hash text not null,
  created_at timestamptz default now(),
  unique (family_id, seq),
  unique (family_id, event_id)
);

-- The log is append-only: any UPDATE or DELETE statement on actions fails, whatever role runs it.
-- Removing rows takes the table owner switching this trigger off first.
create function public.actions_append_only()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  raise exception 'actions is append-only';
end;
$$;

create trigger actions_append_only
  before update or delete on public.actions
  for each statement
  execute function public.actions_append_only();

alter table public.families enable row level security;
alter table public.devices enable row level security;
alter table public.members enable row level security;
alter table public.actions enable row level security;
