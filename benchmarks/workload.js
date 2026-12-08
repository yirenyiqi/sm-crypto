'use strict'

// Node.js and the WeChat AppService use the same cases and a monotonic clock in ms.
function workload({sm2, sm3, sm4}, f, now) {
  const short = '0123456789abcdef'.repeat(4)
  const bulk = '0123456789abcdef'.repeat(256)
  const signing = {hash: true, publicKey: f.publicKey, der: false, userId: '1234567812345678'}
  const hmac = {key: f.key}
  const cbc = {mode: 'cbc', iv: f.iv, padding: 'pkcs#7'}
  const encrypt = () => sm2.doEncrypt(short, f.publicKey, 1)
  const sign = () => sm2.doSignature(short, f.privateKey, signing)
  const cipher = sm4.encrypt(bulk, f.key, cbc)
  const cases = {
    sm2_encrypt: encrypt,
    sm2_decrypt: () => sm2.doDecrypt(f.sm2Cipher, f.privateKey, 1),
    sm2_sign: sign,
    sm2_verify: () => sm2.doVerifySignature(short, f.signature, f.publicKey, signing),
    sm3: () => sm3(bulk),
    hmac_sm3: () => sm3(bulk, hmac),
    sm4_encrypt: () => sm4.encrypt(bulk, f.key, cbc),
    sm4_decrypt: () => sm4.decrypt(cipher, f.key, cbc),
  }
  if (cases.sm2_decrypt() !== short || !cases.sm2_verify() ||
      sm2.doDecrypt(encrypt(), f.privateKey, 1) !== short ||
      !sm2.doVerifySignature(short, sign(), f.publicKey, signing) ||
      cases.sm3() !== f.digest || cases.hmac_sm3() !== f.hmac ||
      sm3(cipher) !== f.cipherDigest || cases.sm4_decrypt() !== bulk) {
    throw new Error('Benchmark fixture check failed')
  }

  function sample(fn, duration, batch) {
    let count = 0, checksum = 0, elapsed
    const start = now()
    do {
      for (let i = 0; i < batch; i++) {
        const value = fn()
        checksum += typeof value === 'string' ? value.charCodeAt(0) : Number(value)
      }
      count += batch
      elapsed = now() - start
    } while (elapsed < duration)
    return {count, elapsed, checksum}
  }

  return {
    names: Object.keys(cases),
    run(name) {
      const batch = name.startsWith('sm2_') ? 4 : 16
      sample(cases[name], 1000, batch)
      return Array.from({length: 7}, () => sample(cases[name], 350, batch))
    },
  }
}

module.exports = workload
