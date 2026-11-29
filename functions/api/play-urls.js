// GitHub 경로: functions/api/play-urls.js
// POST /api/play-urls   본문: { keys: ["tracks/....mp3", ...] }  (한 번에 최대 200개)
// 응답: { urls: { 곡키: 재생주소 }, expiresIn }
// 곡 목록을 불러올 때 재생 주소를 한꺼번에 미리 받아 두기 위한 API입니다. (곡을 누르고 재생이 시작되기까지의 대기 시간을 줄임)
import { json, getUserToken } from "../_lib/auth.js";
import { sign } from "../_lib/sign.js";

export async function onRequestPost({ request, env }) {
  const token = await getUserToken(request, env);
  if (!token) return json({ error: "unauthorized" }, 401);

  let keys;
  try {
    ({ keys } = await request.json());
  } catch {
    return json({ error: "bad request" }, 400);
  }
  if (!Array.isArray(keys) || keys.length > 200) return json({ error: "bad keys" }, 400);

  const expiresIn = 6 * 60 * 60; // 6시간
  const exp = Math.floor(Date.now() / 1000) + expiresIn;
  const urls = {};
  for (const key of keys) {
    if (!/^tracks\/[0-9a-f-]{36}\.(mp3|wav)$/.test(String(key))) continue;
    const sig = await sign(env, key + "|" + exp);
    urls[key] = "/api/stream?key=" + encodeURIComponent(key) + "&exp=" + exp + "&sig=" + sig;
  }
  return json({ urls, expiresIn });
}
