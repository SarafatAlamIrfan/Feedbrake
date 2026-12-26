/* Runs on Cloudflare. Answers with the newest released version, such as 2.7.0.
   The release page is used instead of GitHub's API, because the API limits lookups per address. */
const RELEASES = "https://github.com/SarafatAlamIrfan/Feedbrake/releases";

export async function onRequestGet() {
  const reply = (text, status, seconds) => new Response(text, { status, headers: {
    "Content-Type": "text/plain; charset=utf-8", "Cache-Control": `public, max-age=${seconds}`, "X-Robots-Tag": "noindex" } });
  try {
    const look = url => fetch(url, { method: "HEAD", redirect: "manual", headers: { "User-Agent": "feedbrake-website" } });
    const latest = await look(`${RELEASES}/latest`);
    const v = (latest.headers.get("Location") || "").match(/\/tag\/v(\d+(?:\.\d+)+)$/)?.[1];
    if (!v) return reply("unknown", 502, 0);
    /* a release has no files for the first minutes, while they are being built */
    const files = await Promise.all([`Feedbrake-v${v}.apk`, `Feedbrake-Lite-v${v}.apk`].map(f => look(`${RELEASES}/download/v${v}/${f}`)));
    if (files.some(f => f.status >= 400)) return reply("not ready", 503, 0);
    return reply(v, 200, 60);
  } catch {
    return reply("unknown", 502, 0);
  }
}
