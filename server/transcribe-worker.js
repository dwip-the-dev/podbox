/**
 * PodBox optional transcribe endpoint — Cloudflare Worker.
 *
 * Many podcasts already publish a transcript in their RSS feed, and PodBox uses that first.
 * For episodes that do not, you can host this worker. It fetches the episode audio and asks
 * Cloudflare's Workers AI whisper model for a time-stamped transcript, then answers in WebVTT
 * so the app can sync it to the playhead line by line.
 *
 * Deploy:
 *   npm install -g wrangler
 *   wrangler login
 *   wrangler init podbox-transcribe     (or paste this file into an existing worker)
 *   wrangler deploy
 *   wrangler secret put ... (not required — Workers AI uses the account binding)
 *
 * Binding: add an `AI` binding (Workers AI) in wrangler.toml:
 *   [ai]
 *   binding = "AI"
 *
 * Then paste the worker URL into PodBox → Settings → Transcribe endpoint.
 */

const MODEL = '@cf/openai/whisper-large-v3-turbo';

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (request.method === 'OPTIONS') {
      return new Response(null, { headers: corsHeaders() });
    }

    if (url.pathname !== '/transcribe') {
      return new Response('PodBox transcribe worker. Try /transcribe?url=<audio url>', {
        status: 200,
        headers: {
          'content-type': 'text/plain; charset=utf-8',
          'access-control-allow-origin': '*',
        },
      });
    }

    const audioUrl = url.searchParams.get('url');
    if (!audioUrl) {
      return new Response('Missing ?url=', { status: 400, headers: corsHeaders() });
    }

    try {
      const audioResponse = await fetch(audioUrl, {
        headers: { 'user-agent': 'PodBox/1.0 (+https://github.com/dwip-the-dev/podbox)' },
      });
      if (!audioResponse.ok) {
        return new Response(`Could not fetch audio (${audioResponse.status})`, {
          status: 502,
          headers: corsHeaders(),
        });
      }

      const buffer = await audioResponse.arrayBuffer();

      // Whisper expects a byte array; Workers AI caps request bodies, so refuse anything
      // clearly too big (about 40 MB) instead of failing deep inside the model.
      if (buffer.byteLength > 40 * 1024 * 1024) {
        return new Response('Audio is too large for one request.', {
          status: 413,
          headers: corsHeaders(),
        });
      }

      const result = await env.AI.run(MODEL, {
        audio: [...new Uint8Array(buffer)],
        task: 'transcribe',
        return_timestamps: true,
      });

      const vtt = result.vtt || buildVtt(result);

      return new Response(vtt, {
        headers: {
          'content-type': 'text/vtt; charset=utf-8',
          'cache-control': 'public, max-age=3600',
          'access-control-allow-origin': '*',
        },
      });
    } catch (error) {
      return new Response(`Transcribe failed: ${error}`, { status: 500, headers: corsHeaders() });
    }
  },
};

function buildVtt(result) {
  const segments = result.segments || [];
  if (segments.length === 0 && result.text) {
    return `WEBVTT\n\n00:00:00.000 --> 99:00:00.000\n${result.text}\n`;
  }
  const lines = ['WEBVTT', ''];
  for (const segment of segments) {
    const start = segment.start ?? segment.startTime ?? 0;
    const end = segment.end ?? segment.endTime ?? start + 2;
    lines.push(`${timestamp(start)} --> ${timestamp(end)}`);
    lines.push(String(segment.text ?? '').trim());
    lines.push('');
  }
  return lines.join('\n');
}

function timestamp(seconds) {
  const total = Math.max(0, Number(seconds) || 0);
  const h = Math.floor(total / 3600);
  const m = Math.floor((total % 3600) / 60);
  const s = Math.floor(total % 60);
  const ms = Math.floor((total - Math.floor(total)) * 1000);
  const pad = (n, len) => String(n).padStart(len, '0');
  return `${pad(h, 2)}:${pad(m, 2)}:${pad(s, 2)}.${pad(ms, 3)}`;
}

function corsHeaders() {
  return {
    'content-type': 'text/plain; charset=utf-8',
    'access-control-allow-origin': '*',
  };
}
