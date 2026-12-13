# Deploying on a home server

The app runs as one container. You provide Postgres and a reverse proxy that terminates TLS; DNS
(e.g. Cloudflare) points the hostname at the server's LAN address, so nothing is reachable from
outside your network.

```
browser ──https──> reverse proxy (TLS) ──http──> news-tracker :8080 ──> Postgres
```

## 1. Database

Create a database and user on your Postgres (version 15 or later):

```sql
CREATE USER newstracker WITH PASSWORD '...';
CREATE DATABASE newstracker OWNER newstracker;
```

The app creates and upgrades its own tables (Flyway) on startup.

## 2. Configure

```sh
git clone <repo> news-tracker && cd news-tracker
cp .env.example .env
docker compose -f compose.prod.yaml build
docker compose -f compose.prod.yaml run --rm -it app hash-password   # prints APP_PASSWORD_HASH='...'
```

Edit `.env`: database settings, `APP_USERNAME`, the `APP_PASSWORD_HASH` line exactly as printed
(single quotes included), and API keys. `FINNHUB_API_KEY` is needed for symbol search;
`COMPANIES_HOUSE_API_KEY` is optional (without it, Companies House filings are skipped).

If the proxy runs on a **different machine**, set `APP_BIND` to this server's LAN IP. If it runs on
the **same machine but in Docker**, either set `APP_BIND=172.17.0.1` (the Docker bridge address) or
attach the app to the proxy's network instead of publishing a port.

## 3. Run

```sh
docker compose -f compose.prod.yaml up -d
docker compose -f compose.prod.yaml logs -f app     # watch the first start and ingestion
docker compose -f compose.prod.yaml ps              # health shows "healthy" once ready
```

Updating: `git pull && docker compose -f compose.prod.yaml up -d --build`.

## 4. Reverse proxy

Requirements:

- Forward `X-Forwarded-For` and `X-Forwarded-Proto` (most proxies do by default). The app trusts these
  headers from private addresses (10/8, 172.16/12, 192.168/16, 127/8), so it knows the request was
  HTTPS and logs the real client address. Login lockout is per client address, so this matters.
- **Do not buffer** `/api/feed/stream` (server-sent events for the live ticker), and allow long-lived
  connections. The app sends a keep-alive every 25 seconds and sets `X-Accel-Buffering: no`.

nginx:

```nginx
server {
    listen 443 ssl;
    server_name news.example.home;
    # ssl_certificate / ssl_certificate_key ...

    location / {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }

    location /api/feed/stream {
        proxy_pass http://127.0.0.1:8080;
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

Caddy (streams SSE without extra settings):

```caddy
news.example.home {
    reverse_proxy 127.0.0.1:8080
}
```

Nginx Proxy Manager: add a proxy host to the app, and under *Advanced* add
`proxy_buffering off; proxy_read_timeout 1h;`.

## 5. DNS and certificates (Cloudflare)

- Create an `A` record for the hostname pointing at the server's **LAN** IP, set to **DNS only**
  (grey cloud). Cloudflare's proxy (orange cloud) cannot reach a private address.
- Because the server is not reachable from the internet, Let's Encrypt's HTTP challenge will fail.
  Use the **DNS-01** challenge with a Cloudflare API token (Zone → DNS → Edit) in your proxy
  (Caddy's `cloudflare` DNS module, NPM's "DNS challenge", certbot's `dns-cloudflare` plugin, ...).
- Some routers block DNS answers that point at private addresses ("DNS rebinding protection"). If
  the name does not resolve at home, allow the domain in the router or use a local DNS override.

## 6. Backups

Everything (watchlist, holdings, stored news) is in Postgres. For example, nightly:

```sh
pg_dump -Fc -h db-host -U newstracker newstracker > /backups/newstracker-$(date +%F).dump
```

## Settings reference

| Variable | Default | Meaning |
|---|---|---|
| `APP_AUTH_ENABLED` | `true` | Single-user login. `false` disables login and CSRF (trusted networks only). |
| `APP_USERNAME`, `APP_PASSWORD_HASH` | – | Login; hash from `hash-password`. |
| `SESSION_TIMEOUT` | `14d` | How long a login lasts. Sessions are in memory: a restart signs you out. |
| `SESSION_COOKIE_SECURE` | `true` (prod compose) | HTTPS-only session cookie. |
| `APP_BIND`, `APP_PORT` | `127.0.0.1`, `8080` | Where the container's port is published. |
| `INGEST_ENABLED` | `true` | Background fetching of news and filings. |
| `FINNHUB_API_KEY` | – | Symbol search (all markets); news and quotes for US companies. |
| `COMPANIES_HOUSE_API_KEY` | – | Companies House filings for UK companies. |
| `EDGAR_USER_AGENT` | – | Contact string the SEC requires (US filings). |

After five failed logins from one address, logins from it are refused for 15 minutes.
