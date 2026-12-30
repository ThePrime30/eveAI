// Web search: Tavily first (no card needed for its free tier), Brave second. Only snippets are used,
// so no page is fetched and the Worker stays well inside the 10 ms CPU limit of the free plan.

export interface Source {
  n: number;
  title: string;
  url: string;
  snippet: string;
}

export interface SearchEnv {
  TAVILY_API_KEY?: string;
  BRAVE_API_KEY?: string;
}

export const MAX_SOURCES = 5;
const SNIPPET_CHARS = 700;

/** Builds the search query from the conversation: the last user turn, joined with the one before when it is a short follow-up. */
export function buildQuery(messages: { role: string; content: string }[]): string {
  const users = messages.filter((m) => m.role === "user").map((m) => m.content.trim()).filter(Boolean);
  if (users.length === 0) return "";
  let q = users[users.length - 1];
  if (q.length < 25 && users.length > 1) q = `${users[users.length - 2]} ${q}`;
  return q.replace(/\s+/g, " ").slice(0, 380).trim();
}

function clean(s: unknown, max: number): string {
  return String(s ?? "").replace(/<[^>]*>/g, "").replace(/\s+/g, " ").trim().slice(0, max);
}

export function isHttpUrl(u: unknown): u is string {
  if (typeof u !== "string") return false;
  try {
    const p = new URL(u);
    return p.protocol === "https:" || p.protocol === "http:";
  } catch {
    return false;
  }
}

/** Removes duplicate URLs and numbers the sources 1..n. */
export function normalize(raw: { title?: unknown; url?: unknown; snippet?: unknown }[]): Source[] {
  const seen = new Set<string>();
  const out: Source[] = [];
  for (const r of raw) {
    if (!isHttpUrl(r.url) || seen.has(r.url)) continue;
    seen.add(r.url);
    out.push({ n: out.length + 1, title: clean(r.title, 200) || new URL(r.url).hostname, url: r.url, snippet: clean(r.snippet, SNIPPET_CHARS) });
    if (out.length >= MAX_SOURCES) break;
  }
  return out;
}

export async function tavily(q: string, key: string, _lang: string, f: typeof fetch = fetch): Promise<Source[]> {
  const r = await f("https://api.tavily.com/search", {
    method: "POST",
    headers: { "Content-Type": "application/json", Authorization: `Bearer ${key}` },
    body: JSON.stringify({ query: q, search_depth: "basic", max_results: MAX_SOURCES, include_answer: false, include_raw_content: false }),
  });
  if (!r.ok) throw new Error(`tavily ${r.status}`);
  const j = (await r.json()) as { results?: { title?: string; url?: string; content?: string }[] };
  return normalize((j.results ?? []).map((x) => ({ title: x.title, url: x.url, snippet: x.content })));
}

export async function brave(q: string, key: string, lang: string, f: typeof fetch = fetch): Promise<Source[]> {
  const u = new URL("https://api.search.brave.com/res/v1/web/search");
  u.searchParams.set("q", q);
  u.searchParams.set("count", String(MAX_SOURCES));
  u.searchParams.set("extra_snippets", "true");
  if (lang === "bn") u.searchParams.set("search_lang", "bn");
  const r = await f(u.toString(), { headers: { Accept: "application/json", "X-Subscription-Token": key } });
  if (!r.ok) throw new Error(`brave ${r.status}`);
  const j = (await r.json()) as { web?: { results?: { title?: string; url?: string; description?: string; extra_snippets?: string[] }[] } };
  return normalize(
    (j.web?.results ?? []).map((x) => ({ title: x.title, url: x.url, snippet: [x.description, ...(x.extra_snippets ?? [])].filter(Boolean).join(" … ") })),
  );
}

/**
 * Runs the search with the first engine that has a key and answers. Tavily results are kept in the edge cache
 * for an hour under a hash of the query (Brave's terms forbid caching, so its results are never stored).
 */
export async function search(q: string, lang: string, env: SearchEnv, opts: { cache?: Cache; cacheKey?: string; f?: typeof fetch } = {}): Promise<{ sources: Source[]; engine: string }> {
  const f = opts.f ?? fetch;
  if (env.TAVILY_API_KEY) {
    const req = opts.cache && opts.cacheKey ? new Request(`https://cache.eveai.invalid/s/${opts.cacheKey}`) : undefined;
    if (req && opts.cache) {
      const hit = await opts.cache.match(req).catch(() => undefined);
      if (hit) return { sources: (await hit.json()) as Source[], engine: "tavily" };
    }
    try {
      const sources = await tavily(q, env.TAVILY_API_KEY, lang, f);
      if (sources.length && req && opts.cache) {
        await opts.cache.put(req, new Response(JSON.stringify(sources), { headers: { "Cache-Control": "max-age=3600" } })).catch(() => {});
      }
      if (sources.length) return { sources, engine: "tavily" };
    } catch {
      /* fall through to Brave */
    }
  }
  if (env.BRAVE_API_KEY) {
    try {
      const sources = await brave(q, env.BRAVE_API_KEY, lang, f);
      if (sources.length) return { sources, engine: "brave" };
    } catch {
      /* no results */
    }
  }
  return { sources: [], engine: "none" };
}
