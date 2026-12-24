import { lazy, Suspense } from 'react'

// Loaded on open only, so a dev client built before the map libraries were added still starts.
const MapSpikeScreen = lazy(() =>
  import('@/features/map/spike/map-spike-screen').then((module) => ({
    default: module.MapSpikeScreen,
  })),
)

export default function MapSpikeRoute() {
  return (
    <Suspense fallback={null}>
      <MapSpikeScreen />
    </Suspense>
  )
}
