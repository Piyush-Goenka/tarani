-- CH-36. The database scheduler runs every day at 15:30 UTC (21:00 IST).
-- Set the full Edge Function URL as digest_url in Vault. Set cron_secret in Vault
-- to the same value as the function's CRON_SECRET environment variable.
create extension if not exists pg_cron with schema pg_catalog;
create extension if not exists pg_net with schema extensions;

select cron.schedule(
  'daily-digest',
  '30 15 * * *',
  $schedule$
  do $daily_digest$
  declare
    endpoint text;
    cron_secret text;
  begin
    select nullif(btrim(decrypted_secret), '') into endpoint
    from vault.decrypted_secrets where name = 'digest_url';

    select nullif(btrim(decrypted_secret), '') into cron_secret
    from vault.decrypted_secrets where name = 'cron_secret';

    if endpoint is null or cron_secret is null then
      raise exception 'daily-digest requires digest_url and cron_secret in Vault';
    end if;

    perform net.http_post(
      url := endpoint,
      headers := jsonb_build_object('content-type', 'application/json', 'x-cron-secret', cron_secret),
      body := '{}'::jsonb,
      timeout_milliseconds := 60000
    );
  end;
  $daily_digest$;
  $schedule$
);
