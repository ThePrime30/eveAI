// Photo input. The app may attach one image to the latest user message, either as {"image": "data:image/jpeg;base64,..."}
// or as OpenAI-style content parts [{type:"text",text}, {type:"image_url",image_url:{url}}]. Only the latest user
// message may carry a photo; it is passed to a vision model and never stored or logged.

/** Largest accepted data URL, in characters (~1.1 MB of JPEG). The app sends ~1280 px JPEGs, usually 150-400 KB. */
export const MAX_IMAGE_CHARS = 1_500_000;
export const DEFAULT_IMAGE_PROMPT = "Explain this image and solve any problems in it.";

const DATA_URL = /^data:image\/(jpeg|jpg|png|webp);base64,/i;
const BASE64 = /^[A-Za-z0-9+/]+={0,2}$/;

/** The text of a message content: a string, or the text parts of a content-part array. */
export function textOf(content: unknown): string {
  if (typeof content === "string") return content;
  if (!Array.isArray(content)) return "";
  return content
    .map((p) => (p && typeof p === "object" && (p as { type?: unknown }).type === "text" ? (p as { text?: unknown }).text : undefined))
    .filter((t): t is string => typeof t === "string")
    .join("\n");
}

function imageOf(m: Record<string, unknown>): unknown {
  if (m.image !== undefined) return m.image;
  if (!Array.isArray(m.content)) return undefined;
  for (const p of m.content) {
    if (!p || typeof p !== "object" || (p as { type?: unknown }).type !== "image_url") continue;
    const iu = (p as { image_url?: unknown }).image_url;
    return typeof iu === "string" ? iu : iu && typeof iu === "object" ? (iu as { url?: unknown }).url : undefined;
  }
  return undefined;
}

export type ImageCheck = { image?: string; error?: "bad_image" | "image_too_large" };

/** Finds and validates the photo on the latest message (only when that message is the user's). */
export function takeImage(raw: unknown): ImageCheck {
  if (!Array.isArray(raw) || !raw.length) return {};
  const last = raw[raw.length - 1];
  if (!last || typeof last !== "object" || (last as { role?: unknown }).role !== "user") return {};
  const img = imageOf(last as Record<string, unknown>);
  if (img === undefined || img === null || img === "") return {};
  if (typeof img !== "string") return { error: "bad_image" };
  if (img.length > MAX_IMAGE_CHARS) return { error: "image_too_large" };
  const m = DATA_URL.exec(img);
  if (!m || !BASE64.test(img.slice(m[0].length))) return { error: "bad_image" };
  return { image: img };
}

/** The messages with every content flattened to text; the latest user turn gets the default prompt when it is photo-only. */
export function flattenForImage(raw: unknown[]): unknown[] {
  return raw.map((m, i) => {
    if (!m || typeof m !== "object") return m;
    const o = m as { role?: unknown; content?: unknown };
    const text = textOf(o.content).trim();
    return { role: o.role, content: i === raw.length - 1 && !text ? DEFAULT_IMAGE_PROMPT : text };
  });
}
