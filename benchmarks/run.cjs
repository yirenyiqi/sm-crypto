'use strict'

const fs = require('node:fs')
const path = require('node:path')
const {performance} = require('node:perf_hooks')
const workload = require('./workload.js')

function fixtures() {
  return Object.fromEntries(fs.readFileSync(path.join(__dirname, 'fixtures.properties'), 'utf8')
    .split(/\r?\n/).filter(line => line && !line.startsWith('#')).map(line => line.split('=')))
}

async function main() {
  const mode = process.argv[2]
  let mini
  try {
    let suite
    if (mode === 'js' || mode === 'mini_node') {
      const lib = mode === 'js' ? require('sm-crypto') : require('miniprogram-sm-crypto')
      suite = workload(lib, fixtures(), () => performance.now())
    } else if (mode === 'mini') {
      mini = await require('miniprogram-automator').connect({wsEndpoint: process.argv[3]})
      // This callback executes in the simulator's AppService, including the timers.
      const info = await mini.evaluate(f => {
        const makeSuite = require('workload.js')
        const lib = require('miniprogram_npm/miniprogram-sm-crypto/index.js')
        const clock = wx.getPerformance()
        getApp().benchmark = makeSuite(lib, f, () => clock.now())
        return {names: getApp().benchmark.names, SDKVersion: wx.getAppBaseInfo().SDKVersion,
          platform: wx.getDeviceInfo().platform}
      }, fixtures())
      console.error(JSON.stringify(info))
      suite = {names: info.names, run: name => mini.evaluate(op => getApp().benchmark.run(op), name)}
    } else {
      throw new Error('Usage: node run.cjs js | mini_node | mini ws://127.0.0.1:<port>')
    }
    for (const name of suite.names) {
      const samples = await suite.run(name)
      samples.forEach(({count, elapsed, checksum}, i) => {
        console.log([mode, name, i + 1, count, elapsed.toFixed(6), checksum].join(','))
      })
    }
  } finally {
    if (mini) await mini.disconnect()
  }
}

main().catch(error => { console.error(error); process.exitCode = 1 })
