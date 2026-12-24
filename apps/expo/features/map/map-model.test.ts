import { describe, expect, it } from 'vitest'

import { clusterLabel, clusterPoints, type MapPoint, regionFor } from './map-model'

const point = (id: string, latitude: string, longitude: string, amountMinor: string, day: number) =>
  ({
    id,
    latitude,
    longitude,
    amountMinor,
    mediaAssetId: null,
    categoryId: '1',
    merchant: null,
    occurredAt: `2026-12-${String(day).padStart(2, '0')}T05:00:00.000Z`,
  }) satisfies MapPoint

// Two cafés a few hundred metres apart in Hà Nội, one stall in Sài Gòn.
const points = [
  point('1', '21.028500', '105.854200', '45000', 3),
  point('2', '21.029900', '105.852100', '375000', 9),
  point('3', '10.776900', '106.700900', '60000', 5),
]

describe('clusterPoints', () => {
  it('merges nearby pins when zoomed out and labels the cluster', () => {
    const clusters = clusterPoints(points, 20)
    expect(clusters).toHaveLength(2)
    const hanoi = clusters.find((cluster) => cluster.points.length === 2)!
    expect(hanoi.points.map((item) => item.id)).toEqual(['2', '1'])
    expect(hanoi.totalMinor).toBe('420000')
    expect(clusterLabel(hanoi, (minor) => `${Number(minor) / 1000}k`)).toBe('2 · 420k')
  })

  it('splits them when zoomed in, keeping each pin keyed by its expense', () => {
    const clusters = clusterPoints(points, 0.005)
    expect(clusters.map((cluster) => cluster.key)).toEqual(['2', '3', '1'])
  })

  it('skips points without usable coordinates', () => {
    expect(clusterPoints([point('9', 'x', '105.8', '1', 1)], 1)).toEqual([])
  })
})

describe('regionFor', () => {
  it('fits every point with a margin', () => {
    const region = regionFor(points)!
    expect(region.latitude).toBeCloseTo(15.9034, 3)
    expect(region.latitudeDelta).toBeCloseTo((21.0299 - 10.7769) * 1.4, 3)
  })

  it('opens a street-level view around a single point and nothing for none', () => {
    expect(regionFor([points[0]])).toMatchObject({ latitudeDelta: 0.01, longitudeDelta: 0.01 })
    expect(regionFor([])).toBeNull()
  })
})
