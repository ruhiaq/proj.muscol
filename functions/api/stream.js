// GET /api/stream?key=...&exp=...&sig=...
// B2의 곡을 서버가 받아 그대로 전달합니다. (Range 요청을 지원해서 재생 위치 이동이 가능)
// 서명이 맞고 유효 시간 안일 때만 동작하므로 별도 로그인 헤더가 필요 없습니다.
import { verify } from "../_lib/sign.js";
import { presign } from "../_lib/b2.js";

export async function onRequestGet({ request, env }) {
  const u = new URL(request.url);
  const key = u.searchParams.get("key") || "";
  const exp = Number(u.searchParams.get("exp"));
  const sig = u.searchParams.get("sig") || "";
  if (!/^tracks\/[0-9a-f-]{36}\.(mp3|wav)$/.test(key) || !(exp > Date.now() / 1000)) return new Response("forbidden", { status: 403 });
  if (!(await verify(env, key + "|" + exp, sig))) return new Response("forbidden", { status: 403 });

  const headers = {};
  const range = request.headers.get("Range");
  if (range) headers.Range = range;
  const res = await fetch(await presign(env, "GET", key, 600), { headers });
  if (!res.ok) return new Response("upstream " + res.status, { status: res.status === 416 ? 416 : 502 });

  const h = new Headers({
    "Content-Type": key.endsWith(".wav") ? "audio/wav" : "audio/mpeg",
    "Accept-Ranges": "bytes",
    "Cache-Control": "private, max-age=3600",
  });
  for (const k of ["Content-Length", "Content-Range"]) {
    const v = res.headers.get(k);
    if (v) h.set(k, v);
  }
  return new Response(res.body, { status: res.status, headers: h });
}
