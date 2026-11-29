// GET /api/play-url?key=tracks/xxxx.mp3
// 응답: { url, expiresIn }
// 같은 사이트 안의 /api/stream 주소를 서명해서 돌려줍니다. (이퀄라이저·음량 보정이 가능하려면 소리가 같은 사이트에서 와야 합니다)
import { json, getUserToken } from "../_lib/auth.js";
import { sign } from "../_lib/sign.js";

export async function onRequestGet({ request, env }) {
  const token = await getUserToken(request, env);
  if (!token) return json({ error: "unauthorized" }, 401);

  const key = new URL(request.url).searchParams.get("key") || "";
  if (!/^tracks\/[0-9a-f-]{36}\.(mp3|wav)$/.test(key)) return json({ error: "bad key" }, 400);

  const expiresIn = 6 * 60 * 60; // 6시간
  const exp = Math.floor(Date.now() / 1000) + expiresIn;
  const sig = await sign(env, key + "|" + exp);
  return json({ url: "/api/stream?key=" + encodeURIComponent(key) + "&exp=" + exp + "&sig=" + sig, expiresIn });
}
