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
      if (s.startsWith('#n_rating')) return {value:options.delay && reads === 2 ? 2 : stars}
      if (!s.startsWith('input[name="interest"]')) return null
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
    location:{href:'https://'+site+'.douban.com/people/reader/',origin:options.origin || origin,pathname:options.op==='list'?'/people/reader/':'/subject/123/'},
    URL,URLSearchParams,setTimeout:fn=>fn(),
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
      assert.ok(!config.method || config.method === 'GET')
      reads++
      return {ok:!options.http,status:options.http,json:async()=>({html:'form',interest_status:options.state??'collect'})}
    }
  }
  const request=vm.runInNewContext(code+'; accountRequest',env)
  const reply=await request({op:'read',site,id:'123',start:0,...options})
  return {...reply,posts,reads}
}
;(async()=>{
  for(const site of ['movie','book']){
    for(const [state,status] of [['wish','wish'],['mark','wish'],['doing','do'],['do','do'],['collect','collect'],['done','collect'],['','']]){
      assert.deepEqual(await run({state,site}),{stars:state?2:0,status,posts:0,reads:1})
    }
    assert.deepEqual(await run({site,op:'save',stars:3}),{error:'request',posts:0,reads:0})
    assert.equal((await run({site,login:true})).error,'login')
    assert.equal((await run({site,origin:'https://example.org'})).reads,0)
    for(const [http,error] of [[401,'login'],[403,'denied'],[429,'limited']]){
      assert.deepEqual(await run({site,http}),{error,posts:0,reads:1})
    }
  }
  const list=await run({op:'list',status:'collect'})
  assert.equal(list.route,'/people/reader/collect')
  assert.equal(list.reads,0)
  assert.equal(list.posts,0)
  console.log('Read-only marks, login, HTTP failures and disabled legacy writes passed')
})().catch(e=>{console.error(e);process.exitCode=1})
