const baseConfig = require('./app.json').expo
// The store version comes from package.json; EAS manages build numbers remotely.
const { version } = require('./package.json')

const appleSignInEnabled = process.env.EXPO_PUBLIC_APPLE_SIGN_IN_ENABLED === 'true'

module.exports = {
  ...baseConfig,
  version,
  plugins: [
    ...baseConfig.plugins,
    ...(appleSignInEnabled ? ['expo-apple-authentication'] : []),
    ['./plugins/with-optional-apple-authentication', { enabled: appleSignInEnabled }],
  ],
  ios: {
    ...baseConfig.ios,
    usesAppleSignIn: appleSignInEnabled,
  },
}
