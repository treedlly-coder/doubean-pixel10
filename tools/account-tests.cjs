// Offline fixtures. This file never connects to Douban.
const assert = require('node:assert/strict')
const vm = require('node:vm')
const code = require('node:fs').readFileSync('app/src/main/assets/account.js','utf8')
async function run(options = {}) {
  let stars = 2, posts = 0, reads = 0
  const site = options.site || 'book'
  const origin = 'https://' + site + '.douban.com'
  const route = '/j/subject/123/interest'
  const form = {
    method:'post',
    getAttribute: () => options.action || route,
    querySelector(s) {
      if (s.startsWith('#n_rating')) return {value:stars}
      return {value:'collect'}
    }
  }
  const box = {
    querySelector(s) {
      if (s.includes('/subject/')) return {getAttribute:()=>'/subject/123/',querySelector:()=>null,textContent:'测试条目'}
      if (s.includes('rating')) return {className:'rating4-t'}
      return null
    }
  }
  const env = {
    document:{querySelector:sel=>sel.startsWith('#db-global-nav') ? {querySelector:s=>options.login && s.includes('passport') ? {} : null} : null},
    location:{href:'https://'+site+'.douban.com/people/reader/',origin:options.origin || origin,pathname:'/people/reader/'},
    URL,URLSearchParams,
    FormData:class {
      constructor(f) {assert.equal(f,form)}
      *[Symbol.iterator]() { yield ['private','on'];yield ['comment','保留'];yield ['tags','书'];yield ['share-shuo','on'] }
    },
    DOMParser:class {
      parseFromString(){return {
        querySelector(s) {
          if (s==='form') return form
          if (s.includes('paginator')) return {getAttribute:()=>'/people/reader/collect?start=15'}
          return null
        },
        querySelectorAll:()=>[box]
      }}
    },
    fetch:async (url, config)=>{
      assert.equal(config.mode,'same-origin')
      assert.equal(config.credentials,'same-origin')
      if (url.startsWith('/people/reader/collect?start=0')) return {ok:true,text:async()=>''}
      assert.equal(url,route)
      if (config.method === 'POST') {
        posts++
        assert.equal(config.body.get('private'),'on')
        assert.equal(config.body.get('comment'),'保留')
        assert.equal(config.body.get('tags'),'书')
        assert.equal(config.body.has('share-shuo'),false)
        assert.equal(config.body.get('interest'),'collect')
        if (!options.refuse) stars = Number(config.body.get('rating'))
        return {ok:!options.fail}
      }
      reads++
      return {ok:true,json:async()=>({html:'form',interest_status:'collect'})}
    }
  }
  const request=vm.runInNewContext(code+'; accountRequest',env)
  const reply=await request({op:'save',site,id:'123',stars:4,previous:2,status:'collect',start:0,...options})
  return {...reply,posts,reads}
}
;(async()=>{
  const rated=await run()
  assert.deepEqual(rated,{stars:4,status:'collect',posts:1,reads:2})
  assert.equal((await run({site:'movie'})).stars,4)
  assert.equal((await run({op:'read'})).posts,0)
  assert.equal((await run({previous:1})).error,'changed')
  assert.equal((await run({login:true})).error,'login')
  assert.equal((await run({action:'https://elsewhere.example/'})).posts,0)
  assert.equal((await run({origin:'https://example.org'})).reads,0)
  assert.equal((await run({stars:6})).posts,0)
  assert.equal((await run({refuse:true})).error,'unconfirmed')
  assert.equal((await run({fail:true})).error,'unconfirmed')
  const list=await run({op:'list'})
  assert.equal(list.route,'/people/reader/collect')
  assert.equal(list.reads,0)
  assert.equal(list.posts,0)
  console.log('11 simulated account operations passed')
})().catch(e=>{console.error(e);process.exitCode=1})
