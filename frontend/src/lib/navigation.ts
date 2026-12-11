/**
 * Only same-origin relative paths may be used as a post-login destination (open-redirect protection).
 */
export function safeReturnTo(value: string | null | undefined, fallback = '/'): string {
  if (!value) {
    return fallback;
  }
  const isRelative = value.startsWith('/') && !value.startsWith('//') && !value.includes('\\');
  return isRelative ? value : fallback;
}
