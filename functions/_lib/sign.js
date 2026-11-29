// 재생 주소에 붙이는 서명(HMAC). 별도 비밀 값 없이 B2_APP_KEY로 만듭니다.
const enc = new TextEncoder();

export async function sign(env, text) {
  const k = await crypto.subtle.importKey("raw", enc.encode(env.B2_APP_KEY), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const mac = await crypto.subtle.sign("HMAC", k, enc.encode(text));
  return [...new Uint8Array(mac)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

export async function verify(env, text, sig) {
  const good = await sign(env, text);
  if (good.length !== sig.length) return false;
  let diff = 0;
  for (let i = 0; i < good.length; i++) diff |= good.charCodeAt(i) ^ sig.charCodeAt(i);
  return diff === 0;
}
