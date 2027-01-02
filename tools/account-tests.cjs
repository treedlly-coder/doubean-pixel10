// Offline fixtures. This file never connects to Douban.
const assert = require('node:assert/strict')
const vm = require('node:vm')
const code = require('node:fs').readFileSync('app/src/main/assets/account.js','utf8')
const writeCode = require('node:fs').readFileSync('app/src/main/assets/mark.js','utf8')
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
    FormData: class extends URLSearchParams { constructor() { super({ck:'fixture'}) } },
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
      if (config.method==='POST') {
        posts++
        assert.equal(url,route+'?ck=fixture')
        if (options.offline==='post') throw new TypeError('Failed to fetch')
        return {ok:!options.denyPost,status:options.denyPost?403:200,json:async()=>({ok:true})}
      }
      assert.equal(url,route)
      assert.ok(!config.method || config.method === 'GET')
      reads++
      if (reads===options.offline) throw new TypeError('Failed to fetch')
      if (reads===options.denied) return {ok:false,status:403}
      if (reads===options.malformed) return {ok:true,status:200,json:async()=>{throw new SyntaxError('invalid')}}
      return {ok:!options.http,status:options.http,json:async()=>({html:'form',interest_status:options.state??'collect'})}
    }
  }
  const request=vm.runInNewContext(code+(options.op==='commit'?'\n'+writeCode:'')+'; accountRequest',env)
  const reply=await request({op:'read',site,id:'123',start:0,...options})
  return {...reply,posts,reads}
}
async function directShelf(site,profile,opts={}) {
  const calls=[]
  const request=vm.runInNewContext(code+'; accountRequest',{
    location:{origin:'https://m.douban.com',pathname:'/people/456/'},
    document:{querySelector:()=>null},
    fetch:async (url,config)=>{
      calls.push(config.method||'GET')
      assert.equal(config.credentials,'same-origin')
      assert.equal(config.redirect,'manual')
      const data=url.endsWith('/456')?profile:{interests:[],total:0}
      return {ok:true,text:async()=>JSON.stringify(data)}
    }
  })
  const response=await request({op:'list',stage:'mobile',start:0,status:'collect',site,verifyAlias:true,...opts})
  return {alias:response.verifiedAlias,error:response.error,calls}
}
;(async()=>{
  for(const site of ['movie','book']){
    const bound={id:'456',uid:'reader'}
    assert.deepEqual(await directShelf(site,bound),{alias:'reader',error:undefined,calls:['GET','GET']})
    assert.deepEqual(await directShelf(site,{id:'456',name:'reader'}),{alias:undefined,error:undefined,calls:['GET','GET']})
    for(const opts of [{verifyAlias:false},{start:30}])
      assert.deepEqual(await directShelf(site,bound,opts),{alias:undefined,error:undefined,calls:['GET']})
    for(const [profile,error] of [[{...bound,id:'999'},'destination'],[{code:401},'login'],[{code:403},'denied'],[{code:429},'limited']])
      assert.deepEqual(await directShelf(site,profile),{alias:undefined,error,calls:['GET']})
    for(const [state,status] of [['wish','wish'],['mark','wish'],['doing','do'],['do','do'],['collect','collect'],['done','collect'],['','']]){
      assert.deepEqual(await run({state,site}),{stars:state?2:0,status,posts:0,reads:1})
    }
    assert.deepEqual(await run({site,op:'save',stars:3}),{error:'request',posts:0,reads:0})
    assert.equal((await run({site,login:true})).error,'login')
    assert.equal((await run({site,origin:'https://example.org'})).reads,0)
    const change={site,op:'commit',desired:'collect',score:4,from:'collect',previous:2}
    assert.deepEqual(await run({site,offline:1}),{error:'network',reads:1,posts:0})
    assert.deepEqual(await run({...change,offline:1}),{error:'network',reads:1,posts:0})
    assert.deepEqual(await run({...change,malformed:1}),{error:'layout',reads:1,posts:0})
    assert.deepEqual(await run({...change,offline:'post'}),{error:'unconfirmed',reads:1,posts:1})
    assert.deepEqual(await run({...change,offline:2}),{error:'unconfirmed',reads:2,posts:1})
    assert.deepEqual(await run({...change,denied:2}),{error:'check-denied',reads:2,posts:1})
    assert.deepEqual(await run({...change,denyPost:true}),{error:'write-denied',reads:1,posts:1})
    assert.deepEqual(await run({...change,expectedAlias:'reader'}),{error:'account-changed',reads:0,posts:0})
    for(const [http,error] of [[401,'login'],[403,'denied'],[429,'limited']]){
      assert.deepEqual(await run({site,http}),{error,posts:0,reads:1})
    }
  }
  const list=await run({op:'list',status:'collect'})
  assert.equal(list.route,'/people/reader/collect')
  assert.equal(list.reads,0)
  assert.equal(list.posts,0)
  console.log('Read-only marks, login, HTTP failures, pre/post-write faults, alias changes, 16 numeric shelf cases and disabled legacy writes passed')
})().catch(e=>{console.error(e);process.exitCode=1})
