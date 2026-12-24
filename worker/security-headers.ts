// 页面响应头：防跨来源嵌入，并以 Report-Only 下发全站内容安全策略。

/** app/index.html 里首屏防闪烁内联脚本的 SHA-256（base64） */
export const INLINE_SCRIPT_HASHES = ['sha256-QHr9isXbrVJXYGchQx4wc5DNKvE3vciJUEelxaYwlSs='] as const;

const join = (d: Record<string, string[]>) =>
  Object.entries(d)
    .map(([k, v]) => [k, ...v].join(' '))
    .join('; ');

/** 全站页面的内容安全策略（Report-Only） */
export function appCsp(): string {
  return join({
    'default-src': ["'self'"],
    'script-src': ["'self'", ...INLINE_SCRIPT_HASHES.map((h) => `'${h}'`)],
    'style-src': ["'self'", "'unsafe-inline'", 'https://fonts.googleapis.com'],
    'font-src': ["'self'", 'https://fonts.gstatic.com', 'data:'],
    'img-src': ["'self'", 'https:', 'data:', 'blob:'],
    'connect-src': ["'self'", 'https://fonts.googleapis.com', 'https://fonts.gstatic.com', 'https://api.github.com', 'https://itunes.apple.com'],
    'worker-src': ["'self'", 'blob:'],
    'frame-src': ["'self'"],
    'object-src': ["'none'"],
    'base-uri': ["'self'"],
    'frame-ancestors': ["'self'"],
  });
}

/**
 * 页面不许被别的来源嵌进 iframe（防点击劫持）。
 * 只处理 text/html：sw.js、接口与静态资源原样返回。
 */
export function applyHtmlSecurityHeaders(res: Response): Response {
  if (!res.headers.get('content-type')?.includes('text/html')) return res;
  const headers = new Headers(res.headers);
  headers.set('content-security-policy', "frame-ancestors 'self'; frame-src 'self'");
  headers.set('x-frame-options', 'SAMEORIGIN');
  headers.set('content-security-policy-report-only', appCsp());
  return new Response(res.body, { status: res.status, statusText: res.statusText, headers });
}
