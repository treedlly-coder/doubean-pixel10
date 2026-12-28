// Exercise the JavaScript literal from the production policy with synthetic navigation states.
const {readFileSync} = require('node:fs')
const {strictEqual} = require('node:assert')
const vm = require('node:vm')
const source = new vm.Script(readFileSync(0, 'utf8'))
const cases = [
  ['book.douban.com', '/latest', true, false, 1],
  ['book.douban.com', '/latest/', false, true, 0],
  ['www.douban.com', '/', false, false, -1],
  ['www.douban.com', '/', true, true, -1],
  ['movie.douban.com', '/', true, false, 1],
  ['movie.douban.com', '/subject/1/', true, false, 1],
  ['movie.douban.com', '/people/user-1/', '.nav-user-account .bn-more', false, 1],
  ['movie.douban.com', '/people/user-1/', false, false, -1],
  ['book.douban.com', '/mine/', '/passport/exit', false, 1],
  ['book.douban.com', '/mine/', '/passport/exit', true, -1],
  ['sec.douban.com', '/', true, false, -1],
  ['accounts.douban.com', '/passport/login', true, false, -1],
  ['www.douban.com.invalid', '/', true, false, -1],
  ['book.douban.com', '/latest', false, false, -1]
]
for (const [host, pathname, signedIn, guest, expected] of cases) {
  const nav = {querySelector: s => (signedIn && s.includes(signedIn === true ? '/accounts/logout' : signedIn)) || (guest && s.includes('/passport/login')) ? {} : null}
  const document = {querySelector(s) {
    if (s.includes('db-global-nav')) return nav
    return {} // ignore arbitrary login and logout links outside global navigation
  }}
  strictEqual(source.runInNewContext({location: {origin: 'https://' + host, pathname}, document}), expected)
}
console.log(cases.length + ' simulated page marker checks passed')

async function checkRedirects() {
  const {readFileSync} = require('node:fs')
  const file = readFileSync('app/src/main/java/com/github/bumblebee202111/doubean/feature/login/WebPolicy.java', 'utf8')
  const verify = new vm.Script(file.split('PROOF = """')[1].split('"""')[0].replace('})(false)', '})(true)'))
  for (const [url, redirected, ok, expected, origin = 'https://movie.douban.com'] of [
    ['https://book.douban.com/people/abc_1/', true, true, 1, 'https://book.douban.com'],
    ['https://movie.douban.com/people/abc_1/', true, true, 1],
    ['https://movie.douban.com/people/abc_1/', false, true, -1],
    ['https://movie.douban.com/people/abc_1/', true, false, -1],
    ['https://accounts.douban.com/passport/login', true, true, -1],
    ['https://sec.douban.com/people/a/', true, true, -1],
    ['https://movie.douban.com/', true, true, -1],
  ]) {
    let calls = 0
    const ctx = vm.createContext({URL, location:{origin,pathname:'/'}, window:{},
      document:{querySelector:()=>null}, fetch:async (path, options)=>{
        strictEqual(path, '/mine/')
        strictEqual(options.mode, 'same-origin')
        calls++
        return {url, redirected, ok}
      }})
    strictEqual(source.runInContext(ctx), -1)
    strictEqual(calls, 0)
    strictEqual(verify.runInContext(ctx), -1)
    await new Promise(resolve=>setImmediate(resolve))
    strictEqual(verify.runInContext(ctx), expected)
    strictEqual(calls, 1)
  }
  console.log('7 simulated session redirect checks passed')
}
checkRedirects().catch(err=>{console.error(err);process.exitCode=1})
