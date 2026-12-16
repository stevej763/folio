# Deploying on a home server

The app runs as one container, defined in `compose.yaml` (the default compose file, so no `-f` is
needed). You provide Postgres and an nginx reverse proxy on another machine that terminates TLS; DNS
(e.g. Cloudflare) points the hostname at the proxy's LAN address, so nothing is reachable from outside
your network.

```
browser ──https──> nginx (other machine, TLS) ──http──> this server :APP_PORT ──> Folio ──> Postgres
```

## 1. Database

Create a database and user on your Postgres (version 15 or later):

```sql
CREATE USER folio WITH PASSWORD '...';
CREATE DATABASE folio OWNER folio;
```

The app creates and upgrades its own tables (Flyway) on startup.

## 2. Configure

```sh
git clone <repo> folio && cd folio
cp .env.example .env
docker compose build
```

Edit `.env`:

- database settings (`DB_URL`, `DB_USER`, `DB_PASSWORD`)
- `APP_USERNAME` and `APP_DEFAULT_PASSWORD`: your first-login credentials, anything you like. Both
  are required; the app will not start without them. See *First sign-in* below.
- `APP_PORT`: the port published on this server's network interfaces (default 8080). nginx forwards
  to `http://<this-server-LAN-IP>:<APP_PORT>`.
- API keys. `FINNHUB_API_KEY` is needed for symbol search; `COMPANIES_HOUSE_API_KEY` is optional
  (without it, Companies House filings are skipped).
- Optional: `SMTP_HOST`, `SMTP_USERNAME`, `SMTP_PASSWORD` (and `MAIL_FROM`, `APP_URL`) for the
  emails. See *Emails* below.

### Firewall

The port is reachable from your whole LAN, which also means a device could skip nginx and talk to the
app over plain HTTP. Allow only the proxy, e.g. with ufw:

```sh
sudo ufw allow from <proxy-LAN-IP> to any port 8080 proto tcp
sudo ufw deny 8080/tcp
```

Docker publishes ports through its own iptables rules, which can bypass ufw. If the deny has no
effect, add the rule to the `DOCKER-USER` chain instead, or firewall on your router.

## Existing deployment: one-time rename from `newstracker`

This is a one-time migration for an existing deployment. It causes app downtime while the database
is copied. Keep the old database and backup until the new deployment has been verified.

1. Stop the old app:

   ```sh
   docker compose -p newstracker stop app
   ```

2. Back up the existing database:

   ```sh
   pg_dump -Fc -h db-host -U newstracker newstracker > /backups/newstracker-pre-folio.dump
   ```

3. On Postgres, create the new role and database. Use the same secure password that you will put in
   `.env`:

   ```sql
   CREATE ROLE folio LOGIN PASSWORD '...';
   CREATE DATABASE folio OWNER folio;
   ```

   Restore the backup into the new database as the new owner:

   ```sh
   pg_restore -h db-host -U folio -d folio --no-owner --no-acl /backups/newstracker-pre-folio.dump
   ```

4. Update `.env` to use the new database and role:

   ```dotenv
   DB_URL=jdbc:postgresql://db-host:5432/folio
   DB_USER=folio
   DB_PASSWORD=<the-password-for-the-folio-role>
   ```

5. Remove the stopped old Compose project (do not add `-v`), then start Folio under the new project
   name:

   ```sh
   docker compose -p newstracker down
   docker compose up -d --build
   ```

   The production Compose project changes from `newstracker` to `folio`; removing the old app
   container first avoids leaving two projects competing for `APP_PORT`. Postgres is external to
   Compose and is not removed by these commands.

## 3. Run

```sh
docker compose up -d
docker compose logs -f app     # watch the first start and ingestion
docker compose ps              # health shows "healthy" once ready
```

Updating: `git pull && docker compose up -d --build`.

### First sign-in

On first start no permanent password is stored yet. Open the site and sign in with `APP_USERNAME`
and `APP_DEFAULT_PASSWORD`: that only gets you past the login screen. The app takes you straight to
setting your permanent password, before showing anything else. It is stored as a bcrypt hash in the `app_user` table, and
from then on `APP_DEFAULT_PASSWORD` no longer signs in. Do this straight after the first start.

You can change the password later from the Account page (click your username).

## 4. Reverse proxy

Requirements:

- Forward `X-Forwarded-For` and `X-Forwarded-Proto`. The app trusts these headers from private
  addresses (10/8, 172.16/12, 192.168/16, 127/8), which includes a proxy elsewhere on your LAN. That
  way it knows the request was HTTPS (so the secure session cookie is set) and sees the real client
  address (login lockout is per address). It is also why the firewall rule above matters: only the
  proxy should be able to send those headers.
- **Do not buffer** `/api/feed/stream` (server-sent events for the live ticker), and allow long-lived
  connections. The app sends a keep-alive every 25 seconds and sets `X-Accel-Buffering: no`.

nginx (on the proxy machine; replace 192.168.1.20 with this server's LAN IP and 8080 with `APP_PORT`):

```nginx
server {
    listen 443 ssl;
    server_name folio.example.home;
    # ssl_certificate / ssl_certificate_key ...

    location / {
        proxy_pass http://192.168.1.20:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }

    location /api/feed/stream {
        proxy_pass http://192.168.1.20:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_http_version 1.1;
        proxy_set_header Connection "";
        proxy_buffering off;
        proxy_read_timeout 1h;
    }
}
```

If you use Nginx Proxy Manager rather than hand-written config: point the proxy host at this
server's IP and `APP_PORT`, and under *Advanced* add `proxy_buffering off; proxy_read_timeout 1h;`.

## 5. DNS and certificates (Cloudflare)

- Create an `A` record for the hostname pointing at the **proxy's LAN** IP, set to **DNS only**
  (grey cloud). Cloudflare's proxy (orange cloud) cannot reach a private address.
- Because the server is not reachable from the internet, Let's Encrypt's HTTP challenge will fail.
  Use the **DNS-01** challenge with a Cloudflare API token (Zone → DNS → Edit) in your proxy
  (certbot's `dns-cloudflare` plugin, or NPM's "DNS challenge").
- Some routers block DNS answers that point at private addresses ("DNS rebinding protection"). If
  the name does not resolve at home, allow the domain in the router or use a local DNS override.

## 6. Keeping an eye on it

The **Status** page (top navigation) shows each news and filings source: whether it is working,
paused after being rate-limited, or switched off for lack of an API key, what its last run found,
and which companies are failing and why. It also shows what is stored, the clean-up policy, and the
list of blocked publishers (add one there, or with *Block* on any article in the feed).

### Filing summaries

Folio can put a two or three sentence AI summary under each RNS announcement for companies you own or
watch (Claude Haiku 5.5, about $0.40 per 1,000 filings). SEC and Companies House filings, routine
notices and PDF-only announcements get none. To switch it on:

1. Create a Claude API key at <https://platform.claude.com> and, there, set a monthly spend limit
   ($5 is plenty).
2. Set `ANTHROPIC_API_KEY` and `CLAUDE_SUMMARIES_ENABLED=true` in `.env`, then
   `docker compose up -d`.

The last 7 days of announcements are summarised first. The text of each announcement (public) is sent
to Anthropic. The app stops at 100 filings or 500,000 tokens a day, and pauses until the next day if
the account runs out of credit. The Status page's *Summaries* block shows the queue, today's use and
the last error. Summaries can be wrong, so check the announcement before acting on one.

### News triage

Claude can also judge each news article against the company it matched, and group reports of the same
story. The feed shows a story once, with the other reports folded under it, and puts its rating under each
judged item with a sparkle icon ("AI generated" on hover): mainly about the company, affects it, only a passing mention, or
not about it. The last two are hidden unless you tick "Show off-topic news" under Filters (and dimmed when shown; "Kept only" always shows them), and news still in the queue has a small sparkle-and-clock icon ("Waiting for AI rating" on hover). To
switch it on, set `ANTHROPIC_API_KEY` and `CLAUDE_TRIAGE_ENABLED=true` in `.env`, then
`docker compose up -d`. It doesn't need filing summaries to be on.

Every 10 minutes, new articles from the last 2 days go to Anthropic in batches: company name, headlines,
publishers and the first 200 characters of each extract (all public). Near-identical headlines are
grouped without being sent. It stops at 600,000 tokens a day (at most about $2.50 a month) and pauses
until the next day if the account runs out of credit. The Status page's *News triage* block shows the
queue, today's use and the last error. It can be wrong, so nothing is deleted on its say-so.

### Emails

On weekday mornings Folio can email a summary: the portfolio's value at the last close, the change
since the trading day before (money paid in or out doesn't count as a gain), whether that beat the
FTSE 100, FTSE 250 and S&P 500 over the same two closes, and the three biggest risers and fallers.
It is built from the nightly snapshots, which also save the indices' closes, so it matches the
Performance chart. On a Monday it reports Friday's close.

No email is sent on England and Wales bank holidays, and the day after one compares the last two
trading days. The holidays are fetched from GOV.UK (`https://www.gov.uk/bank-holidays.json`) at
startup and weekly, and stored, so the server needs outbound HTTPS to www.gov.uk. If it can't reach
it, the holidays already stored are used. The Status page shows what is known and has a sync button.

1. Set SMTP in `.env` (see `.env.example`). The server only needs outbound access to the SMTP
   server; nothing has to reach it from outside. With Gmail, use an app password, not your normal
   one.
2. Restart, then on the **Account** page add the recipient, choose the send time (London time,
   default 07:30), switch on the emails you want and click *Send test email*. *Preview* shows the
   picked email in the page without sending it, and works before SMTP is set up.

The daily email goes out once per weekday. If the app is down at the send time, it still sends when
the app comes back, for up to four hours after the send time. A failed send is retried every 15
minutes in that window. A failure shows in the header's status pill and on the Status and Account
pages.

#### Round-ups

Three more emails can be switched on separately. They go out at the same time as the daily one, and
on the same morning as it when the days coincide:

- **Weekly round-up**, Saturday mornings: Friday's close against the previous week's last close.
- **Monthly round-up**, on the 1st: the month against the month before, and against the same month a
  year earlier once there is a year of history.
- **End of year review**, on 1 January: the year against the year before. Money paid in, dividends,
  realised gains and the number of trades come from Trading 212, so they compare whole years from the
  start. The value change needs snapshots, so in the first year it runs from when tracking began. The
  review also has a month-by-month table, the top dividend payers, the yield on cost and an estimate
  of next year's dividends.

The weekly and monthly round-ups show the change net of money paid in, the indices, the biggest risers
and fallers, the best and worst day, any new high, the dividends received, and deposits, withdrawals
and trades. They also list the dividends expected in the coming week or month. Nothing in Folio knows
future dividend dates, so these are estimated from the same dates a year earlier, scaled to the shares
held now, and the email says so. Round-ups still go out on bank holidays. Previewed early, a round-up
covers its period so far.

#### "What happened"

The daily, weekly and monthly emails can carry a short section, labelled *AI generated*, on what
happened to your holdings: a sentence on the day, week or month, then a line or two for each company with
news. It is written by Claude (one request per email) from their filings and headlines.
It says nothing about price moves. To switch it on, set `ANTHROPIC_API_KEY` in `.env`, restart, then
tick *AI Summary* on the Account page and save. It doesn't need filing
summaries or news triage, though it reads better with both: without them it works from filing titles
and unrated headlines.

Sent to Anthropic: the names of the companies you hold, with their filing summaries or titles and
their headlines (at most 40 items). No values, share counts or prices from your portfolio. If there is
no news, or Claude finds none worth telling, the section is a fixed joke saying so. If the request
fails or the reply can't be used, the section is a fixed line saying Claude couldn't write it. The app
log says which happened. It can be wrong, so check before acting on it.

### Metrics

The app serves Prometheus metrics at `http://<this-server-LAN-IP>:<METRICS_PORT>/actuator/prometheus`
(port 9091 by default). Add a scrape job to your Prometheus:

```yaml
scrape_configs:
  - job_name: folio
    metrics_path: /actuator/prometheus
    static_configs:
      - targets: ["192.168.1.20:9091"]
```

The metrics port has **no login**, so allow only the Prometheus host, in the same way as the app port
(see *Firewall*, including the note about Docker bypassing ufw):

```sh
sudo ufw allow from <prometheus-LAN-IP> to any port 9091 proto tcp
sudo ufw deny 9091/tcp
```

Don't forward this port through nginx. Everything under `/actuator` is on it, including the health
check, so `/actuator/health` is no longer served on `APP_PORT`: point any uptime monitor at the
metrics port.

| Metric | Labels | Meaning |
|---|---|---|
| `folio_ingest_fetch_seconds` | `provider`, `outcome` (`success`, `error`, `rate_limited`) | Count and time of fetches: one per company, or one per feed run. |
| `folio_ingest_articles_total` | `provider`, `outcome` (`created`, `duplicate`, `irrelevant`, `blocked`) | Articles retrieved; the outcomes add up to everything fetched. Duplicates are expected, as each fetch overlaps the last. |
| `folio_ingest_filings_total` | `provider`, `outcome` (`created`, `duplicate`) | Filings retrieved. |
| `folio_ingest_feed_fetches_total` | `feed`, `outcome` | Each UK RSS feed: one failing doesn't fail the run. |
| `folio_ingest_last_success_seconds` | `provider` | When it last fetched successfully (epoch seconds). |
| `folio_ingest_provider_enabled`, `_paused` | `provider` | Configured to run; paused after being rate limited. |
| `folio_summary_jobs_total` | `outcome` (`done`, `skipped`, `failed`) | Filing summaries. |
| `folio_summary_queue` | `status` (`pending`, `failed`) | Filings waiting or failed. |
| `folio_summary_paused` | | 1 while the Claude account is out of credit. |
| `folio_triage_articles_total` | `outcome` (`judged`, `matched`, `failed`) | News triage; `matched` were grouped by headline, free. |
| `folio_triage_queue`, `_paused` | | Waiting to be judged; 1 while out of credit. |
| `folio_triage_tokens_today`, `_daily_cap` | | News triage's use against its own daily cap. |
| `folio_claude_request_seconds` | `outcome` | Count and time of Claude API requests. |
| `folio_claude_tokens_total` | `model`, `direction` (`input`, `output`) | Tokens used. |
| `folio_claude_tokens_today`, `_daily_cap` | | Today's use against the daily cap. |
| `folio_email_sends_total` | `kind`, `outcome` (`sent`, `failed`) | Scheduled emails (not test sends). |
| `folio_email_what_happened_total` | `kind` (`daily`, `weekly`, `monthly`), `outcome` (`written`, `nothing`, `failed`) | "What happened" paragraphs, including for previews and test sends; a remembered reply isn't counted again. |
| `folio_trading212_sync_total` | `type` (`holdings`, `orders`, `dividends`, `transactions`), `outcome` | Trading 212 syncs. |
| `folio_trading212_sync_last_success_seconds` | `type` | Since the last restart. |
| `http_client_requests_seconds` | `client_name` (the API's host), `status`, `uri`, `method` | Every outbound API call except Claude's. |

The usual JVM, process, database pool, incoming request (`http_server_requests_seconds`), scheduled
task and log level metrics are there too. Counters start again from zero when the app restarts.

A Grafana dashboard for summaries, triage, Claude usage, the emails and Trading 212 is in
[grafana/folio-summaries-email-trading212.json](grafana/folio-summaries-email-trading212.json):
import it and pick your Prometheus data source.

Some queries to start with:

```promql
# New articles per provider over the last day
sum by (provider) (increase(folio_ingest_articles_total{outcome="created"}[1d]))

# Failing fetches per provider
sum by (provider) (rate(folio_ingest_fetch_seconds_count{outcome!="success"}[15m]))

# Enabled providers with no successful fetch for 12 hours
(time() - folio_ingest_last_success_seconds > 12 * 3600) and on (provider) folio_ingest_provider_enabled == 1

# Outbound API errors by host and status
sum by (client_name, status) (increase(http_client_requests_seconds_count{status!~"2.."}[1h]))
```

## 7. Backups

Everything (watchlist, holdings, stored news) is in Postgres. For example, nightly:

```sh
pg_dump -Fc -h db-host -U folio folio > /backups/folio-$(date +%F).dump
```

## Settings reference

| Variable | Default | Meaning |
|---|---|---|
| `APP_USERNAME` | – | Required. The login name (login is always on). |
| `APP_DEFAULT_PASSWORD` | – | Required. Gets past the login screen on first start to set your permanent password; unusable once one is stored. |
| `SESSION_TIMEOUT` | `14d` | How long a login lasts. Sessions are in memory: a restart signs you out. |
| `APP_PORT` | `8080` | Port published on this server's network interfaces. |
| `METRICS_PORT` | `9091` | Port published for Prometheus metrics and the health check. No login: firewall it. |
| `INGEST_ENABLED` | `true` | On unless set to `false`, so leave it unset in normal use. Turns all the background jobs on or off: fetching news and filings, the Trading 212 sync, the nightly portfolio and index snapshot (00:05 London), the weekly bank holiday sync and the start-up company type lookup. With it off the app only serves what is already stored. Emails and article retention still run. |
| `ARTICLE_RETENTION_MONTHS` | `6` | Articles older than this are deleted nightly (03:30 London) unless marked *Keep*. Filings are kept. |
| `SMTP_HOST` | – | Optional. SMTP server for the emails; unset turns email off. |
| `SMTP_PORT` | `587` | SMTP port. |
| `SMTP_USERNAME`, `SMTP_PASSWORD` | – | SMTP login (for Gmail, your address and an app password). |
| `SMTP_AUTH`, `SMTP_STARTTLS` | `true` | Set both to `false` for a local server such as Mailpit. |
| `MAIL_FROM` | `SMTP_USERNAME` | The emails' sender address. |
| `APP_URL` | – | Optional. The app's address, for the email's *Open Folio* link. |
| `FINNHUB_API_KEY` | – | Symbol search (all markets); news and quotes for US companies. |
| `COMPANIES_HOUSE_API_KEY` | – | Companies House filings for UK companies. Must be a key for the **Live** environment (a sandbox key gets 401). |
| `MARKETAUX_API_KEY` | – | Optional. Marketaux news with per-company sentiment. Free plan: 25 requests/day, 3 articles each, so it polls hourly with all companies in one request. |
| `GUARDIAN_API_KEY` | – | Optional. Guardian articles searched by company name (free developer key, non-commercial use: 500 calls/day). |
| `ANTHROPIC_API_KEY` | – | Optional. Claude API key for filing summaries, news triage and the emails' "What happened" paragraph. |
| `CLAUDE_SUMMARIES_ENABLED` | `false` | Summarise RNS filings (needs the key). See *Filing summaries*. |
| `CLAUDE_TRIAGE_ENABLED` | `false` | AI relevance and story grouping for news (needs the key). See *News triage*. |
| `T212_ISA_API_KEY`, `T212_ISA_API_SECRET` | – | Optional. Trading 212 Stocks ISA key pair (Settings → API in the T212 app). Owned holdings then sync from T212 every 15 minutes in UK business hours and every 2 hours outside them, and can't be edited by hand; orders and dividends sync hourly (every 6 hours outside business hours). Give the key only the read scopes `account`, `portfolio`, `metadata`, `history:orders` and `history:dividends`, and restrict it to the server's public IP. A missing history scope shows as an error on the Status page; holdings still sync. |
| `EDGAR_USER_AGENT` | `Folio contact@example.com` | Contact string the SEC requires for US filings and the US ticker list. Set a real email: the SEC may block the placeholder. |

After five failed logins from one address, logins from it are refused for 15 minutes.
