/* oxlint-disable react/purity -- the spike times render work on purpose */
/**
 * Development-only spike (F8, GĐ 6): compares `expo-maps` and `react-native-maps` with photo pins
 * and the shared clustering model. Synthetic points only; nothing here reaches the real journal.
 * Metrics go to the Metro log with the `[map-spike]` prefix.
 */
import Constants from 'expo-constants'
import { Image as ExpoImage, type ImageRef } from 'expo-image'
import { AppleMaps, GoogleMaps } from 'expo-maps'
import { router } from 'expo-router'
import { useEffect, useMemo, useRef, useState } from 'react'
import {
  type ImageSourcePropType,
  Image,
  Platform,
  Pressable,
  StyleSheet,
  Text,
  useWindowDimensions,
  View,
} from 'react-native'
import RNMapView, { Marker, type Region } from 'react-native-maps'
import { SafeAreaView } from 'react-native-safe-area-context'

import { placeholderPhotos } from '@/features/expense/placeholder-photos'
import { colors, fonts } from '@/features/ui/theme'

import {
  clusterLabel,
  clusterPoints,
  type MapCluster,
  type MapPoint,
  regionFor,
} from '../map-model'

type Library = 'expo-maps' | 'react-native-maps'

const HANOI = { latitude: 21.0285, longitude: 105.8542 }

/** Deterministic points scattered over central Hà Nội, so every run compares the same layout. */
function syntheticPoints(count: number): MapPoint[] {
  let seed = 42
  const random = () => {
    seed = (seed * 1664525 + 1013904223) % 4294967296
    return seed / 4294967296
  }
  return Array.from({ length: count }, (_, index) => ({
    id: String(index + 1),
    latitude: (HANOI.latitude + (random() - 0.5) * 0.12).toFixed(6),
    longitude: (HANOI.longitude + (random() - 0.5) * 0.14).toFixed(6),
    amountMinor: String(Math.round(10 + random() * 490) * 1000),
    mediaAssetId: String(index + 1),
    categoryId: '1',
    merchant: null,
    occurredAt: new Date(Date.UTC(2026, 11, 1 + (index % 28), 5, index % 60)).toISOString(),
  }))
}

const compact = (minor: string) => `${Math.round(Number(minor) / 1000)}k`

function thumbnailFor(point: MapPoint): ImageSourcePropType | undefined {
  const photos = placeholderPhotos
  return photos[Number(point.id) % photos.length]?.thumbnail
}

/** Longitude span on screen for a zoom level (Web Mercator, 256-point tiles). */
function spanForZoom(zoom: number, width: number) {
  return (width * 360) / (256 * 2 ** zoom)
}

function zoomForSpan(longitudeDelta: number, width: number) {
  return Math.log2((width * 360) / (256 * longitudeDelta))
}

function log(event: string, data: Record<string, unknown>) {
  console.log(`[map-spike] ${event} ${JSON.stringify(data)}`)
}

/** JS frame rate over the last second, sampled with requestAnimationFrame. */
function useJsFps() {
  const [fps, setFps] = useState(0)
  useEffect(() => {
    let frames = 0
    let start = performance.now()
    let handle = requestAnimationFrame(function tick(now) {
      frames += 1
      if (now - start >= 1000) {
        setFps(Math.round((frames * 1000) / (now - start)))
        frames = 0
        start = now
      }
      handle = requestAnimationFrame(tick)
    })
    return () => cancelAnimationFrame(handle)
  }, [])
  return fps
}

export function MapSpikeScreen() {
  const [library, setLibrary] = useState<Library>(
    Platform.OS === 'ios' ? 'expo-maps' : 'react-native-maps',
  )
  const [count, setCount] = useState(300)
  const [clustered, setClustered] = useState(true)
  const [selected, setSelected] = useState<string | null>(null)
  const fps = useJsFps()
  const points = useMemo(() => syntheticPoints(count), [count])
  const androidKey = Boolean(Constants.expoConfig?.extra?.mapsAndroidKeyConfigured)

  if (!__DEV__) return null

  const mapAvailable = Platform.OS === 'ios' || (Platform.OS === 'android' && androidKey)
  const appleMapsSupported =
    Platform.OS !== 'ios' || Number.parseInt(String(Platform.Version), 10) >= 17

  return (
    <SafeAreaView edges={['top', 'bottom']} style={styles.safe}>
      <View style={styles.toolbar}>
        <Pressable accessibilityRole="button" onPress={() => router.back()} style={styles.chip}>
          <Text style={styles.chipText}>Đóng</Text>
        </Pressable>
        {(['expo-maps', 'react-native-maps'] as const).map((value) => (
          <Pressable
            accessibilityRole="radio"
            accessibilityState={{ checked: library === value }}
            key={value}
            onPress={() => setLibrary(value)}
            style={[styles.chip, library === value && styles.chipOn]}
          >
            <Text style={styles.chipText}>{value}</Text>
          </Pressable>
        ))}
      </View>
      <View style={styles.toolbar}>
        {[300, 1000].map((value) => (
          <Pressable
            accessibilityRole="radio"
            accessibilityState={{ checked: count === value }}
            key={value}
            onPress={() => setCount(value)}
            style={[styles.chip, count === value && styles.chipOn]}
          >
            <Text style={styles.chipText}>{value} ghim</Text>
          </Pressable>
        ))}
        <Pressable
          accessibilityRole="switch"
          accessibilityState={{ checked: clustered }}
          onPress={() => setClustered((value) => !value)}
          style={[styles.chip, clustered && styles.chipOn]}
        >
          <Text style={styles.chipText}>Gom cụm</Text>
        </Pressable>
        <Text style={styles.fps}>JS {fps} fps</Text>
      </View>
      <View style={styles.map}>
        {!mapAvailable ? (
          <Text style={styles.note}>
            Android chưa có GOOGLE_MAPS_ANDROID_API_KEY nên không mở bản đồ Google (sẽ crash).
          </Text>
        ) : library === 'expo-maps' && !appleMapsSupported ? (
          <Text style={styles.note}>expo-maps cần iOS 17 trở lên.</Text>
        ) : library === 'expo-maps' ? (
          <ExpoMapsSpike
            clustered={clustered}
            key={`expo-${count}`}
            onSelect={setSelected}
            points={points}
          />
        ) : (
          <RNMapsSpike
            clustered={clustered}
            key={`rn-${count}`}
            onSelect={setSelected}
            points={points}
          />
        )}
      </View>
      <Text numberOfLines={1} style={styles.status}>
        {selected ? `Đã chọn: ${selected}` : 'Chạm ghim hoặc cụm để kiểm sự kiện chạm'}
      </Text>
    </SafeAreaView>
  )
}

type SpikeProps = {
  clustered: boolean
  onSelect(label: string): void
  points: MapPoint[]
}

function useClusters(points: MapPoint[], latitudeDelta: number, clustered: boolean, tag: string) {
  return useMemo(() => {
    const started = performance.now()
    const clusters: MapCluster[] = clustered
      ? clusterPoints(points, latitudeDelta)
      : points.map((point) => ({
          key: point.id,
          latitude: Number(point.latitude),
          longitude: Number(point.longitude),
          points: [point],
          totalMinor: point.amountMinor,
        }))
    log('clusters', {
      lib: tag,
      points: points.length,
      pins: clusters.length,
      ms: Math.round((performance.now() - started) * 10) / 10,
    })
    return clusters
  }, [clustered, latitudeDelta, points, tag])
}

function selectedLabel(cluster: MapCluster | undefined) {
  if (!cluster) return 'không rõ'
  return cluster.points.length > 1
    ? `cụm ${clusterLabel(cluster, compact)}`
    : `khoản #${cluster.points[0].id} · ${compact(cluster.totalMinor)}`
}

/** expo-maps: annotations take an ImageRef icon or text; no custom views, no built-in clusters. */
function ExpoMapsSpike({ clustered, onSelect, points }: SpikeProps) {
  const { width } = useWindowDimensions()
  const initial = regionFor(points)
  const [zoom, setZoom] = useState(() =>
    initial ? zoomForSpan(initial.longitudeDelta, width) : 12,
  )
  const latitudeDelta = spanForZoom(zoom, width) * Math.cos((HANOI.latitude * Math.PI) / 180)
  const clusters = useClusters(points, latitudeDelta, clustered, 'expo-maps')
  const [icons, setIcons] = useState<Map<number, ImageRef> | null>(null)
  const mounted = useRef(performance.now())
  const zoomTimer = useRef<ReturnType<typeof setTimeout> | null>(null)

  useEffect(() => {
    let active = true
    const started = performance.now()
    // Annotation icons are shown at the image's own size, so load thumbnails already small.
    void Promise.all(
      placeholderPhotos.map((photo, index) =>
        ExpoImage.loadAsync(photo.thumbnail as number, { maxWidth: 96, maxHeight: 96 }).then(
          (image) => [index, image] as const,
        ),
      ),
    ).then((loaded) => {
      if (!active) return
      setIcons(new Map(loaded))
      log('icons', {
        lib: 'expo-maps',
        images: loaded.length,
        ms: Math.round(performance.now() - started),
      })
    })
    return () => {
      active = false
    }
  }, [])

  useEffect(() => {
    if (icons)
      log('annotations', {
        lib: 'expo-maps',
        sinceMountMs: Math.round(performance.now() - mounted.current),
      })
  }, [icons])

  const byKey = new Map(clusters.map((cluster) => [cluster.key, cluster]))
  const annotations = icons
    ? clusters.map((cluster) =>
        cluster.points.length > 1
          ? {
              id: cluster.key,
              coordinates: { latitude: cluster.latitude, longitude: cluster.longitude },
              text: clusterLabel(cluster, compact),
              backgroundColor: colors.text,
              textColor: colors.card,
            }
          : {
              id: cluster.key,
              coordinates: { latitude: cluster.latitude, longitude: cluster.longitude },
              icon: icons.get(Number(cluster.key) % placeholderPhotos.length),
            },
      )
    : []
  // Set once: passing a new camera on every re-cluster would snap the map back.
  const [camera] = useState(() => ({
    coordinates: initial ? { latitude: initial.latitude, longitude: initial.longitude } : HANOI,
    zoom,
  }))
  const onCameraMove = (event: { zoom: number }) => {
    // Re-cluster once the camera settles, not on every frame of a pinch.
    if (zoomTimer.current) clearTimeout(zoomTimer.current)
    zoomTimer.current = setTimeout(() => setZoom(Math.round(event.zoom * 2) / 2), 200)
  }

  if (Platform.OS === 'ios')
    return (
      <AppleMaps.View
        annotations={annotations}
        cameraPosition={camera}
        onAnnotationClick={(annotation) => onSelect(selectedLabel(byKey.get(annotation.id ?? '')))}
        onCameraMove={onCameraMove}
        style={StyleSheet.absoluteFill}
      />
    )
  return (
    <GoogleMaps.View
      cameraPosition={camera}
      markers={annotations.map((annotation) => ({
        id: annotation.id,
        coordinates: annotation.coordinates,
        icon: 'icon' in annotation ? annotation.icon : undefined,
        title: 'text' in annotation ? annotation.text : undefined,
      }))}
      onCameraMove={onCameraMove}
      onMarkerClick={(marker) => onSelect(selectedLabel(byKey.get(marker.id ?? '')))}
      style={StyleSheet.absoluteFill}
    />
  )
}

/** react-native-maps: markers are React views, so round photo pins and cluster bubbles are easy. */
function RNMapsSpike({ clustered, onSelect, points }: SpikeProps) {
  const initial = regionFor(points)
  const [region, setRegion] = useState<Region | null>(initial)
  const clusters = useClusters(points, region?.latitudeDelta ?? 0.1, clustered, 'react-native-maps')
  // Custom marker views must re-render until their image is drawn; then freeze them.
  const [frozen, setFrozen] = useState<MapCluster[] | null>(null)
  const tracking = frozen !== clusters
  const mounted = useRef(performance.now())

  useEffect(() => {
    const timer = setTimeout(() => setFrozen(clusters), 1500)
    return () => clearTimeout(timer)
  }, [clusters])

  return (
    <RNMapView
      initialRegion={initial ?? undefined}
      onMapLoaded={() =>
        log('mapLoaded', {
          lib: 'react-native-maps',
          sinceMountMs: Math.round(performance.now() - mounted.current),
        })
      }
      onMapReady={() =>
        log('mapReady', {
          lib: 'react-native-maps',
          sinceMountMs: Math.round(performance.now() - mounted.current),
        })
      }
      onRegionChangeComplete={(next) => setRegion(next)}
      style={StyleSheet.absoluteFill}
    >
      {clusters.map((cluster) => (
        <Marker
          coordinate={{ latitude: cluster.latitude, longitude: cluster.longitude }}
          key={cluster.key}
          onPress={() => onSelect(selectedLabel(cluster))}
          tracksViewChanges={tracking}
        >
          {cluster.points.length > 1 ? (
            <View style={styles.bubble}>
              <Text style={styles.bubbleText}>{clusterLabel(cluster, compact)}</Text>
            </View>
          ) : (
            <View style={styles.pin}>
              <Image source={thumbnailFor(cluster.points[0])} style={styles.pinPhoto} />
            </View>
          )}
        </Marker>
      ))}
    </RNMapView>
  )
}

const styles = StyleSheet.create({
  bubble: {
    backgroundColor: colors.text,
    borderColor: colors.card,
    borderRadius: 16,
    borderWidth: 2,
    paddingHorizontal: 10,
    paddingVertical: 5,
  },
  bubbleText: { color: colors.card, fontFamily: fonts.semibold, fontSize: 12 },
  chip: {
    backgroundColor: colors.chip,
    borderRadius: 14,
    paddingHorizontal: 10,
    paddingVertical: 7,
  },
  chipOn: { backgroundColor: colors.peach },
  chipText: { color: colors.text, fontFamily: fonts.medium, fontSize: 12 },
  fps: { color: colors.textSecondary, fontFamily: fonts.medium, fontSize: 12, marginLeft: 'auto' },
  map: { flex: 1, justifyContent: 'center' },
  note: { color: colors.text, fontFamily: fonts.medium, padding: 24, textAlign: 'center' },
  pin: {
    backgroundColor: colors.card,
    borderRadius: 22,
    height: 44,
    padding: 2,
    width: 44,
  },
  pinPhoto: { borderRadius: 20, height: 40, width: 40 },
  safe: { backgroundColor: colors.canvas, flex: 1 },
  status: { color: colors.text, fontFamily: fonts.medium, fontSize: 13, padding: 12 },
  toolbar: { alignItems: 'center', flexDirection: 'row', flexWrap: 'wrap', gap: 6, padding: 8 },
})
