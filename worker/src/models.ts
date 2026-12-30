// Model catalog: the public model IDs the app can pick, and the upstream routes tried in order for each.
// Upstream model IDs change often; check the providers' model lists before deploying (see README).

export type ProviderId = "gemini" | "workersai" | "openrouter" | "groq";

export interface Route {
  provider: ProviderId;
  /** Upstream model ID at that provider. */
  model: string;
  /** Fold the system prompt into the first user turn (Gemma on the Gemini API rejects system instructions). */
  foldSystem?: boolean;
  /** Workers AI only: turn the model's thinking off (Gemma 4 thinks by default, which adds seconds and tokens). */
  noThink?: boolean;
}

export interface PublicModel {
  id: string;
  label: string;
  /** Short line shown under the label in the app's model picker. */
  note: string;
  routes: Route[];
}

const GEMINI_GEMMA_31B: Route = { provider: "gemini", model: "gemma-4-31b-it", foldSystem: true };
// Workers AI model IDs checked against GET /accounts/{id}/ai/models/search on 2026-12-30.
// Primary (no key needed): Gemma-SEA-LION v4 27B, a Gemma 3 27B fine-tune; fast (~0.5 s for a short answer) and
// good Bangla in tests. Backups: Gemma 4 26B A4B with thinking off (cheaper per token, slower to start) and
// Llama 4 Scout 17B.
const WAI_SEALION_27B: Route = { provider: "workersai", model: "@cf/aisingapore/gemma-sea-lion-v4-27b-it" };
const WAI_GEMMA_26B: Route = { provider: "workersai", model: "@cf/google/gemma-4-26b-a4b-it", noThink: true };
const WAI_SCOUT: Route = { provider: "workersai", model: "@cf/meta/llama-4-scout-17b-16e-instruct" };
const OR_GEMMA_31B: Route = { provider: "openrouter", model: "google/gemma-4-31b-it:free" };
const GROQ_OSS_120B: Route = { provider: "groq", model: "openai/gpt-oss-120b" };
const WAI_OSS_20B: Route = { provider: "workersai", model: "@cf/openai/gpt-oss-20b" };

export const MODELS: PublicModel[] = [
  {
    id: "auto",
    label: "Auto",
    note: "Best free model available right now",
    // Workers AI first (no key); Gemini / OpenRouter / Groq are used only if their secrets are set.
    routes: [WAI_SEALION_27B, WAI_GEMMA_26B, WAI_SCOUT, GEMINI_GEMMA_31B, OR_GEMMA_31B, GROQ_OSS_120B],
  },
  {
    id: "gemma-4-31b",
    label: "Gemma 4 31B",
    note: "Google, open weights",
    routes: [GEMINI_GEMMA_31B, OR_GEMMA_31B, WAI_SEALION_27B, WAI_GEMMA_26B],
  },
  {
    id: "gemma-4-26b",
    label: "Gemma 4 26B A4B",
    note: "Google, open weights, fast",
    routes: [WAI_GEMMA_26B, { provider: "gemini", model: "gemma-4-26b-a4b-it", foldSystem: true }],
  },
  {
    id: "gemma-sea-lion-27b",
    label: "Gemma SEA-LION 27B",
    note: "Gemma 3 fine-tune, open weights, fast",
    routes: [WAI_SEALION_27B, WAI_GEMMA_26B],
  },
  {
    id: "llama-4-scout",
    label: "Llama 4 Scout",
    note: "Meta, open weights, fast",
    routes: [WAI_SCOUT, WAI_SEALION_27B],
  },
  {
    id: "gpt-oss-120b",
    label: "gpt-oss 120B",
    note: "OpenAI, open weights, very fast",
    routes: [GROQ_OSS_120B, { provider: "workersai", model: "@cf/openai/gpt-oss-120b" }],
  },
  {
    id: "gpt-oss-20b",
    label: "gpt-oss 20B",
    note: "OpenAI, open weights, light",
    routes: [WAI_OSS_20B, { provider: "groq", model: "openai/gpt-oss-20b" }],
  },
  {
    id: "glm-5.3",
    label: "GLM 5.3",
    note: "Z.ai, open weights",
    routes: [{ provider: "openrouter", model: "z-ai/glm-5.3:free" }, WAI_SEALION_27B],
  },
  {
    id: "nemotron-3-ultra",
    label: "Nemotron 3 Ultra",
    note: "NVIDIA, open weights",
    routes: [{ provider: "openrouter", model: "nvidia/nemotron-3-ultra-550b-a55b:free" }, WAI_SEALION_27B],
  },
];

/**
 * Routes for a request with a photo. Both accept OpenAI-style image_url parts with a data: URL (vision=true in
 * /ai/models/search, schemas checked 2026-12-30). Gemma 4 26B (thinking off) first: about 8 neurons for a one-photo
 * math answer versus about 38 for Llama 4 Scout. Gemma-SEA-LION has no vision.
 */
export function visionRoutes(modelId: string): Route[] {
  return modelId === "llama-4-scout" ? [WAI_SCOUT, WAI_GEMMA_26B] : [WAI_GEMMA_26B, WAI_SCOUT];
}

export function findModel(id: string | undefined): PublicModel {
  return MODELS.find((m) => m.id === id) ?? MODELS[0];
}

/** Countries where the Gemini API may only be used through Paid Services (EEA, Switzerland, UK). */
export const GEMINI_PAID_ONLY = new Set([
  "AT", "BE", "BG", "HR", "CY", "CZ", "DK", "EE", "FI", "FR", "DE", "GR", "HU", "IE", "IT", "LV", "LT", "LU",
  "MT", "NL", "PL", "PT", "RO", "SK", "SI", "ES", "SE", "IS", "LI", "NO", "CH", "GB",
]);
