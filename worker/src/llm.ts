// Upstream calls. Each returns a streaming SSE body on success, or throws so the next route is tried.
// The Worker never parses the stream: it pipes bytes through, which keeps CPU time near zero.

import type { UpstreamMessage } from "./prompt";
import { GEMINI_PAID_ONLY, type ProviderId, type Route } from "./models";

export interface LlmEnv {
  AI?: Ai;
  GEMINI_API_KEY?: string;
  OPENROUTER_API_KEY?: string;
  GROQ_API_KEY?: string;
  APP_REFERER?: string;
}

export const MAX_OUTPUT_TOKENS = 1500;

const OPENAI_COMPAT: Record<Exclude<ProviderId, "workersai">, { url: string; key: keyof LlmEnv }> = {
  gemini: { url: "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions", key: "GEMINI_API_KEY" },
  openrouter: { url: "https://openrouter.ai/api/v1/chat/completions", key: "OPENROUTER_API_KEY" },
  groq: { url: "https://api.groq.com/openai/v1/chat/completions", key: "GROQ_API_KEY" },
};

export class UpstreamError extends Error {
  constructor(readonly provider: string, readonly status: number) {
    super(`${provider} ${status}`);
  }
}

/** Whether a route can run for this request: the provider has a key/binding, and Gemini's free tier is not used where its terms require paid service. */
export function usable(route: Route, env: LlmEnv, country: string | undefined): boolean {
  if (route.provider === "workersai") return !!env.AI;
  if (route.provider === "gemini" && country && GEMINI_PAID_ONLY.has(country.toUpperCase())) return false;
  return !!env[OPENAI_COMPAT[route.provider].key];
}

export async function callRoute(route: Route, messages: UpstreamMessage[], env: LlmEnv, f: typeof fetch = fetch): Promise<ReadableStream> {
  if (route.provider === "workersai") {
    const out = (await env.AI!.run(route.model as Parameters<Ai["run"]>[0], {
      messages,
      stream: true,
      max_tokens: MAX_OUTPUT_TOKENS,
      ...(route.noThink ? { chat_template_kwargs: { enable_thinking: false } } : {}),
    } as never)) as unknown;
    if (out instanceof ReadableStream) return out;
    throw new UpstreamError("workersai", 502);
  }
  const p = OPENAI_COMPAT[route.provider];
  const headers: Record<string, string> = {
    "Content-Type": "application/json",
    Accept: "text/event-stream",
    Authorization: `Bearer ${env[p.key] as string}`,
  };
  if (route.provider === "openrouter") {
    headers["HTTP-Referer"] = env.APP_REFERER || "https://github.com/ThePrime30/eveAI";
    headers["X-Title"] = "eveAI";
  }
  const r = await f(p.url, {
    method: "POST",
    headers,
    body: JSON.stringify({ model: route.model, messages, stream: true, max_tokens: MAX_OUTPUT_TOKENS, temperature: 0.4 }),
  });
  if (!r.ok || !r.body) {
    await r.body?.cancel().catch(() => {});
    throw new UpstreamError(route.provider, r.status);
  }
  return r.body;
}

/** Tries the routes in order; returns the first stream that starts, with the route that produced it. */
export async function firstStream(
  routes: Route[],
  build: (r: Route) => UpstreamMessage[],
  env: LlmEnv,
  country: string | undefined,
  f: typeof fetch = fetch,
): Promise<{ stream: ReadableStream; route: Route }> {
  let last: unknown = new UpstreamError("none", 503);
  for (const route of routes) {
    if (!usable(route, env, country)) continue;
    try {
      return { stream: await callRoute(route, build(route), env, f), route };
    } catch (e) {
      last = e;
    }
  }
  throw last;
}
