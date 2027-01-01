import { afterEach, describe, expect, it, vi } from "vitest";
import worker, { assemble, handleChat, type Env } from "../src/index";
import { firstStream, usable } from "../src/llm";
import { findModel, MODELS } from "../src/models";
import { buildMessages, systemPrompt, trimHistory } from "../src/prompt";
import { DEFAULT_IMAGE_PROMPT, MAX_IMAGE_CHARS, takeImage, textOf } from "../src/image";
import { buildQuery, normalize, search } from "../src/search";

const DEVICE = "0123456789abcdef-0123";
const enc = new TextEncoder();

function streamOf(...chunks: string[]): ReadableStream<Uint8Array> {
  return new ReadableStream({
    start(c) {
      for (const ch of chunks) c.enqueue(enc.encode(ch));
      c.close();
    },
  });
}

function chatReq(body: unknown, headers: Record<string, string> = {}): Request {
  return new Request("https://eveai.example/v1/chat", {
    method: "POST",
    headers: { "Content-Type": "application/json", "X-Device-Id": DEVICE, ...headers },
    body: JSON.stringify(body),
  });
}

afterEach(() => vi.unstubAllGlobals());

describe("search helpers", () => {
  it("joins a short follow-up with the previous question", () => {
    expect(buildQuery([{ role: "user", content: "Dhaka weather today" }, { role: "assistant", content: "…" }, { role: "user", content: "and tomorrow?" }]))
      .toBe("Dhaka weather today and tomorrow?");
    expect(buildQuery([{ role: "user", content: "Who won the 2026 FIFA World Cup final?" }])).toBe("Who won the 2026 FIFA World Cup final?");
  });

  it("drops non-http and duplicate URLs, strips tags and numbers sources", () => {
    const s = normalize([
      { title: "<b>A</b>", url: "https://a.example/x", snippet: "one  two" },
      { title: "dup", url: "https://a.example/x", snippet: "" },
      { title: "bad", url: "javascript:alert(1)", snippet: "" },
      { title: "", url: "https://b.example/", snippet: "s" },
    ]);
    expect(s).toEqual([
      { n: 1, title: "A", url: "https://a.example/x", snippet: "one two" },
      { n: 2, title: "b.example", url: "https://b.example/", snippet: "s" },
    ]);
  });

  it("falls back from Tavily to Brave", async () => {
    const f = vi.fn(async (url: string | URL | Request) => {
      if (String(url).includes("tavily")) return new Response("quota", { status: 432 });
      return Response.json({ web: { results: [{ title: "T", url: "https://n.example/", description: "d", extra_snippets: ["e"] }] } });
    });
    const r = await search("q", "en", { TAVILY_API_KEY: "t", BRAVE_API_KEY: "b" }, { f: f as typeof fetch });
    expect(r.engine).toBe("brave");
    expect(r.sources[0].snippet).toBe("d … e");
  });
});

describe("prompt", () => {
  it("keeps only user/assistant text and starts with a user turn", () => {
    const h = trimHistory([{ role: "assistant", content: "hi" }, { role: "system", content: "x" }, { role: "user", content: "q" }, { role: "user", content: 5 }]);
    expect(h).toEqual([{ role: "user", content: "q" }]);
  });

  it("lists numbered sources and asks for citations", () => {
    const p = systemPrompt([{ n: 1, title: "T", url: "https://u.example/", snippet: "S" }], "bn", "2026-12-30");
    expect(p).toContain("[1] T\nhttps://u.example/\nS");
    expect(p).toContain("বাংলা");
    expect(p).toContain("2026-12-30");
  });

  it("folds the system prompt into the first user turn when asked", () => {
    const h = [{ role: "user" as const, content: "q" }];
    expect(buildMessages("SYS", h, false)[0]).toEqual({ role: "system", content: "SYS" });
    expect(buildMessages("SYS", h, true)).toEqual([{ role: "user", content: "SYS\n\n---\n\nq" }]);
  });
});

describe("routing", () => {
  it("unknown model ids fall back to auto", () => {
    expect(findModel("nope").id).toBe("auto");
    expect(new Set(MODELS.map((m) => m.id)).size).toBe(MODELS.length);
  });

  it("never uses the Gemini free tier for EEA/CH/UK requests", () => {
    const r = { provider: "gemini" as const, model: "gemma-4-31b-it" };
    expect(usable(r, { GEMINI_API_KEY: "k" }, "BD")).toBe(true);
    expect(usable(r, { GEMINI_API_KEY: "k" }, "DE")).toBe(false);
    expect(usable(r, { GEMINI_API_KEY: "k" }, "GB")).toBe(false);
    expect(usable(r, {}, "BD")).toBe(false);
  });

  it("falls over to the next route when one is rate limited", async () => {
    const f = vi.fn(async (url: string | URL | Request) =>
      String(url).includes("googleapis") ? new Response("{}", { status: 429 }) : new Response(streamOf("data: x\n\n"), { status: 200 }),
    );
    const { route } = await firstStream(
      [{ provider: "gemini", model: "g" }, { provider: "groq", model: "o" }],
      () => [{ role: "user", content: "q" }],
      { GEMINI_API_KEY: "a", GROQ_API_KEY: "b" },
      "BD",
      f as typeof fetch,
    );
    expect(route.provider).toBe("groq");
  });
});

describe("chat endpoint", () => {
  it("rejects a missing or malformed device id", async () => {
    expect((await handleChat(chatReq({}, { "X-Device-Id": "x" }), {})).status).toBe(400);
    expect((await handleChat(new Request("https://e.example/v1/chat", { method: "POST", body: "{}" }), {})).status).toBe(400);
  });

  it("returns 429 when the device is rate limited", async () => {
    const env: Env = { RL_DEVICE: { limit: async () => ({ success: false }) } as unknown as RateLimit };
    const r = await handleChat(chatReq({ messages: [{ role: "user", content: "hi" }] }), env);
    expect(r.status).toBe(429);
  });

  it("streams meta, sources, the model's chunks and done", async () => {
    const calls: string[] = [];
    vi.stubGlobal("fetch", async (url: string | URL | Request, init?: RequestInit) => {
      calls.push(String(url));
      if (String(url).includes("tavily")) {
        return Response.json({ results: [{ title: "News", url: "https://news.example/a", content: "Fresh fact." }] });
      }
      const sent = JSON.parse(String(init?.body));
      expect(sent.messages[0].content).toContain("[1] News");
      return new Response(streamOf('data: {"choices":[{"delta":{"content":"Hi [1]"}}]}\n\n', "data: [DONE]\n\n"), {
        headers: { "Content-Type": "text/event-stream" },
      });
    });
    const env: Env = { TAVILY_API_KEY: "t", GEMINI_API_KEY: "g" };
    const r = await handleChat(chatReq({ messages: [{ role: "user", content: "latest news" }], model: "auto", web: true }), env);
    expect(r.status).toBe(200);
    expect(r.headers.get("Content-Type")).toContain("text/event-stream");
    const text = await r.text();
    expect(text).toMatch(/^event: meta\ndata: \{"model":"auto","upstream":"gemini:gemma-4-31b-it","search":"tavily"\}/);
    expect(text).toContain('event: sources\ndata: [{"n":1,"title":"News","url":"https://news.example/a","snippet":"Fresh fact."}]');
    expect(text).toContain('"content":"Hi [1]"');
    expect(text.trimEnd().endsWith("event: done\ndata: {}")).toBe(true);
    expect(calls.length).toBe(2);
  });

  it("skips search when web is off", async () => {
    const calls: string[] = [];
    vi.stubGlobal("fetch", async (url: string | URL | Request) => {
      calls.push(String(url));
      return new Response(streamOf("data: [DONE]\n\n"));
    });
    const r = await handleChat(chatReq({ messages: [{ role: "user", content: "hello" }], web: false }), { TAVILY_API_KEY: "t", GROQ_API_KEY: "g" });
    const text = await r.text();
    expect(calls.every((c) => !c.includes("tavily"))).toBe(true);
    expect(text).toContain('"search":"off"');
  });

  it("answers 502 when no model is configured", async () => {
    const r = await handleChat(chatReq({ messages: [{ role: "user", content: "hello" }], web: false }), {});
    expect(r.status).toBe(502);
  });

  it("reports an interrupted upstream stream", async () => {
    const broken = new ReadableStream<Uint8Array>({
      pull(c) {
        c.error(new Error("reset"));
      },
    });
    const text = await new Response(assemble([enc.encode("event: meta\ndata: {}\n\n")], broken)).text();
    expect(text).toContain("event: error");
    expect(text.trimEnd().endsWith("event: done\ndata: {}")).toBe(true);
  });

  it("serves the model list and 404s unknown paths", async () => {
    const m = await worker.fetch(new Request("https://e.example/v1/models"), {});
    expect(((await m.json()) as { models: unknown[] }).models.length).toBe(MODELS.length);
    expect((await worker.fetch(new Request("https://e.example/x"), {})).status).toBe(404);
  });
});

const PNG = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==";

function fakeAi(calls: { model: string; input: Record<string, unknown> }[], fail: string[] = []): Ai {
  return {
    run: async (model: string, input: Record<string, unknown>) => {
      calls.push({ model, input });
      if (fail.includes(model)) throw Object.assign(new Error("down"), { status: 503 });
      return streamOf('data: {"response":"x = 6"}\n\n', "data: [DONE]\n\n");
    },
  } as unknown as Ai;
}

describe("photos", () => {
  it("finds a photo in the image field or in content parts, only on the latest user message", () => {
    expect(takeImage([{ role: "user", content: "q", image: PNG }]).image).toBe(PNG);
    expect(takeImage([{ role: "user", content: [{ type: "text", text: "q" }, { type: "image_url", image_url: { url: PNG } }] }]).image).toBe(PNG);
    expect(takeImage([{ role: "user", content: "a", image: PNG }, { role: "assistant", content: "b" }])).toEqual({});
    expect(takeImage([{ role: "user", content: "q" }])).toEqual({});
    expect(takeImage([{ role: "user", content: "q", image: "https://x.example/a.jpg" }]).error).toBe("bad_image");
    expect(takeImage([{ role: "user", content: "q", image: "data:image/png;base64,ab$cd" }]).error).toBe("bad_image");
    expect(takeImage([{ role: "user", content: "q", image: "data:image/jpeg;base64," + "A".repeat(MAX_IMAGE_CHARS) }]).error).toBe("image_too_large");
    expect(textOf([{ type: "text", text: "a" }, { type: "image_url" }, { type: "text", text: "b" }])).toBe("a\nb");
  });

  it("puts the photo on the latest user turn as content parts", () => {
    const m = buildMessages("SYS", [{ role: "user", content: "a" }, { role: "assistant", content: "b" }, { role: "user", content: "c" }], false, PNG);
    expect(m[3]).toEqual({ role: "user", content: [{ type: "text", text: "c" }, { type: "image_url", image_url: { url: PNG } }] });
    expect(m[1]).toEqual({ role: "user", content: "a" });
  });

  it("sends a photo to the vision model, with the default prompt and no web search", async () => {
    const calls: { model: string; input: Record<string, unknown> }[] = [];
    const fetched: string[] = [];
    vi.stubGlobal("fetch", async (url: string | URL | Request) => { fetched.push(String(url)); return new Response("{}"); });
    const r = await handleChat(chatReq({ messages: [{ role: "user", content: "", image: PNG }], model: "auto", web: true }), { AI: fakeAi(calls), TAVILY_API_KEY: "t" });
    expect(r.status).toBe(200);
    const text = await r.text();
    expect(text).toContain('"upstream":"workersai:@cf/google/gemma-4-26b-a4b-it","search":"off"');
    expect(fetched).toEqual([]);
    const msgs = calls[0].input.messages as { role: string; content: unknown }[];
    expect(msgs[0].content).toContain("never LaTeX");
    expect(msgs[1].content).toEqual([{ type: "text", text: DEFAULT_IMAGE_PROMPT }, { type: "image_url", image_url: { url: PNG } }]);
    expect(calls[0].input.chat_template_kwargs).toEqual({ enable_thinking: false });
  });

  it("falls back to Llama 4 Scout and keeps text-only turns on the normal models", async () => {
    const calls: { model: string; input: Record<string, unknown> }[] = [];
    const ai = fakeAi(calls, ["@cf/google/gemma-4-26b-a4b-it"]);
    const r = await handleChat(chatReq({ messages: [{ role: "user", content: "what is this?", image: PNG }], web: false }), { AI: ai });
    expect(await r.text()).toContain("workersai:@cf/meta/llama-4-scout-17b-16e-instruct");
    calls.length = 0;
    const t = await handleChat(chatReq({ messages: [{ role: "user", content: "hello" }], web: false }), { AI: fakeAi(calls) });
    expect(t.status).toBe(200);
    expect(calls[0].model).toBe("@cf/aisingapore/gemma-sea-lion-v4-27b-it");
    expect(typeof (calls[0].input.messages as { content: unknown }[])[1].content).toBe("string");
  });

  it("rejects bad, oversized and rate-limited photos with clear errors", async () => {
    const ai = fakeAi([]);
    const bad = await handleChat(chatReq({ messages: [{ role: "user", content: "q", image: "data:text/plain;base64,AAAA" }] }), { AI: ai });
    expect(bad.status).toBe(400);
    expect(((await bad.json()) as { error: { code: string } }).error.code).toBe("bad_image");
    const big = await handleChat(chatReq({ messages: [{ role: "user", content: "q", image: "data:image/jpeg;base64," + "A".repeat(MAX_IMAGE_CHARS + 8) }] }), { AI: ai });
    expect(big.status).toBe(413);
    expect(((await big.json()) as { error: { code: string } }).error.code).toBe("image_too_large");
    const env: Env = { AI: ai, RL_IMAGE: { limit: async () => ({ success: false }) } as unknown as RateLimit };
    const lim = await handleChat(chatReq({ messages: [{ role: "user", content: "q", image: PNG }] }), env);
    expect(lim.status).toBe(429);
    expect(((await lim.json()) as { error: { code: string } }).error.code).toBe("image_rate_limited");
    // the photo limit does not apply to text questions
    expect((await handleChat(chatReq({ messages: [{ role: "user", content: "q" }], web: false }), env)).status).toBe(200);
  });
});

describe("CORS for the web app", () => {
  const WEB = "https://llc71.github.io";
  const okAi = { run: async () => streamOf('data: {"response":"hi"}\n\n') } as unknown as Ai;

  it("answers preflights for the allowed origin only", async () => {
    const pre = (origin?: string, path = "/v1/chat") =>
      worker.fetch(new Request(`https://e.example${path}`, {
        method: "OPTIONS",
        headers: { ...(origin ? { Origin: origin } : {}), "Access-Control-Request-Method": "POST", "Access-Control-Request-Headers": "content-type,x-device-id" },
      }), {});
    const ok = await pre(WEB);
    expect(ok.status).toBe(204);
    expect(ok.headers.get("Access-Control-Allow-Origin")).toBe(WEB);
    expect(ok.headers.get("Access-Control-Allow-Headers")).toContain("X-Device-Id");
    expect(ok.headers.get("Access-Control-Allow-Methods")).toContain("POST");
    expect((await pre(WEB, "/v1/models")).status).toBe(204);
    const bad = await pre("https://evil.example");
    expect(bad.status).toBe(403);
    expect(bad.headers.get("Access-Control-Allow-Origin")).toBeNull();
    expect((await pre()).status).toBe(403);
  });

  it("adds CORS headers to streams, errors and models for the web origin, not for others", async () => {
    const r = await worker.fetch(chatReq({ messages: [{ role: "user", content: "hello" }], web: false }, { Origin: WEB }), { AI: okAi });
    expect(r.status).toBe(200);
    expect(r.headers.get("Access-Control-Allow-Origin")).toBe(WEB);
    expect(r.headers.get("Content-Type")).toContain("text/event-stream");
    expect(await r.text()).toContain("event: done");
    const e = await worker.fetch(chatReq({ messages: [] }, { Origin: WEB, "X-Device-Id": "bad" }), { AI: okAi });
    expect(e.status).toBe(400);
    expect(e.headers.get("Access-Control-Allow-Origin")).toBe(WEB);
    const m = await worker.fetch(new Request("https://e.example/v1/models", { headers: { Origin: WEB } }), {});
    expect(m.headers.get("Access-Control-Allow-Origin")).toBe(WEB);
    const other = await worker.fetch(chatReq({ messages: [{ role: "user", content: "hello" }], web: false }, { Origin: "https://evil.example" }), { AI: okAi });
    expect(other.headers.get("Access-Control-Allow-Origin")).toBeNull();
    const app = await worker.fetch(chatReq({ messages: [{ role: "user", content: "hello" }], web: false }), { AI: okAi });
    expect(app.headers.get("Access-Control-Allow-Origin")).toBeNull();
  });

  it("keeps the per-device and per-IP limits for web requests", async () => {
    const env: Env = { AI: okAi, RL_DEVICE: { limit: async () => ({ success: false }) } as unknown as RateLimit };
    const r = await worker.fetch(chatReq({ messages: [{ role: "user", content: "hello" }] }, { Origin: WEB }), env);
    expect(r.status).toBe(429);
    expect(r.headers.get("Access-Control-Allow-Origin")).toBe(WEB);
    expect(r.headers.get("Retry-After")).toBe("60");
  });
});
