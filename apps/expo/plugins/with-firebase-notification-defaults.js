const { withAndroidManifest } = require('expo/config-plugins')

/**
 * expo-notifications and @react-native-firebase/messaging both declare the FCM default
 * notification channel and color. Keep the app's values (set by expo-notifications) and tell the
 * manifest merger to replace the library defaults instead of failing.
 */
const REPLACEMENTS = {
  'com.google.firebase.messaging.default_notification_channel_id': 'android:value',
  'com.google.firebase.messaging.default_notification_color': 'android:resource',
  'com.google.firebase.messaging.default_notification_icon': 'android:resource',
}

module.exports = function withFirebaseNotificationDefaults(config) {
  return withAndroidManifest(config, (current) => {
    const manifest = current.modResults.manifest
    manifest.$['xmlns:tools'] ??= 'http://schemas.android.com/tools'
    for (const application of manifest.application ?? []) {
      for (const item of application['meta-data'] ?? []) {
        const attribute = REPLACEMENTS[item.$['android:name']]
        if (attribute) item.$['tools:replace'] = attribute
      }
    }
    return current
  })
}
