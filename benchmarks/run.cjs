'use strict'

const fs = require('node:fs')
const path = require('node:path')
const {performance} = require('node:perf_hooks')
const workload = require('./workload.js')

const mode = process.argv[2]
if (mode !== 'js' && mode !== 'mini_node') throw new Error('Usage: node run.cjs js | mini_node')
const lib = mode === 'js' ? require('sm-crypto') : require('miniprogram-sm-crypto')
const fixtures = Object.fromEntries(fs.readFileSync(path.join(__dirname, 'fixtures.properties'), 'utf8')
  .split(/\r?\n/).filter(line => line && !line.startsWith('#')).map(line => line.split('=')))
const suite = workload(lib, fixtures, () => performance.now())
for (const name of suite.names) {
  suite.run(name).forEach(({count, elapsed, checksum}, i) => {
    console.log([mode, name, i + 1, count, elapsed.toFixed(6), checksum].join(','))
  })
}
