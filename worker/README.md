# NymAsk — Cloudflare Worker (the NymAsk server, formerly NymAsk)

The NymAsk app sends a question here. The Worker searches the web, puts the best snippets in front of a free
open-weight model on **Cloudflare Workers AI**, and streams the answer back with numbered sources.
**Every API key lives only in Worker secrets.** The app contains no key and never asks its users for one; it only
knows this Worker's URL.

```
app ──POST /v1/chat──▶ Worker ──▶ Tavily (or Brave) search                 → up to 5 snippets
                              └─▶ Cloudflare Workers AI (primary, no key)
                                  → optional fallbacks: Gemini API, OpenRouter :free, Groq (only if their secrets are set)
       ◀── text/event-stream: meta, sources, model chunks, done
```

## Models

Workers AI is the primary provider and needs no API key (it is a binding, `[ai] binding = "AI"` in `wrangler.toml`).
**Auto** tries, in order:

1. `@cf/aisingapore/gemma-sea-lion-v4-27b-it` (Gemma-SEA-LION v4 27B, fast, strong multilingual answers)
2. `@cf/google/gemma-4-26b-a4b-it` (Gemma 4 26B A4B, thinking turned off)
3. `@cf/meta/llama-4-scout-17b-16e-instruct` (Llama 4 Scout)
4. Gemini API / OpenRouter / Groq, only when the matching secret is set.

The app's model picker lists Auto and every model in `src/models.ts`. A model whose provider is not configured falls
back to a Workers AI model, so every choice still answers. Model IDs change often: check them before deploying
(Workers AI `/ai/models/search`, Groq `/openai/v1/models`, OpenRouter `/api/v1/models`, Gemini `models.list`).

## Everything it uses is free

| Piece | Free allowance (checked 2026-12-30) | Needed? |
|---|---|---|
| Cloudflare Workers Free | 100,000 requests/day, 10 ms CPU/request (network waits don't count) | yes |
| Workers AI | 10,000 Neurons/day | yes (primary model, no key) |
| Tavily | 1,000 searches/month, no card | recommended (web search) |
| Brave Search API | $5 credit/month ≈ 1,000 searches, card required | optional |
| Google AI Studio (Gemini API) | Gemma 4 free of charge (see privacy note below) | optional fallback |
| OpenRouter | `:free` models, 20/min, 50/day | optional fallback |
| Groq | free plan, 100 requests/day per model | optional fallback |

These are free tiers with daily or monthly limits. Search is the scarcest part, so the app has a **Web search**
switch and the Worker allows 3 searches per device per minute and caches identical Tavily queries for an hour (the
edge cache works on a custom domain only, not on `*.workers.dev`). When search is unavailable or the quota is used
up, the answer still streams from the model alone and `meta.notice` says why.

## Fair-use limits

Set in `wrangler.toml` (`[[ratelimits]]`, approximate, per Cloudflare location):

- 8 messages per minute per device (`RL_DEVICE`)
- 30 messages per minute per IP (`RL_IP`)
- 3 web searches per minute per device (`RL_SEARCH`)
- 3 photo questions per minute per device (`RL_IMAGE`)

## Deploy

Needs Node 20+ and a free Cloudflare account.

```bash
cd worker
npm install
export WRANGLER_SEND_METRICS=false
npx wrangler login                          # or set CLOUDFLARE_ACCOUNT_ID + CLOUDFLARE_API_TOKEN
npx wrangler secret put TAVILY_API_KEY      # https://app.tavily.com (web search)
# optional:
npx wrangler secret put BRAVE_API_KEY       # https://api-dashboard.search.brave.com
npx wrangler secret put GEMINI_API_KEY      # https://aistudio.google.com/apikey
npx wrangler secret put OPENROUTER_API_KEY  # https://openrouter.ai/keys
npx wrangler secret put GROQ_API_KEY        # https://console.groq.com/keys
npx wrangler deploy
```

`wrangler deploy` prints the URL, for example `https://eveai.<your-subdomain>.workers.dev`. Build the app with it:

```bash
./gradlew assembleRelease -PeveEndpoint=https://eveai.<your-subdomain>.workers.dev
```

The official NymAsk build uses `https://eveai.eveai-app.workers.dev`.

Local run: copy `.dev.vars.example` to `.dev.vars`, fill it, `npx wrangler dev`.
Checks: `npm run typecheck` and `npm test`.

## API

`POST /v1/chat` with headers `Content-Type: application/json` and `X-Device-Id: <random 16–64 chars>`
(the app makes a random ID on first launch; it identifies nothing but the install):

```json
{"model":"auto","web":true,"lang":"en","messages":[{"role":"user","content":"What happened in Dhaka today?"}]}
```

Reply (`text/event-stream`):

```
event: meta
data: {"model":"auto","upstream":"workersai:@cf/aisingapore/gemma-sea-lion-v4-27b-it","search":"tavily"}

event: sources
data: [{"n":1,"title":"…","url":"https://…","snippet":"…"}]

data: {"response":"… [1]"}      ← the model's own stream, passed through
data: [DONE]

event: done
data: {}
```

**Photos.** The latest user message may carry one photo, as `"image":"data:image/jpeg;base64,…"` on the message
or as OpenAI-style content parts (`[{"type":"text","text":"…"},{"type":"image_url","image_url":{"url":"data:…"}}]`).
JPEG, PNG or WebP data URLs only, at most 1,500,000 characters (`413 image_too_large`; malformed: `400 bad_image`;
over the photo limit: `429 image_rate_limited`). A photo question skips web search and goes to a vision model on
Workers AI: Gemma 4 26B A4B (thinking off), then Llama 4 Scout 17B. A photo with no text gets the prompt
"Explain this image and solve any problems in it." Earlier photos in the chat are not re-sent.

Workers AI chunks look like `data: {"response":"…"}`, OpenAI-style providers send
`data: {"choices":[{"delta":{"content":"…"}}]}`; the app reads both. `meta.notice` may be `search_unavailable`
or `search_rate_limited`. Errors before streaming are JSON `{"error":{"code","message"}}` with 400/413/429/502.
`GET /v1/models` lists the models for the picker; edit `src/models.ts` to change them.

## Privacy

- No logs: no `console` calls, `[observability] enabled = false`, `logpush = false`.
- Nothing is stored, photos included: a photo is passed to the model in memory and dropped. Rate limits are keyed by SHA-256 of the device ID and of the IP.
- The question goes to the search engine and the model provider (Cloudflare Workers AI by default).
- If the optional Gemini API fallback is configured: **its free tier lets Google use prompts and answers to improve
  its products (human reviewers may read them)**; the app's privacy notice says so. Gemini's terms allow only paid
  service for apps used in the EEA, Switzerland and the UK, so the Worker never routes those countries
  (from `request.cf.country`) to Gemini, and Gemini API users must be 18+.
- Brave results are never cached (Brave's terms); Tavily results are cached for at most an hour.
