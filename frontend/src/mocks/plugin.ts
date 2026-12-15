/**
 * Dev-only mock backend for `npm run dev:mock` (vite --mode mock). It is a Vite dev-server middleware,
 * so it never reaches the production build, `npm run dev`, the e2e image or Vitest.
 *
 * Scenarios are per browser: open the app with ?mock=… and/or ?auth=… (see README.md).
 */
import type { IncomingMessage, ServerResponse } from 'node:http'
import type { Plugin } from 'vite'
import type { FeedItem } from '../api/types.ts'
import { COMPANIES, liveItem } from './fixtures.ts'
import { type AuthMode, DEFAULT_SCENARIO, MockApi, type Scenario } from './state.ts'
import { mockNow } from './time.ts'

const COOKIE = 'mock-scenario'
const SLOW_MS = 1500
const AUTH_MODES: AuthMode[] = ['signed-in', 'signed-out', 'first-run']

export function mockApi(options: { auth?: AuthMode } = {}): Plugin {
  const initialAuth = options.auth ?? (process.env.MOCK_AUTH as AuthMode | undefined) ?? 'signed-in'
  const api = new MockApi(AUTH_MODES.includes(initialAuth) ? initialAuth : 'signed-in')
  const stream = new LiveStream(api)

  return {
    name: 'mock-api',
    apply: 'serve',
    configureServer(server) {
      server.middlewares.use((req, res, next) => {
        const url = new URL(req.url ?? '/', 'http://localhost')
        if (url.pathname.startsWith('/__mock/logo/')) return sendLogo(url, res)
        if (url.pathname.startsWith('/api/')) {
          handleApi(api, stream, req, res, url).catch((e) => {
            res.statusCode = 500
            res.end(String(e))
          })
          return
        }
        if (url.searchParams.has('mock') || url.searchParams.has('auth')) {
          return chooseScenario(api, req, res, url)
        }
        next()
      })
      server.config.logger.info(
        '\n  Mock API on. Scenarios: ?mock=empty|error|partial|down, ?mock=slow, ?mock=offline, ' +
          '?auth=signed-in|signed-out|first-run, ?mock=reset\n',
      )
    },
  }
}

function readScenario(req: IncomingMessage): Scenario {
  const raw = (req.headers.cookie ?? '')
    .split('; ')
    .find((c) => c.startsWith(`${COOKIE}=`))
    ?.slice(COOKIE.length + 1)
  const flags = new Set(
    decodeURIComponent(raw ?? '')
      .split(',')
      .filter(Boolean),
  )
  const data = (['empty', 'error', 'partial', 'down'] as const).find((d) => flags.has(d)) ?? 'normal'
  return { ...DEFAULT_SCENARIO, data, slow: flags.has('slow'), offline: flags.has('offline') }
}

/** ?mock=empty,slow sets the scenario cookie (?mock=reset clears it); ?auth=… restarts the mock data. */
function chooseScenario(api: MockApi, req: IncomingMessage, res: ServerResponse, url: URL) {
  const mock = url.searchParams.get('mock')
  const auth = url.searchParams.get('auth') as AuthMode | null
  if (mock !== null) {
    const value = mock === 'reset' || mock === 'normal' ? '' : mock
    res.setHeader('Set-Cookie', `${COOKIE}=${encodeURIComponent(value)}; Path=/; SameSite=Lax`)
  }
  if (auth && AUTH_MODES.includes(auth)) api.reset(auth)
  else if (mock === 'reset') api.reset('signed-in')
  url.searchParams.delete('mock')
  url.searchParams.delete('auth')
  res.statusCode = 302
  res.setHeader('Location', url.pathname + url.search + url.hash)
  res.end()
  void req
}

async function handleApi(api: MockApi, stream: LiveStream, req: IncomingMessage, res: ServerResponse, url: URL) {
  const scenario = readScenario(req)
  // Spring Security issues the CSRF cookie on every response; the client echoes it back.
  res.setHeader('Set-Cookie', 'XSRF-TOKEN=mock-csrf-token; Path=/; SameSite=Lax')

  if (url.pathname === '/api/feed/stream') return stream.subscribe(req, res, scenario)

  const body = await readBody(req)
  if (scenario.slow) await new Promise((r) => setTimeout(r, SLOW_MS))
  const result = api.handle(req.method ?? 'GET', url, body, scenario)
  res.statusCode = result.status
  if (result.body === undefined) return res.end()
  res.setHeader('Content-Type', result.status >= 400 ? 'application/problem+json' : 'application/json')
  res.end(JSON.stringify(result.body))
}

async function readBody(req: IncomingMessage): Promise<unknown> {
  if (req.method === 'GET' || req.method === 'HEAD') return undefined
  const chunks: Buffer[] = []
  for await (const chunk of req) chunks.push(chunk as Buffer)
  const text = Buffer.concat(chunks).toString('utf8')
  if (!text) return undefined
  if ((req.headers['content-type'] ?? '').includes('application/x-www-form-urlencoded'))
    return new URLSearchParams(text)
  try {
    return JSON.parse(text)
  } catch {
    return text
  }
}

/**
 * /api/feed/stream: a "ready" event, then an "item" event every 10–20 seconds, shared by every open tab
 * (so each new item is stored once).
 */
class LiveStream {
  private clients = new Set<ServerResponse>()
  private timer: ReturnType<typeof setTimeout> | undefined
  private count = 0
  private readonly api: MockApi

  constructor(api: MockApi) {
    this.api = api
  }

  subscribe(req: IncomingMessage, res: ServerResponse, scenario: Scenario) {
    if (!this.api.signedIn) {
      res.statusCode = 401
      return res.end()
    }
    if (scenario.offline || scenario.data === 'error' || scenario.data === 'down') {
      res.statusCode = 503
      return res.end()
    }
    res.writeHead(200, { 'Content-Type': 'text/event-stream', 'Cache-Control': 'no-cache', Connection: 'keep-alive' })
    res.write('event: ready\ndata: ok\n\n')
    this.clients.add(res)
    req.on('close', () => {
      this.clients.delete(res)
      if (this.clients.size === 0) {
        clearTimeout(this.timer)
        this.timer = undefined
      }
    })
    if (!this.timer) this.schedule()
  }

  private schedule() {
    this.timer = setTimeout(
      () => {
        const item = liveItem(this.count++, mockNow())
        if (this.api.isTickerWorthy(item)) {
          this.api.addLiveItem(item)
          this.broadcast(item)
        }
        this.schedule()
      },
      10_000 + Math.random() * 10_000,
    )
  }

  private broadcast(item: FeedItem) {
    const message = `event: item\nid: ${item.key}\ndata: ${JSON.stringify(item)}\n\n`
    this.clients.forEach((client) => client.write(message))
  }
}

/** A plain coloured tile standing in for a provider logo (only some companies have one, as in real data). */
function sendLogo(url: URL, res: ServerResponse) {
  const symbol = decodeURIComponent(url.pathname.split('/').pop() ?? '').replace(/\.svg$/, '')
  const company = COMPANIES.find((c) => c.symbol === symbol)
  const colours: Record<string, string> = { 'HSBA.L': '#db0011', 'AZN.L': '#830051', AAPL: '#1d1d1f', MSFT: '#2f6fdb' }
  const letter = (company?.name ?? symbol).charAt(0).toUpperCase()
  res.setHeader('Content-Type', 'image/svg+xml')
  res.end(
    `<svg xmlns="http://www.w3.org/2000/svg" width="64" height="64" viewBox="0 0 64 64">` +
      `<rect width="64" height="64" rx="12" fill="${colours[symbol] ?? '#555'}"/>` +
      `<text x="32" y="42" font-family="sans-serif" font-size="28" font-weight="700" fill="#fff" text-anchor="middle">${letter}</text></svg>`,
  )
}
