import type { Source } from "./search";
import { textOf } from "./image";

export interface ChatMessage {
  role: "system" | "user" | "assistant";
  content: string;
}

export type ContentPart = { type: "text"; text: string } | { type: "image_url"; image_url: { url: string } };

/** A message sent upstream: plain text, or text plus one photo (latest user turn only). */
export interface UpstreamMessage {
  role: "system" | "user" | "assistant";
  content: string | ContentPart[];
}

export const MAX_TURNS = 12;
export const MAX_MESSAGE_CHARS = 6000;

/** Keeps the last turns, trims each message, drops anything that is not user/assistant text. */
export function trimHistory(raw: unknown): ChatMessage[] {
  if (!Array.isArray(raw)) return [];
  const msgs: ChatMessage[] = [];
  for (const m of raw) {
    if (!m || typeof m !== "object") continue;
    const role = (m as { role?: unknown }).role;
    const raw = (m as { content?: unknown }).content;
    const content = typeof raw === "string" ? raw : textOf(raw);
    if ((role !== "user" && role !== "assistant") || !content.trim()) continue;
    msgs.push({ role, content: content.slice(0, MAX_MESSAGE_CHARS) });
  }
  const tail = msgs.slice(-MAX_TURNS);
  while (tail.length && tail[0].role !== "user") tail.shift();
  return tail;
}

export const IMAGE_INSTRUCTIONS =
  "The user's latest message includes a photo. Look at it carefully and answer about it. If it shows problems or exercises (for example math), solve each one step by step and state each final answer clearly. Write math in plain text (like 2x + 5 = 17, so x = 6), never LaTeX, because the app cannot display LaTeX. If the photo is unreadable, say what you can and cannot see.";

export function systemPrompt(sources: Source[], lang: string, today: string, searchUnavailable = false, image = false): string {
  const language =
    lang === "bn"
      ? "Answer in Bangla (বাংলা) unless the user writes in another language."
      : "Answer in the language the user writes in (English or Bangla).";
  const base = [
    "You are eveAI, a fast, helpful and honest assistant.",
    `Today is ${today} (UTC).`,
    language,
    "Be concise: lead with the answer, then the key details. Use Markdown lists or tables only when they help.",
  ];
  if (image) base.push(IMAGE_INSTRUCTIONS);
  if (!sources.length) {
    if (searchUnavailable)
      base.push("The user asked for a web search, but live web search is unavailable right now. Start with one short sentence saying web search is unavailable, then answer from your own knowledge.");
    base.push("No live web results are attached to this question. Answer from your own knowledge and say so when the answer may be out of date.");
    return base.join("\n");
  }
  base.push(
    "Live web search results are given below, numbered. Base the answer on them, prefer the newest information, and cite the source numbers inline like [1] or [2][3] right after the facts they support. Cite only numbers that exist. If the results do not answer the question, say so briefly and answer from general knowledge, marked as such. Never invent URLs.",
    "",
    "Web results:",
  );
  for (const s of sources) base.push(`[${s.n}] ${s.title}\n${s.url}\n${s.snippet}`);
  return base.join("\n");
}

/**
 * Messages for the upstream model; when [fold] is set the system text goes into the first user turn instead.
 * With [image] the latest user turn becomes content parts: its text, then the photo.
 */
export function buildMessages(system: string, history: ChatMessage[], fold: boolean, image?: string): UpstreamMessage[] {
  let out: UpstreamMessage[];
  if (!fold) out = [{ role: "system", content: system }, ...history];
  else {
    const [first, ...rest] = history;
    out = first ? [{ role: "user", content: `${system}\n\n---\n\n${first.content}` }, ...rest] : [{ role: "user", content: system }];
  }
  if (image && out.length && out[out.length - 1].role === "user") {
    const last = out[out.length - 1];
    out = [...out.slice(0, -1), { role: "user", content: [{ type: "text", text: last.content as string }, { type: "image_url", image_url: { url: image } }] }];
  }
  return out;
}
