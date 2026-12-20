// Node 20+. All URLs are pinned to the local demo project.
import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'

const auth = 'http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:'
const outbox = 'http://127.0.0.1:9099/emulator/v1/projects/demo-authprofile/oobCodes'
const profiles = 'http://127.0.0.1:8080/v1/projects/demo-authprofile/databases/(default)/documents/profiles/'
const photos = 'http://127.0.0.1:9199/v0/b/demo-authprofile.appspot.com/o'
async function request(action, data) {
  const res = await fetch(auth + action + '?key=demo-local-only', {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(data)
  })
  assert.equal(res.status, 200, action)
  return res.json()
}
async function account() {
  const fields = { email: randomUUID() + '@example.test', password: randomUUID(), returnSecureToken: true }
  return { ...fields, ...await request('signUp', fields) }
}
async function code(user, requestType) {
  await request('sendOobCode', requestType === 'VERIFY_EMAIL'
    ? { requestType, idToken: user.idToken } : { requestType, email: user.email })
  const { oobCodes } = await (await fetch(outbox)).json()
  return oobCodes.find(c => c.email === user.email && c.requestType === requestType).oobCode
}
async function verify(user) {
  await request('update', { oobCode: await code(user, 'VERIFY_EMAIL') })
  return request('signInWithPassword', { email: user.email, password: user.password, returnSecureToken: true })
}
const initial = await account()
const id = initial.localId
const headers = user => user ? { Authorization: 'Bearer ' + user.idToken } : {}
const profile = (user, fields) => fetch(profiles + id, {
  method: fields ? 'PATCH' : 'GET',
  headers: { 'Content-Type': 'application/json', ...headers(user) },
  body: fields ? JSON.stringify({ fields }) : undefined
})
function photo(user, bytes, type = 'image/jpeg') {
  const name = 'avatars/' + id + '/portrait.jpg'
  const path = encodeURIComponent(name)
  if (!bytes) return fetch(photos + '/' + path, { headers: headers(user) })
  // Use the same metadata as the app. A media-only upload omits contentType.
  const meta = JSON.stringify({ name, contentType: type })
  const start = '--boundary\r\nContent-Type: application/json\r\n\r\n' + meta +
    '\r\n--boundary\r\nContent-Type: ' + type + '\r\n\r\n'
  return fetch(photos + '?name=' + path, {
    method: 'POST',
    headers: { ...headers(user), 'Content-Type': 'multipart/related; boundary=boundary',
      'X-Goog-Upload-Protocol': 'multipart' },
    body: Buffer.concat([Buffer.from(start), bytes, Buffer.from('\r\n--boundary--\r\n')])
  })
}
async function check(label, response, expected = 403) {
  const res = await response
  await res.arrayBuffer()
  assert.equal(res.status, expected, label + ' returned ' + res.status)
  console.log('PASS', label, res.status)
}
const fields = { name: { stringValue: 'Sample' }, phone: { stringValue: '+123456789' } }
const jpeg = Buffer.from([255,216,255,217]) // Test metadata and policy, not image decoding.
await check('anonymous write blocked', profile(null, fields))
await check('unverified write blocked', profile(initial, fields))
await check('unverified upload blocked', photo(initial, jpeg))
const owner = await verify(initial)
const other = await verify(await account())
await check('verified create', profile(owner, fields), 200)
await check('verified read', profile(owner), 200)
await check('invalid phone', profile(owner, { ...fields, phone: { stringValue: 'abc' } }))
await check('extra field', profile(owner, { ...fields, admin: { booleanValue: true } }))
await check('cross read', profile(other))
await check('cross write', profile(other, fields))
await check('owner upload', photo(owner, jpeg), 200)
await check('owner photo', photo(owner), 200)
await check('wrong type', photo(owner, jpeg, 'text/plain'))
await check('oversize image', photo(owner, Buffer.alloc(1048577)))
await check('cross photo read', photo(other))
await check('cross photo write', photo(other, jpeg))
const password = randomUUID()
await request('resetPassword', { oobCode: await code(owner, 'PASSWORD_RESET'), newPassword: password })
const login = await request('signInWithPassword', { email: owner.email, password, returnSecureToken: true })
assert.equal(login.localId, id)
console.log('PASS reset and new sign-in')
