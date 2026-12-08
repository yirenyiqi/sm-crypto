'use strict'

const assert = require('node:assert/strict')
const readline = require('node:readline')
const {sm2, sm3, sm4} = require('sm-crypto')
const utils = require('sm-crypto/src/sm2/utils')
const {BigInteger} = require('jsbn')
const replies = readline.createInterface({input: process.stdin})[Symbol.asyncIterator]()
const counts = {SM2: 0, SM3: 0, SM4: 0}
let group

function equal(actual, expected, label) {
  assert.deepStrictEqual(actual, expected, label)
  counts[group]++
}

function wire(value) {
  if (Buffer.isBuffer(value)) return {byteType: 'buffer', hex: value.toString('hex')}
  if (value instanceof Uint8Array) return {byteType: 'bytes', hex: Buffer.from(value).toString('hex')}
  if (value instanceof Uint16Array) return {byteType: 'ints', hex: Buffer.from(value).toString('hex')}
  if (value instanceof BigInteger) return value.toString(16)
  if (Array.isArray(value)) return value.map(wire)
  if (value && typeof value === 'object') {
    return Object.fromEntries(Object.entries(value).map(([k, v]) => [k, wire(v)]))
  }
  return value
}

async function java(op, ...args) {
  process.stdout.write(JSON.stringify({op, args: args.map(wire)}) + '\n')
  const line = await replies.next()
  if (line.done) throw new Error('Java closed the comparison channel')
  return JSON.parse(line.value)
}

async function compare(fn, op, ...args) {
  let expected
  try { expected = {value: fn(...args)} } catch (err) { expected = {error: err.message} }
  equal(await java(op, ...args), expected, op + ' ' + JSON.stringify(args.map(wire)).slice(0, 160))
}

async function runSm3() {
  group = 'SM3'
  for (const msg of ['', ' ', '国密🧪', '𠀀\u{40000}\u{10ffff}', '\ud800',
    ...[0, 1, 55, 56, 63, 64, 65, 1025].map(n => Buffer.alloc(n, 0xec)),
    [0, 128, 255], new Uint8Array([255, 0]), new Uint16Array([128, 255])]) {
    await compare(sm3, 'sm3', msg)
    for (const key of ['1af', Buffer.alloc(65, 0x9c), [], new Uint8Array(64)]) {
      await compare(sm3, 'sm3', msg, {key, mode: 'hmac'})
    }
  }
  for (const options of [{}, {key: ''}, {mode: 'other', key: '00'}, {mode: '', key: [1, 2]}]) {
    await compare(sm3, 'sm3', 'abc', options)
  }
}

async function runSm4() {
  group = 'SM4'
  const keyHex = '0123456789abcdeffedcba9876543210'
  const keyBytes = Buffer.from(keyHex, 'hex')
  const ivHex = 'fedcba98765432100123456789abcdef'
  const ivBytes = Uint8Array.from(Buffer.from(ivHex, 'hex'))
  for (const msg of ['', ' ', '加密🧪\u0000', '\u{40000}\u{10ffff}', [0, 128, 255],
    ...[15, 16, 17, 31, 32, 33, 257].map(n => Uint8Array.from({length: n}, (_, i) => i * 73))]) {
    await compare(sm4.encrypt, 'encrypt', msg, keyHex)
    const defaultCipher = sm4.encrypt(msg, keyHex)
    await compare(sm4.decrypt, 'decrypt', defaultCipher, keyHex)
    for (const options of [{}, {mode: 'ecb', padding: 'pkcs#5'}, {mode: 'cbc', iv: ivHex},
      {mode: 'cbc', iv: ivBytes, padding: 'pkcs#5'}, {padding: 'none'},
      {mode: 'cbc', iv: Array.from(ivBytes), padding: 'none'}, {mode: 'unknown', padding: null}]) {
      for (const output of ['string', 'array']) {
        const opts = {...options, output}
        const key = output === 'array' ? keyBytes : keyHex
        const cipher = sm4.encrypt(msg, key, opts)
        await compare(sm4.encrypt, 'encrypt', msg, key, opts)
        await compare(sm4.decrypt, 'decrypt', cipher, key, opts)
      }
    }
  }
  for (const opts of [{mode: 'cbc'}, {mode: 'cbc', iv: [1]}, {mode: 'cbc', iv: '01'}]) {
    await compare(sm4.encrypt, 'encrypt', 'x', keyHex, opts)
  }
  await compare(sm4.encrypt, 'encrypt', 'x', '123')
  await compare(sm4.encrypt, 'encrypt', '\ud800', keyHex)
  await compare(sm4.encrypt, 'encrypt', 'odd hex', keyHex.slice(0, -1))
  for (const cipher of ['', 'abc', '00'.repeat(16), 'ef'.repeat(17)]) {
    await compare(sm4.decrypt, 'decrypt', cipher, keyHex, {output: 'array'})
  }
  for (const block of [Buffer.alloc(16), Buffer.alloc(32, 32), Buffer.alloc(16, 17)]) {
    const cipher = sm4.encrypt(block, keyHex, {padding: 'none'})
    await compare(sm4.decrypt, 'decrypt', cipher, keyHex, {output: 'array'})
  }
}

async function runSm2() {
  group = 'SM2'
  const exports = ['generateKeyPairHex', 'compressPublicKeyHex', 'comparePublicKeyHex', 'doEncrypt',
    'doDecrypt', 'doSignature', 'doVerifySignature', 'getPublicKeyFromPrivateKey', 'getPoint', 'verifyPublicKey']
  equal(Object.keys(sm2).sort(), exports.sort(), 'covered npm SM2 exports')
  const rng = {nextBytes(bytes) { for (let i = 0; i < bytes.length; i++) bytes[i] = (211 + 19 * i) & 255 }}
  for (const args of [['1234'], ['-1a', 16], [[255, 128, 0]], [256, rng], [129, rng], [16, 8, rng], [64, 0, rng]]) {
    await compare(sm2.generateKeyPairHex, 'generateKeyPairHex', ...args)
  }
  const jsPair = sm2.generateKeyPairHex()
  const jPair = (await java('generateKeyPairHex')).value
  const point = (await java('getPoint')).value
  for (const pair of [jPair, jsPair, point]) {
    equal(sm2.getPublicKeyFromPrivateKey(pair.privateKey), pair.publicKey, 'key derivation')
    await compare(sm2.getPublicKeyFromPrivateKey, 'getPublicKeyFromPrivateKey', pair.privateKey)
  }
  equal(BigInt('0x' + point.k), BigInt('0x' + point.privateKey), 'point scalar')
  equal(BigInt('0x' + point.x1), BigInt('0x' + point.publicKey.slice(2, 66)), 'point x')
  const {privateKey, publicKey} = jsPair
  const compressed = sm2.compressPublicKeyHex(publicKey)
  for (const key of [publicKey, publicKey.toUpperCase(), compressed, '06' + publicKey.slice(2),
    '07' + publicKey.slice(2), jPair.publicKey, '', '00', '02', '04' + '00'.repeat(64), 'gg' + publicKey.slice(2)]) {
    await compare(sm2.verifyPublicKey, 'verifyPublicKey', key)
    await compare(sm2.comparePublicKeyHex, 'comparePublicKeyHex', publicKey, key)
  }
  await compare(sm2.compressPublicKeyHex, 'compressPublicKeyHex', publicKey.toUpperCase())
  await compare(sm2.compressPublicKeyHex, 'compressPublicKeyHex', compressed)
  await compare(sm2.compressPublicKeyHex, 'compressPublicKeyHex', publicKey.slice(0, 128) + '1-')
  await compare(sm2.doEncrypt, 'doEncrypt', 'test', '00')

  for (const msg of ['', '   ', '国密🧪\u{40000}', [0, 128, 255], new Uint16Array([255, 128, 1]),
    ...[31, 32, 33, 64, 65, 192].map(n => Buffer.alloc(n, 0xab))]) {
    for (const mode of [0, 1]) {
      // Capture the actual random key generated by npm, without replacing its entropy source.
      const original = utils.generateKeyPairHex
      let ephemeral, cipher
      try {
        utils.generateKeyPairHex = (...args) => (ephemeral = original(...args))
        cipher = sm2.doEncrypt(msg, compressed, mode)
      } finally { utils.generateKeyPairHex = original }
      equal((await java('encryptWithEphemeral', msg, compressed, mode, ephemeral.privateKey)).value,
        cipher, 'identical SM2 ciphertext with shared ephemeral key')
      const jCipher = (await java('doEncrypt', msg, compressed, mode)).value
      const bytes = Array.from(typeof msg === 'string' ? Buffer.from(msg) : msg)
      equal(sm2.doDecrypt(jCipher, privateKey, mode, {output: 'array'}), bytes, 'Java encrypt -> JS decrypt')
      await compare(sm2.doDecrypt, 'doDecrypt', cipher.toUpperCase(), privateKey, mode, {output: 'array'})
      await compare(sm2.doDecrypt, 'doDecrypt', cipher, privateKey, mode)
      const changed = cipher.slice(0, -1) + (cipher.endsWith('0') ? '1' : '0')
      await compare(sm2.doDecrypt, 'doDecrypt', changed, privateKey, mode, {output: 'array'})
    }
  }
  const defaultCipher = (await java('doEncrypt', 'default mode', publicKey)).value
  equal(sm2.doDecrypt(defaultCipher, privateKey), 'default mode', 'default Java encryption')
  await compare(sm2.doDecrypt, 'doDecrypt', sm2.doEncrypt('default mode', publicKey), privateKey)
  for (const cipher of ['', 'a', 'z'.repeat(192), '00'.repeat(96), '04' + defaultCipher, defaultCipher.slice(1)]) {
    await compare(sm2.doDecrypt, 'doDecrypt', cipher, privateKey)
    await compare(sm2.doDecrypt, 'doDecrypt', cipher, privateKey, 1, {output: 'array'})
  }

  const defaultSig = (await java('doSignature', '默认', privateKey)).value
  equal(sm2.doVerifySignature('默认', defaultSig, publicKey), true, 'Java default signature -> JS')
  await compare(sm2.doVerifySignature, 'doVerifySignature', '默认', sm2.doSignature('默认', privateKey), publicKey)
  for (const msg of ['', '签名🧪', [0, 128, 255], new Uint8Array([128, 254]), Buffer.from([255, 0])]) {
    for (const options of [{}, {hash: false}, {der: true}, {der: true, hash: false},
      {publicKey: compressed, userId: ''}, {publicKey: publicKey.slice(2), userId: '用户🧪'}]) {
      const pts = [sm2.getPoint(), sm2.getPoint()]
      const withPool = {...options, pointPool: pts.slice()}
      const before = wire(withPool)
      const jsSig = sm2.doSignature(msg, privateKey, withPool)
      equal((await java('signAndCount', msg, privateKey, before)).value, [jsSig, 1],
        'identical signature and LIFO consumption')
      const jSig = (await java('doSignature', msg, privateKey, options)).value
      equal(sm2.doVerifySignature(msg, jSig, compressed, options), true, 'Java signature -> JS')
      await compare(sm2.doVerifySignature, 'doVerifySignature', msg, jsSig.toUpperCase(), compressed, options)
      await compare(sm2.doVerifySignature, 'doVerifySignature', 'changed', jsSig, publicKey, options)
    }
  }
  const der = sm2.doSignature('der', privateKey, {der: true})
  for (const sig of [der + '00', '31' + der.slice(2), '3081' + der.slice(2), der.slice(0, -2),
    '300702020001020101', '3006020180020101']) {
    await compare(sm2.doVerifySignature, 'doVerifySignature', 'der', sig, publicKey, {der: true})
  }
  for (const sig of ['', '0'.repeat(128), 'f'.repeat(128), defaultSig + '00', 'g' + defaultSig.slice(1)]) {
    await compare(sm2.doVerifySignature, 'doVerifySignature', '默认', sig, publicKey)
  }
}

async function main() {
  assert.equal(require('sm-crypto/package.json').version, '0.5.9')
  await runSm2()
  await runSm3()
  await runSm4()
  console.error('sm-crypto@0.5.9 matched assertions: ' + JSON.stringify(counts))
  process.stdout.write(JSON.stringify({complete: true}) + '\n')
  process.stdin.destroy()
}

main().catch(err => { console.error(err); process.exit(1) })
