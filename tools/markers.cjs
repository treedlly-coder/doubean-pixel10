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
  ['movie.douban.com', '/subject/1/', true, false, -1],
  ['accounts.douban.com', '/passport/login', true, false, -1],
  ['www.douban.com.invalid', '/', true, false, -1],
  ['book.douban.com', '/latest', false, false, -1]
]
for (const [host, pathname, signedIn, guest, expected] of cases) {
  const nav = {querySelector: s => signedIn && s.includes('/accounts/logout') ? {} : null}
  const document = {querySelector(s) {
    if (s.includes('db-global-nav')) return nav
    return guest && s.includes('/passport/login') ? {} : null
  }}
  strictEqual(source.runInNewContext({location: {origin: 'https://' + host, pathname}, document}), expected)
}
console.log(cases.length + ' simulated page marker checks passed')
