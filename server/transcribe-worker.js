/**
 * PodBox transcribe worker — Cloudflare Workers AI (Whisper).
 *
 * Endpoints:
 *   GET  /health
 *   GET  /transcribe?url=<audio-url>&format=vtt|srt|json|text&lang=en&prompt=...
 *   POST /transcribe   JSON body: { "url": "...", "format": "vtt", "lang": "en", "prompt": "..." }
 *
 * Required binding (wrangler.toml):
 *   [ai]
 *   binding = "AI"
 *
 * Optional vars:
 *   MAX_AUDIO_BYTES  (default 26214400 / 25 MB)
 *   CACHE_TTL        (default 3600 seconds)
 *
 * Deploy:
 *   cd server
 *   wrangler deploy
 * Then paste https://<worker>.<subdomain>.workers.dev into PodBox → Settings →
 * Transcribe endpoint.
 *
 * Cloudflare Workers AI free tier is plenty for personal use; long episodes are
 * trimmed by the client (PodBox downloads only the first ~22 MB) before upload.
 */

const MODEL = "@cf/openai/whisper-large-v3-turbo";
const DEFAULT_MAX_BYTES = 25 * 1024 * 1024;
const DEFAULT_TIMEOUT_MS = 60_000;
const DEFAULT_CACHE_TTL = 3600;

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: corsHeaders() });
    }

    try {
      if (request.method === "GET" && (url.pathname === "/" || url.pathname === "/health")) {
        return jsonResponse({
          ok: true,
          service: "podbox-transcribe",
          model: MODEL,
          usage: "GET /transcribe?url=<audio-url>&format=vtt|srt|json|text",
        }, 200);
      }

      if (url.pathname !== "/transcribe") {
        return jsonResponse({ error: "Not found. Try /transcribe?url=<audio-url>" }, 404);
      }

      if (request.method !== "GET" && request.method !== "POST") {
        return jsonResponse({ error: "Method not allowed. Use GET or POST." }, 405);
      }

      let audioUrl = "";
      let format = "vtt";
      let language;
      let prompt;
      let duration = 0;

      if (request.method === "GET") {
        audioUrl = (url.searchParams.get("url") || "").trim();
        format = (url.searchParams.get("format") || "vtt").toLowerCase();
        language = url.searchParams.get("lang") || undefined;
        prompt = url.searchParams.get("prompt") || undefined;
        duration = Math.max(0, Number(url.searchParams.get("duration")) || 0);
      } else {
        const contentType = request.headers.get("content-type") || "";
        if (!contentType.includes("application/json")) {
          return jsonResponse({ error: "POST expects application/json: {\"url\":\"...\"}" }, 415);
        }
        let body;
        try {
          body = await request.json();
        } catch (_) {
          return jsonResponse({ error: "Invalid JSON body" }, 400);
        }
        audioUrl = String(body?.url || "").trim();
        format = String(body?.format || "vtt").toLowerCase();
        language = body?.lang ? String(body.lang) : undefined;
        prompt = body?.prompt ? String(body.prompt) : undefined;
        duration = Math.max(0, Number(body?.duration) || 0);
      }

      if (!audioUrl) {
        return jsonResponse({ error: "Missing audio URL. Pass ?url=... or JSON {\"url\":\"...\"}" }, 400);
      }

      let parsedUrl;
      try {
        parsedUrl = new URL(audioUrl);
      } catch (_) {
        return jsonResponse({ error: "That audio URL is not valid" }, 400);
      }
      if (parsedUrl.protocol !== "http:" && parsedUrl.protocol !== "https:") {
        return jsonResponse({ error: "Only http and https audio URLs are supported" }, 400);
      }
      if (isBlockedHost(parsedUrl.hostname)) {
        return jsonResponse({ error: "That host is not allowed" }, 400);
      }
      if (!["vtt", "srt", "json", "text"].includes(format)) {
        return jsonResponse({ error: "format must be one of: vtt, srt, json, text" }, 400);
      }

      const maxBytes = Number(env?.MAX_AUDIO_BYTES) > 0
        ? Number(env.MAX_AUDIO_BYTES)
        : DEFAULT_MAX_BYTES;
      const cacheTtl = Number(env?.CACHE_TTL) > 0
        ? Number(env.CACHE_TTL)
        : DEFAULT_CACHE_TTL;

      // Cache by audio URL + requested output so repeated opens are instant and free.
      const cacheKey = new Request(
        `https://podbox-transcribe.internal/cache?url=${encodeURIComponent(audioUrl)}` +
        `&format=${encodeURIComponent(format)}` +
        `&lang=${encodeURIComponent(language || "")}` +
        `&prompt=${encodeURIComponent(prompt || "")}`,
        { method: "GET" }
      );
      const cache = caches.default;
      try {
        const cached = await cache.match(cacheKey);
        if (cached) {
          return new Response(cached.body, {
            status: 200,
            headers: withCors(cached.headers),
          });
        }
      } catch (_) {
        // Cache API unavailable in local dev — continue without it.
      }

      if (!env?.AI || typeof env.AI.run !== "function") {
        return jsonResponse({
          error: "Workers AI binding is missing. Add [ai] binding = \"AI\" in wrangler.toml.",
        }, 500);
      }

      // Transcribe one contiguous prefix: Whisper's own timestamps are exact media times.
      // Splitting a compressed MP3 by byte ranges and guessing offsets drifts on VBR audio
      // (especially speech over background music), so never do byte-fraction offset math.
      const safeMax = Math.min(maxBytes, 12 * 1024 * 1024);
      const audio = await fetchAudio(audioUrl, safeMax);

      const input = {
        audio: toBase64(audio.bytes),
        task: "transcribe",
      };
      if (language) input.language = language;
      if (prompt) input.initial_prompt = prompt;

      let result;
      try {
        result = await env.AI.run(MODEL, input);
      } catch (error) {
        const message = error instanceof Error ? error.message : String(error);
        return jsonResponse({ error: `Transcription failed: ${message}` }, 502);
      }

      const body = renderTranscript(result, format);
      if (!body || !body.trim()) {
        return jsonResponse({ error: "The transcription came back empty" }, 502);
      }

      const contentType = format === "vtt"
        ? "text/vtt; charset=utf-8"
        : format === "srt"
          ? "application/x-subrip; charset=utf-8"
          : format === "json"
            ? "application/json; charset=utf-8"
            : "text/plain; charset=utf-8";

      const response = new Response(body, {
        status: 200,
        headers: {
          "content-type": contentType,
          "cache-control": `public, max-age=${cacheTtl}`,
          "access-control-allow-origin": "*",
          "access-control-expose-headers": "content-type, cache-control",
        },
      });

      try {
        await cache.put(cacheKey, response.clone());
      } catch (_) {
        // Ignore cache failures.
      }
      return response;
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      const status = /too large/i.test(message) ? 413
        : /timed out/i.test(message) ? 504
        : /could not fetch/i.test(message) ? 502
        : 500;
      return jsonResponse({ error: message || "Transcribe failed" }, status);
    }
  },
};

// ------------------------------------------------------------------ audio fetch

async function fetchAudio(audioUrl, maxBytes) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), DEFAULT_TIMEOUT_MS);
  let current = audioUrl;
  let response;
  try {
    // Follow redirects manually so every hop is re-checked against the SSRF blocklist.
    for (let hop = 0; hop <= 8; hop++) {
      const parsed = new URL(current);
      if (parsed.protocol !== "http:" && parsed.protocol !== "https:") {
        throw new Error("Only http and https audio URLs are supported");
      }
      if (isBlockedHost(parsed.hostname)) {
        throw new Error("That host is not allowed");
      }
      response = await fetch(current, {
        redirect: "manual",
        signal: controller.signal,
        headers: {
          "user-agent": "PodBox/1.0 (+https://github.com/dwip-the-dev/podbox)",
          "accept": "audio/*, application/octet-stream, */*",
          // Only transcribe the first maxBytes so 1+ hour episodes still return synced captions.
          "range": `bytes=0-${maxBytes - 1}`,
        },
      });
      if (response.status === 301 || response.status === 302 || response.status === 303
          || response.status === 307 || response.status === 308) {
        const location = response.headers.get("location");
        if (!location) throw new Error(`Could not fetch audio (${response.status})`);
        current = new URL(location, current).toString();
        continue;
      }
      break;
    }
  } catch (error) {
    clearTimeout(timer);
    if (error?.name === "AbortError") throw new Error("Audio download timed out");
    throw new Error(`Could not fetch audio: ${error instanceof Error ? error.message : error}`);
  }
  // keep timer active until the body has been fully read below

  if (!response || !response.ok) {
    clearTimeout(timer);
    throw new Error(`Could not fetch audio (${response?.status || 502})`);
  }

  const contentRange = response.headers.get("content-range");
  const totalBytes = Number(contentRange?.split("/")[1]) || Number(response.headers.get("content-length")) || 0;

  if (!response.body) {
    try {
      const buffer = await response.arrayBuffer();
      return { bytes: buffer.byteLength > maxBytes ? buffer.slice(0, maxBytes) : buffer, totalBytes };
    } catch (error) {
      if (error?.name === "AbortError") throw new Error("Audio download timed out");
      throw new Error(`Could not fetch audio: ${error instanceof Error ? error.message : error}`);
    } finally {
      clearTimeout(timer);
    }
  }

  const reader = response.body.getReader();
  const chunks = [];
  let total = 0;
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      if (!value) continue;
      if (total + value.byteLength > maxBytes) {
        chunks.push(value.subarray(0, maxBytes - total));
        total = maxBytes;
        try { await reader.cancel(); } catch (_) {}
        break;
      }
      total += value.byteLength;
      chunks.push(value);
    }
    const merged = new Uint8Array(total);
    let offset = 0;
    for (const chunk of chunks) {
      merged.set(chunk, offset);
      offset += chunk.byteLength;
    }
    return { bytes: merged.buffer, totalBytes };
  } catch (error) {
    if (error?.name === "AbortError") throw new Error("Audio download timed out");
    throw new Error(`Could not fetch audio: ${error instanceof Error ? error.message : error}`);
  } finally {
    clearTimeout(timer);
  }
}

function isBlockedHost(hostname) {
  const host = hostname.toLowerCase().replace(/^\[|\]$/g, "").replace(/\.$/, "");
  if (!host) return true;
  if (host === "localhost" || host === "0.0.0.0" || host === "::" || host === "::1" || host === "0" || host === "::0") return true;
  if (/^\d+$/.test(host)) return true; // decimal IPv4 form
  if (/^0x[0-9a-f]+$/i.test(host)) return true; // hex IPv4 form
  if (host.endsWith(".local") || host.endsWith(".internal") || host.endsWith(".localhost")) return true;
  const ipv4Match = host.match(/^(\d{1,3})(?:\.(\d{1,3})){0,3}$/);
  if (ipv4Match) {
    const parts = host.split(".").map((p) => Number(p));
    while (parts.length < 4) parts.unshift(0);
    if (parts.every((p) => Number.isInteger(p) && p >= 0 && p <= 255)) {
      const [a, b] = parts;
      if (parts[0] === 0 || parts[0] === 127) return true;
      if (parts[0] === 10) return true;
      if (parts[0] === 192 && parts[1] === 168) return true;
      if (parts[0] === 169 && parts[1] === 254) return true;
      if (parts[0] === 172 && parts[1] >= 16 && parts[1] <= 31) return true;
      if (parts[0] === 100 && parts[1] >= 64 && parts[1] <= 127) return true;
      if (parts[0] === 198 && (parts[1] === 18 || parts[1] === 19)) return true;
      if (parts[0] >= 224) return true;
    }
  }
  if (/^127\./.test(host)) return true;
  if (/^10\./.test(host)) return true;
  if (/^192\.168\./.test(host)) return true;
  if (/^169\.254\./.test(host)) return true;
  if (/^172\.(1[6-9]|2\d|3[01])\./.test(host)) return true;
  if (/^100\.(6[4-9]|[7-9]\d|1[01]\d|12[0-7])\./.test(host)) return true;
  if (/^(fc|fd|fe[89ab]|fec0)/.test(host)) return true;
  if (/^::ffff:(127|10|192\.168|169\.254|0)/.test(host)) return true;
  if (host.startsWith("fe80:") || host.startsWith("fec0:")) return true;
  return false;
}

// ------------------------------------------------------------------ output

function normalizeSegments(result) {
  if (!result) return [];
  const raw = result.segments
    || result.transcription_info?.segments
    || result.result?.segments
    || (Array.isArray(result) ? result : null);
  if (!Array.isArray(raw)) return [];
  return raw
    .map((segment) => {
      const start = Number(segment?.start ?? segment?.startTime ?? segment?.start_time ?? 0);
      const end = Number(segment?.end ?? segment?.endTime ?? segment?.end_time ?? start + 2);
      const text = String(segment?.text ?? segment?.sentence ?? "").trim();
      if (!text) return null;
      const safeStart = Number.isFinite(start) ? Math.max(0, start) : 0;
      const safeEnd = Number.isFinite(end) && end > safeStart ? end : safeStart + 2;
      return { start: safeStart, end: safeEnd, text };
    })
    .filter(Boolean);
}

function normalizeText(result) {
  if (!result) return "";
  if (typeof result === "string") return result.trim();
  return String(result.text || result.result?.text || "").trim();
}

/** Workers AI Whisper expects base64 audio; a raw byte array is coerced to a string and rejected. */
function toBase64(buffer) {
  const bytes = new Uint8Array(buffer);
  const chunk = 0x8000;
  let binary = "";
  for (let i = 0; i < bytes.length; i += chunk) {
    binary += String.fromCharCode(...bytes.subarray(i, i + chunk));
  }
  return btoa(binary);
}

function renderTranscript(result, format) {
  const text = normalizeText(result);
  const segments = normalizeSegments(result);

  if (format === "json") {
    return JSON.stringify({
      version: "1.0.0",
      text,
      segments: segments.map((s) => ({
        startTime: s.start,
        endTime: s.end,
        text: s.text,
      })),
    });
  }

  if (format === "text") {
    if (segments.length) return segments.map((s) => s.text).join(" ");
    return text;
  }

  if (format === "srt") {
    if (segments.length) {
      return segments.map((s, i) =>
        `${i + 1}\n${srtTimestamp(s.start)} --> ${srtTimestamp(s.end)}\n${s.text}`
      ).join("\n\n") + "\n";
    }
    if (text) return `1\n00:00:00,000 --> 99:00:00,000\n${text}\n`;
    return "";
  }

  // WebVTT
  if (result?.vtt && String(result.vtt).trim().startsWith("WEBVTT")) {
    return String(result.vtt);
  }
  if (segments.length) {
    const lines = ["WEBVTT", ""];
    for (const s of segments) {
      lines.push(`${vttTimestamp(s.start)} --> ${vttTimestamp(s.end)}`);
      lines.push(s.text.replace(/-->/g, "→"));
      lines.push("");
    }
    return lines.join("\n");
  }
  if (text) {
    return `WEBVTT\n\n00:00:00.000 --> 99:00:00.000\n${text.replace(/-->/g, "→")}\n`;
  }
  return "";
}

function vttTimestamp(seconds) {
  const total = Math.max(0, Number(seconds) || 0);
  const h = Math.floor(total / 3600);
  const m = Math.floor((total % 3600) / 60);
  const s = Math.floor(total % 60);
  const ms = Math.floor((total - Math.floor(total)) * 1000);
  const pad = (n, len = 2) => String(n).padStart(len, "0");
  return `${pad(h)}:${pad(m)}:${pad(s)}.${pad(ms, 3)}`;
}

function srtTimestamp(seconds) {
  return vttTimestamp(seconds).replace(".", ",");
}

// ------------------------------------------------------------------ helpers

function jsonResponse(payload, status) {
  return new Response(JSON.stringify(payload, null, 2), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "access-control-allow-origin": "*",
      "cache-control": status === 200 ? "no-store" : "no-store",
    },
  });
}

function corsHeaders() {
  return {
    "access-control-allow-origin": "*",
    "access-control-allow-methods": "GET, POST, OPTIONS",
    "access-control-allow-headers": "content-type",
    "access-control-max-age": "86400",
  };
}

function withCors(headers) {
  const out = new Headers(headers);
  out.set("access-control-allow-origin", "*");
  out.set("access-control-allow-methods", "GET, POST, OPTIONS");
  out.set("access-control-allow-headers", "content-type");
  return out;
}
