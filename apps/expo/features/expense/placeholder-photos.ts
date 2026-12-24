import { Image, type ImageSourcePropType } from 'react-native'
import { placeholderCatalog } from './placeholder-catalog.generated'
import { pickVariantPerMotif } from './placeholder-selection'

export type PlaceholderPhoto = {
  id: string
  // Identifies the content; variants of one motif only differ in colour.
  motifId: string
  // Matches `Category.code` so the review screen can preselect the category.
  categoryCode: string
  label: string
  source: ImageSourcePropType
  thumbnail: ImageSourcePropType
}

// Sample photos for people who would rather not take one. Regenerate the files and the
// catalog with `pnpm generate:placeholders`.
export const placeholderPhotos: PlaceholderPhoto[] = placeholderCatalog

export function pickPlaceholderPhotos() {
  return pickVariantPerMotif(placeholderPhotos)
}

export function placeholderPhotoUri(photo: PlaceholderPhoto) {
  const { source } = photo
  // react-native-web has no `resolveAssetSource`; there a bundled image is already a URL or `{ uri }`.
  if (typeof Image.resolveAssetSource === 'function') return Image.resolveAssetSource(source)?.uri
  if (typeof source === 'string') return source
  if (source && typeof source === 'object' && !Array.isArray(source) && 'uri' in source)
    return source.uri
  return undefined
}
