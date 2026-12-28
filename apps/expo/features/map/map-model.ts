/** Moments map (F8): grouping saved coordinates into pins and clusters, independent of the map SDK. */

export type MapPoint = {
  id: string
  latitude: string
  longitude: string
  amountMinor: string
  mediaAssetId: string | null
  categoryId: string
  merchant: string | null
  occurredAt: string
}

export type MapPoints = { points: MapPoint[]; truncated: boolean }

export type MapCluster = {
  key: string
  latitude: number
  longitude: number
  points: MapPoint[]
  totalMinor: string
}

export type MapRegion = {
  latitude: number
  longitude: number
  latitudeDelta: number
  longitudeDelta: number
}

/** Grid cells across the visible height; points sharing a cell become one cluster. */
const CELLS_ACROSS = 8

/**
 * Clusters points on a grid sized from the visible span, so zooming out merges nearby pins into
 * "5 · 420k" and zooming in splits them. Cluster order is stable: newest point first.
 */
export function clusterPoints(points: MapPoint[], latitudeDelta: number): MapCluster[] {
  const cell = Math.max(latitudeDelta, 1e-6) / CELLS_ACROSS
  const cells = new Map<string, MapPoint[]>()
  for (const point of points) {
    const latitude = Number(point.latitude)
    const longitude = Number(point.longitude)
    if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) continue
    const key = `${Math.floor(latitude / cell)}:${Math.floor(longitude / cell)}`
    const members = cells.get(key)
    if (members) members.push(point)
    else cells.set(key, [point])
  }
  return [...cells.values()]
    .map((members) => {
      const sorted = [...members].sort(
        (a, b) => b.occurredAt.localeCompare(a.occurredAt) || b.id.localeCompare(a.id),
      )
      return {
        // Keyed by the newest member, so a pin keeps its identity while the grid shifts.
        key: sorted.length === 1 ? sorted[0].id : `cluster-${sorted[0].id}-${sorted.length}`,
        latitude: average(sorted.map((point) => Number(point.latitude))),
        longitude: average(sorted.map((point) => Number(point.longitude))),
        points: sorted,
        totalMinor: sorted.reduce((sum, point) => sum + BigInt(point.amountMinor), 0n).toString(),
      }
    })
    .sort((a, b) => b.points[0].occurredAt.localeCompare(a.points[0].occurredAt))
}

/** "5 · 420k" on a cluster; `format` decides the amount, or hides it. */
export function clusterLabel(cluster: MapCluster, format: (amountMinor: string) => string) {
  return `${cluster.points.length} · ${format(cluster.totalMinor)}`
}

/** A region showing every point with some margin, or null when there is nothing to show. */
export function regionFor(points: MapPoint[], padding = 1.4): MapRegion | null {
  const coordinates = points
    .map((point) => [Number(point.latitude), Number(point.longitude)] as const)
    .filter(([latitude, longitude]) => Number.isFinite(latitude) && Number.isFinite(longitude))
  if (!coordinates.length) return null
  const latitudes = coordinates.map(([latitude]) => latitude)
  const longitudes = coordinates.map(([, longitude]) => longitude)
  const [minLat, maxLat] = [Math.min(...latitudes), Math.max(...latitudes)]
  const [minLng, maxLng] = [Math.min(...longitudes), Math.max(...longitudes)]
  // About 1 km across for a single point, so the pin sits in a readable street view.
  const minimum = 0.01
  return {
    latitude: (minLat + maxLat) / 2,
    longitude: (minLng + maxLng) / 2,
    latitudeDelta: Math.max((maxLat - minLat) * padding, minimum),
    longitudeDelta: Math.max((maxLng - minLng) * padding, minimum),
  }
}

/** Words for the map's empty state (F5 style: what happened, then what to do). */
export const MAP_EMPTY = {
  title: 'Chưa có khoảnh khắc nào có vị trí trong tháng này',
  action: 'Gắn vị trí khi lưu để xem lại trên bản đồ',
} as const

function average(values: number[]) {
  return values.reduce((sum, value) => sum + value, 0) / values.length
}
