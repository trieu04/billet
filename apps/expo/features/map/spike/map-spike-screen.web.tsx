import { StyleSheet, Text, View } from 'react-native'

/** The map spike compares native map SDKs; neither library renders on web. */
export function MapSpikeScreen() {
  return (
    <View style={styles.box}>
      <Text>Spike bản đồ chỉ chạy trên iOS và Android.</Text>
    </View>
  )
}

const styles = StyleSheet.create({
  box: { alignItems: 'center', flex: 1, justifyContent: 'center' },
})
