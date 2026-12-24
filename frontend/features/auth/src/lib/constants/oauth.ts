/**
 * Where /login may send the user after signing in, from its `next` parameter:
 * only the web app's own OAuth pages (MCP connector sign-in and consent).
 * Anything else, including absolute and protocol-relative URLs, is refused,
 * so `next` can't redirect off the site.
 */
export function safeOAuthNext(next: string | null | undefined): string | null {
  if (!next || !next.startsWith('/oauth/')) return null;
  if (next.includes('//') || next.includes('\\')) return null;
  for (let i = 0; i < next.length; i++) {
    if (next.charCodeAt(i) < 0x20 || next.charCodeAt(i) === 0x7f) return null;
  }
  return next;
}
