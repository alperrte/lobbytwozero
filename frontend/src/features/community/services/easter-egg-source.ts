export function easterEggSource(value: string): string | null {
  if (value.length > 500) return null;
  try {
    const url = new URL(value);
    return url.protocol === "https:" && !url.username && !url.password && url.href.length <= 500 ? url.href : null;
  } catch {
    return null;
  }
}

export function splitEasterEggBody(body: string) {
  const content = body.trimEnd();
  const lastBreak = content.lastIndexOf("\n");
  const lastLine = content.slice(lastBreak + 1);
  const source = lastBreak >= 0 && lastLine.startsWith("Source:") ? easterEggSource(lastLine.slice(7).trim()) : null;
  return { description: source ? content.slice(0, lastBreak).trimEnd() : body, source };
}

export function easterEggBody(description: string, source: string): string {
  return `${description.trim()}\n\nSource: ${source}`;
}
