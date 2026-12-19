// Electron returns BGRA on little-endian machines. Opaque black is not evidence of a usable frame.
export function hasVisiblePixels(bitmap: Uint8Array): boolean {
  for (let i = 0; i + 3 < bitmap.length; i += 4) {
    if (bitmap[i + 3] && (bitmap[i] || bitmap[i + 1] || bitmap[i + 2])) return true
  }
  return false
}

export function sourceForDisplay<T extends { display_id: string }>(sources: T[], id: number, count: number) {
  return sources.find(source => source.display_id === String(id)) ??
    (count === 1 && sources.length === 1 && !sources[0].display_id ? sources[0] : undefined)
}
