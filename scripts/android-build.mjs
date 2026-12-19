import { spawnSync } from 'node:child_process'
import { fileURLToPath } from 'node:url'
const tasks = { debug: 'assembleDebug', release: 'signedReleaseBundle', unsigned: 'bundleRelease' }
const task = tasks[process.argv[2]]
if (!task) throw new Error('Choose debug, release or unsigned')
const windows = process.platform === 'win32'
const result = spawnSync(windows ? '.\\gradlew.bat' : './gradlew', [task, '--console=plain'], {
  cwd: fileURLToPath(new URL('../android/', import.meta.url)), stdio: 'inherit', shell: windows,
})
if (result.error) throw result.error
process.exit(result.status ?? 1)
