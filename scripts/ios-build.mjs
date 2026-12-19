import { spawnSync } from 'node:child_process'
if (process.platform !== 'darwin') throw new Error('iOS compilation requires macOS and Xcode. No iOS build was performed.')
const result = spawnSync('xcodebuild', ['-workspace', 'ios/App/App.xcworkspace', '-scheme', 'App', '-configuration', 'Debug', '-sdk', 'iphonesimulator', '-destination', 'generic/platform=iOS Simulator', '-derivedDataPath', 'ios/DerivedData', 'CODE_SIGNING_ALLOWED=NO', 'build'], { stdio: 'inherit' })
if (result.error) throw result.error
process.exit(result.status ?? 1)
