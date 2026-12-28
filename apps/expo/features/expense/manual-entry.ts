import { router } from 'expo-router'

import { placeholderPhotos, placeholderPhotoUri } from './placeholder-photos'

/**
 * "Nhập tay": opens the review form with a neutral sample photo, the same path as choosing a
 * sample on the camera screen, for people who would rather not take a photo (BR-13).
 */
export function openManualEntry(mode: 'push' | 'replace' = 'push') {
  const photo =
    placeholderPhotos.find((item) => item.categoryCode === 'other') ?? placeholderPhotos[0]
  const imageUri = photo ? placeholderPhotoUri(photo) : undefined
  if (!photo || !imageUri) {
    router[mode]('/capture')
    return
  }
  router[mode]({
    pathname: '/review',
    params: { imageUri, capturedAt: new Date().toISOString(), categoryCode: photo.categoryCode },
  })
}
