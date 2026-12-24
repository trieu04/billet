const fs = require('node:fs')
const path = require('node:path')

const baseConfig = require('./app.json').expo
// The store version comes from package.json; EAS manages build numbers remotely.
const { version } = require('./package.json')

/**
 * Google Maps on Android needs an API key restricted to the package name and signing SHA-1. It is
 * never committed: EAS and local builds read GOOGLE_MAPS_ANDROID_API_KEY. Without it the Android
 * build has no key and the app must not mount a Google map (it would crash).
 */
const googleMapsAndroidApiKey = process.env.GOOGLE_MAPS_ANDROID_API_KEY || ''

const appleSignInEnabled = process.env.EXPO_PUBLIC_APPLE_SIGN_IN_ENABLED === 'true'

/**
 * Firebase client configuration is never committed. EAS builds receive it through the file
 * environment variables GOOGLE_SERVICES_JSON and GOOGLE_SERVICE_INFO_PLIST; local development
 * builds read the ignored copies next to this file. Without them the app builds without push.
 */
function firebaseFile(environmentName, fileName) {
  const file = process.env[environmentName] || path.join(__dirname, fileName)
  return fs.existsSync(file) ? file : undefined
}

const googleServicesFile = firebaseFile('GOOGLE_SERVICES_JSON', 'google-services.json')
const googleServiceInfoPlist = firebaseFile('GOOGLE_SERVICE_INFO_PLIST', 'GoogleService-Info.plist')
const pushEnabled = Boolean(googleServicesFile || googleServiceInfoPlist)

const pushPlugins = pushEnabled
  ? [
      // Registered first so its manifest mod runs after expo-notifications has written the values.
      './plugins/with-firebase-notification-defaults',
      '@react-native-firebase/app',
      '@react-native-firebase/messaging',
      [
        'expo-notifications',
        {
          icon: './assets/icons/adaptive-icon-monochrome.png',
          color: '#8A4A2E',
          defaultChannel: 'default',
        },
      ],
      // React Native Firebase resolves the Firebase iOS SDK through Swift Package Manager, which
      // needs dynamic frameworks; static linkage embeds duplicate copies and fails to link.
      ['expo-build-properties', { ios: { useFrameworks: 'dynamic' } }],
    ]
  : []

module.exports = {
  ...baseConfig,
  version,
  plugins: [
    ...baseConfig.plugins,
    'expo-maps',
    ...pushPlugins,
    ...(appleSignInEnabled ? ['expo-apple-authentication'] : []),
    ['./plugins/with-optional-apple-authentication', { enabled: appleSignInEnabled }],
  ],
  ios: {
    ...baseConfig.ios,
    usesAppleSignIn: appleSignInEnabled,
    ...(googleServiceInfoPlist ? { googleServicesFile: googleServiceInfoPlist } : {}),
  },
  android: {
    ...baseConfig.android,
    ...(googleServicesFile ? { googleServicesFile } : {}),
    ...(googleMapsAndroidApiKey
      ? {
          config: {
            ...baseConfig.android?.config,
            googleMaps: { apiKey: googleMapsAndroidApiKey },
          },
        }
      : {}),
  },
  extra: {
    ...baseConfig.extra,
    pushEnabled,
    mapsAndroidKeyConfigured: Boolean(googleMapsAndroidApiKey),
  },
}
