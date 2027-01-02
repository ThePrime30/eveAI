// NymAsk (formerly eveAI) proxy (Cloudflare Worker).
//
//   POST /v1/chat    {messages, model, web, lang}  ->  text/event-stream
//                    The latest user message may carry one photo: {"role":"user","content":"...","image":"data:image/jpeg;base64,..."}
//                    or OpenAI-style content parts. Photo requests go to a vision model and skip web search.
//   GET  /v1/models  ->  {models:[{id,label,note}]}
//   GET  /health     ->  ok
//
// CORS: the NymAsk web app (https://llc71.github.io/NymAsk/app/) calls /v1/chat and /v1/models from the browser, so
// those answer CORS preflights and carry Access-Control-Allow-Origin for allowed origins only. The web app sends
// the same X-Device-Id (a random ID kept in the browser) and gets exactly the same per-device and per-IP limits.
//
// Privacy: the Worker writes no logs (no console calls; observability is off in wrangler.toml), stores no
// message, and keys rate limits by a SHA-256 hash of the device ID and of the IP, never the raw values.

import { findModel, MODELS, visionRoutes } from "./models";
import { flattenForImage, MAX_IMAGE_CHARS, takeImage } from "./image";
import { firstStream, type LlmEnv } from "./llm";
import { buildMessages, isIdentityQuestion, systemPrompt, trimHistory } from "./prompt";
import { buildQuery, search, type SearchEnv, type Source } from "./search";

export interface Env extends LlmEnv, SearchEnv {
  RL_DEVICE?: RateLimit;
  RL_IP?: RateLimit;
  RL_SEARCH?: RateLimit;
  RL_IMAGE?: RateLimit;
}

const MAX_BODY_BYTES = 96 * 1024;
/** A request with a photo may be this much bigger. */
const MAX_PHOTO_BODY_BYTES = MAX_BODY_BYTES + MAX_IMAGE_CHARS + 1024;
const PHOTO_TOO_LARGE = "Photo too large. Choose a smaller photo.";
const DEVICE_ID = /^[A-Za-z0-9-]{16,64}$/;
const enc = new TextEncoder();

/** Browser origins allowed to call the API (the NymAsk web app). The Android app sends no Origin and needs no CORS. */
export const ALLOWED_ORIGINS = new Set(["https://llc71.github.io"]);
const CORS_PATHS = new Set(["/v1/chat", "/v1/models"]);

export function corsHeaders(origin: string | null): Record<string, string> {
  if (!origin || !ALLOWED_ORIGINS.has(origin)) return {};
  return {
    "Access-Control-Allow-Origin": origin,
    "Access-Control-Expose-Headers": "Retry-After",
    Vary: "Origin",
  };
}

/** Answers a CORS preflight: 204 with the allowed methods/headers for an allowed origin, 403 otherwise. */
export function preflight(req: Request): Response {
  const origin = req.headers.get("Origin");
  if (!origin || !ALLOWED_ORIGINS.has(origin)) return new Response(null, { status: 403, headers: { Vary: "Origin" } });
  return new Response(null, {
    status: 204,
    headers: {
      ...corsHeaders(origin),
      "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
      "Access-Control-Allow-Headers": "Content-Type, X-Device-Id, Accept",
      "Access-Control-Max-Age": "86400",
    },
  });
}

function withCors(res: Response, origin: string | null): Response {
  const h = corsHeaders(origin);
  if (!Object.keys(h).length) return res;
  const out = new Response(res.body, res);
  for (const [k, v] of Object.entries(h)) out.headers.set(k, v);
  return out;
}

export function json(status: number, body: unknown, extra: Record<string, string> = {}): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store", ...extra },
  });
}

export function apiError(status: number, code: string, message: string, extra: Record<string, string> = {}): Response {
  return json(status, { error: { code, message } }, extra);
}

export async function sha256(s: string): Promise<string> {
  const d = await crypto.subtle.digest("SHA-256", enc.encode(s));
  return [...new Uint8Array(d)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

export function sse(event: string, data: unknown): Uint8Array {
  return enc.encode(`event: ${event}\ndata: ${JSON.stringify(data)}\n\n`);
}

async function limited(rl: RateLimit | undefined, key: string): Promise<boolean> {
  if (!rl) return false;
  try {
    return !(await rl.limit({ key })).success;
  } catch {
    return false;
  }
}

/** Joins our events with the upstream SSE body: meta, sources, the model's own chunks, then done (or error). */
export function assemble(head: Uint8Array[], upstream: ReadableStream<Uint8Array>): ReadableStream<Uint8Array> {
  const reader = upstream.getReader();
  let sentHead = false;
  let finished = false;
  return new ReadableStream<Uint8Array>({
    async pull(ctrl) {
      if (!sentHead) {
        sentHead = true;
        for (const h of head) ctrl.enqueue(h);
        return;
      }
      if (finished) return;
      try {
        const { value, done } = await reader.read();
        if (done) {
          finished = true;
          ctrl.enqueue(enc.encode("\n\n"));
          ctrl.enqueue(sse("done", {}));
          ctrl.close();
          return;
        }
        if (value) ctrl.enqueue(value);
      } catch {
        finished = true;
        ctrl.enqueue(enc.encode("\n\n"));
        ctrl.enqueue(sse("error", { code: "upstream_interrupted", message: "The model stopped before finishing." }));
        ctrl.enqueue(sse("done", {}));
        ctrl.close();
      }
    },
    cancel(reason) {
      return reader.cancel(reason);
    },
  });
}

export async function handleChat(req: Request, env: Env, cache?: Cache): Promise<Response> {
  const device = req.headers.get("X-Device-Id") ?? "";
  if (!DEVICE_ID.test(device)) return apiError(400, "bad_device", "Missing or invalid X-Device-Id.");

  const len = Number(req.headers.get("Content-Length") ?? "0");
  if (len > MAX_PHOTO_BODY_BYTES) return apiError(413, "image_too_large", PHOTO_TOO_LARGE);
  const text = await req.text();
  if (text.length > MAX_PHOTO_BODY_BYTES) return apiError(413, "image_too_large", PHOTO_TOO_LARGE);

  const deviceKey = await sha256(`d:${device}`);
  const ipKey = await sha256(`i:${req.headers.get("CF-Connecting-IP") ?? ""}`);
  if ((await limited(env.RL_DEVICE, deviceKey)) || (await limited(env.RL_IP, ipKey))) {
    return apiError(429, "rate_limited", "Too many messages. Wait a minute and try again.", { "Retry-After": "60" });
  }

  let body: { messages?: unknown; model?: unknown; web?: unknown; lang?: unknown };
  try {
    body = JSON.parse(text);
  } catch {
    return apiError(400, "bad_json", "Invalid request.");
  }
  const photo = takeImage(body.messages);
  if (photo.error === "image_too_large") return apiError(413, "image_too_large", PHOTO_TOO_LARGE);
  if (photo.error) return apiError(400, "bad_image", "This photo could not be read. Try another photo.");
  const image = photo.image;
  if (text.length - (image?.length ?? 0) > MAX_BODY_BYTES) return apiError(413, "too_large", "Conversation too long. Start a new chat.");
  if (image && (await limited(env.RL_IMAGE, deviceKey))) {
    return apiError(429, "image_rate_limited", "Too many photos. Wait a minute and try again.", { "Retry-After": "60" });
  }
  const history = trimHistory(image ? flattenForImage(body.messages as unknown[]) : body.messages);
  if (!history.length || history[history.length - 1].role !== "user") return apiError(400, "no_question", "Send a message first.");
  const model = findModel(typeof body.model === "string" ? body.model : undefined);
  const lang = body.lang === "bn" ? "bn" : "en";
  // A photo question is about the photo: no web search (saves the scarce search quota).
  let web = body.web !== false && !image && !isIdentityQuestion(history[history.length - 1].content);

  let sources: Source[] = [];
  let engine = "off";
  let notice: string | undefined;
  if (web) {
    if (await limited(env.RL_SEARCH, deviceKey)) {
      web = false;
      notice = "search_rate_limited";
    } else {
      const q = buildQuery(history);
      const r = await search(q, lang, env, { cache, cacheKey: await sha256(`q:${lang}:${q.toLowerCase()}`) });
      sources = r.sources;
      engine = r.engine;
      if (!sources.length) notice = "search_unavailable";
    }
  }

  const system = systemPrompt(sources, lang, new Date().toISOString().slice(0, 10), notice === "search_unavailable", !!image, isIdentityQuestion(history[history.length - 1].content));
  const country = (req as Request & { cf?: { country?: string } }).cf?.country;
  let started;
  try {
    const routes = image ? visionRoutes(model.id) : model.routes;
    started = await firstStream(routes, (r) => buildMessages(system, history, !!r.foldSystem, image), env, country);
  } catch (e) {
    const status = (e as { status?: number }).status;
    if (status === 429) return apiError(429, "busy", "The free models are busy right now. Try again in a minute.", { "Retry-After": "60" });
    return apiError(502, "upstream_unavailable", "No model is available right now. Try again shortly.");
  }

  const head = [
    sse("meta", { model: model.id, upstream: `${started.route.provider}:${started.route.model}`, search: engine, ...(notice ? { notice } : {}) }),
    sse("sources", sources),
  ];
  return new Response(assemble(head, started.stream), {
    headers: {
      "Content-Type": "text/event-stream; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff",
    },
  });
}

export default {
  async fetch(req: Request, env: Env): Promise<Response> {
    const { pathname } = new URL(req.url);
    if (pathname === "/health" || pathname === "/") return new Response("ok", { headers: { "Cache-Control": "no-store" } });
    if (CORS_PATHS.has(pathname) && req.method === "OPTIONS") return preflight(req);
    return withCors(await route(req, env, pathname), req.headers.get("Origin"));
  },
} satisfies ExportedHandler<Env>;

async function route(req: Request, env: Env, pathname: string): Promise<Response> {
  if (pathname === "/v1/models" && req.method === "GET") {
    return json(200, { models: MODELS.map(({ id, label, note }) => ({ id, label, note })) }, { "Cache-Control": "public, max-age=3600" });
  }
  if (pathname === "/v1/chat") {
    if (req.method !== "POST") return apiError(405, "method", "Use POST.");
    const cache = typeof caches !== "undefined" ? (caches as unknown as { default: Cache }).default : undefined;
    return handleChat(req, env, cache);
  }
  return apiError(404, "not_found", "Not found.");
}
