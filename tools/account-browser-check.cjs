const { chromium } = require('playwright-core')
const { strict: assert } = require('node:assert')
const fs = require('node:fs')
const account = fs.readFileSync('app/src/main/assets/account.js', 'utf8')
const mark = fs.readFileSync('app/src/main/assets/mark.js','utf8')
const script = fs.readFileSync('app/src/main/java/com/github/bumblebee202111/doubean/feature/login/AccountPage.kt','utf8')
    .split('evaluate("""')[1].split('""".trimIndent')[0]
async function main(){
 const browser = await chromium.launch({channel:'chrome',headless:true,args:['--disable-background-networking']})
 try {
 for (const site of ['book','movie']) {
  const page = await browser.newPage()
  const origin='https://'+site+'.douban.com'
  let variant="original"
  let saved=0, stars=0, status='wish', refused=false, stale=false, checkDenied=false, source='missing', wrong=false
  const out=[], methods=[]
  let offline='', postLimited=false
  await page.route('**/*',async route=>{
   const req=route.request()
   const url = new URL(req.url())
   if (url.hostname.endsWith('.doubanio.com')) return route.abort()
   assert.equal(url.origin,origin)
   const body = html=>route.fulfill({contentType:'text/html; charset=utf-8',body:html})
   if (url.pathname==='/people/reader/wish') return body('<div class="article"><ul class="subject-list"></ul></div>')
   if (url.pathname==='/people/reader/do') return body('<div class="list-view"><div class="item"><a href="/subject/567/"><img alt="第二条"></a></div></div>')
   if (url.pathname==='/mine/') return body('<div id="db-global-nav"><div class="nav-user-account"><a href="/accounts/">我的帐号</a></div></div><div class="article"><h2>读过 <a href="/people/reader/collect">全部</a></h2></div>')
   if (variant==='picture' && url.pathname==='/people/reader/collect') return body(`<div class="article"><ul class="subject-list"><li class="subject-item">
     <div class="pic"><a href="/subject/321/"><img alt="" src="https://img1.doubanio.com/view/sample.jpg"></a></div>
     <div class="info"><h2><a href="/subject/321/">测试书名</a></h2><div class="pub">测试作者</div><span class="rating4-t"></span></div>
     </li></ul></div>`)
   if (url.pathname==='/subject/321/' || url.pathname==='/people/reader/') return body('<div id="db-global-nav"><div class="nav-user-account"><a href="/people/reader/">me</a></div></div>')
   if (url.pathname==='/people/reader/collect') return body(`<div class="grid-view">
     <div class="item"><div class="pic"><img src="https://img1.doubanio.com/view/test.jpg"></div>
     <div class="info"><ul><li class="title"><a href="/subject/321/"><em>测试条目</em> / Test</a></li><li class="intro">测试资料</li>
     <li><span class="rating4-t"></span></li></ul></div></div></div>
     <div class="paginator"><span class="next"><a href="?start=15">下一页</a></span></div>`)
   if (url.pathname==='/j/subject/321/interest') {
    methods.push(req.method())
    if (offline==='preflight' || (offline==='after' && methods.length===3)) return route.abort('internetdisconnected')
    if (req.method()==='POST') {
      saved++
      assert.equal(url.search,'?ck=fixture')
      assert.equal(req.headers().origin,origin)
      const form=new URLSearchParams(req.postData())
      out.push(Object.fromEntries(form.entries()))
      if (offline==='message') return route.fulfill({json:{message:'稍后再试'}})
      if (offline==='server') return route.fulfill({json:{code:500,error:'服务器异常'}})
      if (postLimited) return route.fulfill({status:429,body:'limited'})
      if (offline==='post') return route.abort('internetdisconnected')
      if (refused) return route.fulfill({status:403,body:'denied'})
      if(stale) return route.fulfill({json:{r:0}})
      status=form.get('interest')
      stars=Number(form.get('rating'))
      return route.fulfill({json:{ok:true}})
    }
    if (checkDenied && status==='do') return route.fulfill({status:403,body:'denied'})
    const interest=status
    const form=`<form action="${wrong?'https://other.example':''}/j/subject/321/interest${source==='query'?'?ck=fixture':''}" method="POST" class="a_interest_form">
     ${source==='form'?'<input type="hidden" name="ck" value="fixture">':''}
     <input type="radio" name="interest" value="do" />
     <input type="radio" name="interest" value="wish" ${stars?'':'checked'} />
     <input type="radio" name="interest" value="collect" ${stars?'checked':''} />
     <input type="hidden" name="rating" id="n_rating" value="${stars||''}" />
     <textarea name="comment">保持原样</textarea>
     <input name="tags" value="历史" type="text" />
     <input name="private" type="checkbox" checked>
     <input name="share-shuo" type="checkbox" checked>
     </form>`
    return route.fulfill({json:{interest_status:stars?'done':interest,html:form}})
   }
   return route.abort()
  })
  await page.goto(origin+'/people/reader/')
  async function execute(args) {
    await page.evaluate(script.replace('$script',()=>account+(args.op==='commit'?'\n'+mark:''))
      .replace('$args',()=>JSON.stringify({site,id:'321',...args})))
    await page.waitForFunction(()=>window.__doubeanReply!==null)
    return await page.evaluate(()=>window.__doubeanReply)
  }
  await page.goto(origin+'/subject/321/')
  assert.deepEqual(await execute({op:'read'}),{markAlias:'reader',status:'wish',stars:0})
  await page.goto(origin+'/people/reader/')
  async function load(status='collect',start=0) {
    const args={op:'list',status,start,stage:'home'}
    const resolved=await execute(args)
    assert.equal(resolved.route,'/people/reader/'+status)
    await page.goto(origin+resolved.route+(start?'?start='+start:''))
    return await execute({...args,stage:'records',route:resolved.route})
  }
  const list=await load()
  assert.equal(list.next,15)
  assert.deepEqual(list.rows[0],{id:'321',title:'测试条目',meta:'测试资料',image:'https://img1.doubanio.com/view/test.jpg',stars:4})
  assert.equal(saved,0)
  await page.goto(origin+'/people/reader/')
  assert.equal((await execute({op:'read'})).error,'rating-route')
  assert.deepEqual(await execute({op:'read',viaMine:true}),{markAlias:'reader',status:'wish',stars:0})
  assert.equal((await execute({op:'read',viaMine:true,id:'../123'})).error,'site')
  assert.equal(saved,0)
  if (site==='book') await page.goto(origin+'/mine/')
  assert.equal((await execute({op:'save',viaMine:true,stars:4,previous:0,status:'wish'})).error,'request')
  assert.equal(saved,0)
  await page.goto(origin+'/subject/321/')
  const commit=(desired,score=0,from=status,previous=stars,viaMine=false)=>
    execute({op:'commit',desired,score,from,previous,viaMine})
  // No target, invalid request, no CSRF field or an unexpected action: never write.
  assert.equal((await commit('collect',4)).error,'form-expired')
  assert.equal((await commit('collect',4,'do')).error,'changed')
  assert.equal((await commit('wish',4)).error,'request')
  assert.equal((await commit('collect',6)).error,'request')
  wrong=true
  assert.equal((await commit('collect',4)).error,'layout')
  wrong=false
  assert.equal(saved,0)
  // Model a logged-in first-party document with a synthetic anti-CSRF value.
  await page.context().addCookies([{name:'ck',value:'fixture',url:origin,secure:true}])
  assert.deepEqual(await commit('collect',4),{status:'collect',stars:4})
  assert.equal(saved,1)
  assert.deepEqual(out[0],{interest:'collect',rating:'4',tags:'历史',comment:'保持原样',private:'on'})
  assert.deepEqual(await commit('collect',4),{status:'collect',stars:4})
  assert.equal(saved,1)
  assert.deepEqual(await execute({op:'read'}),{markAlias:'reader',status:'collect',stars:4})
  await page.context().clearCookies()
  source='form'
  assert.deepEqual(await commit('do'),{status:'do',stars:0})
  assert.equal(saved,2)
  assert.equal(out.at(-1).rating,undefined)
  source='query'
  assert.deepEqual(await commit('wish'),{status:'wish',stars:0})
  assert.equal(saved,3)
  await page.goto(origin+'/mine/')
  assert.deepEqual(await commit('collect',0,'wish',0,true),{status:'collect',stars:0})
  assert.equal(saved,4)
  await page.goto(origin+'/subject/321/')
  refused=true
  assert.equal((await commit('collect',3)).error,'write-denied')
  assert.equal(saved,5)
  refused=false
  stale=true
  assert.equal((await commit('collect',3)).error,'unchanged')
  assert.equal(saved,6)
  stale=false
  checkDenied=true
  assert.equal((await commit('do')).error,'check-denied')
  assert.equal(saved,7)
  checkDenied=false
  assert.deepEqual(await execute({op:'read'}),{markAlias:'reader',status:'do',stars:0})
  assert.equal(saved,7)
  const attempt = {op:'commit',desired:'collect',score:3,from:'do',previous:0,expectedAlias:'reader'}
  offline='preflight'
  for (const request of [{op:'read'},attempt]) {
    methods.length=0
    assert.equal((await execute(request)).error,'network')
    assert.deepEqual(methods,['GET'])
  }
  offline=''
  for (const replacement of [
    '<div class="nav-user-account"><a href="/people/bob/">reader</a></div>',
    '<div class="comment"><div class="nav-user-account"><a href="/people/reader/">me</a></div></div>',
    '<div class="nav-user-account"><a href="https://example.org/people/reader/">me</a></div>',
    '<div class="nav-user-account"><a href="/people/bob/">me</a><a href="/people/reader/">me</a></div>'
  ]) {
    await page.setContent('<div id="db-global-nav">'+replacement+'</div>')
    methods.length=0
    assert.equal((await execute(attempt)).error,'account-changed')
    assert.deepEqual(methods,[])
  }
  await page.goto(origin+'/subject/321/')
  methods.length=0
  postLimited=true
  assert.equal((await execute(attempt)).error,'write-limited')
  assert.deepEqual(methods,['GET','POST'])
  postLimited=false
  assert.equal(saved,8)
  for (offline of ['message','server']) {
    methods.length=0
    assert.equal((await execute(attempt)).error,'unconfirmed')
    assert.deepEqual(methods,['GET','POST'])
  }
  assert.equal(saved,10)
  for (offline of ['post','after']) {
    methods.length=0
    assert.equal((await execute(attempt)).error,'unconfirmed')
    const pattern = offline==='post'?['GET','POST']:['GET','POST','GET']
    assert.deepEqual(methods,pattern)
    // User reopens the panel. Only read, regardless of whether the POST arrived.
    const reopened=await execute({op:'read'})
    assert.equal(reopened.status,offline==='post'?'do':'collect')
    assert.deepEqual(methods,[...pattern,'GET'])
  }
  assert.equal(saved,12)
  const afterFaults=saved
  offline=''
  console.log(site,'account switch, preflight, POST, read-back network failures and read-only recovery passed')
  console.log(site,'wish to rated, status-only, matching records, changed records, missing form protection and two HTTP 403 stages passed')
  await page.goto(origin+'/people/reader/')
  variant='picture'
  const req={op:'list',status:'collect',start:0}
  const picture = await load()
  await page.goto(origin+'/mine/')
  const mine = await load()
  console.log(site,'image before heading:',picture.error||'ok','shelf link outside account menu:',mine.error||'ok')
  for (const result of [picture,mine]) {
    assert.equal(result.rows[0].title,'测试书名')
    assert.equal(result.rows[0].stars,4)
    assert.equal(result.rows.length,1)
  }
  assert.equal((await execute({...req,stage:'records',route:'/people/another/collect'})).error,'destination')
  await page.goto(origin+'/mine/')
  assert.equal((await load('do')).rows[0].title,'第二条')
  await page.goto(origin+'/mine/')
  assert.deepEqual((await load('wish')).rows,[])
  await page.goto(origin+'/mine/')
  await page.setContent('<div id="db-usr-profile"><a href="https://www.douban.com/people/reader/">账户</a></div>')
  assert.equal((await load('collect',15)).rows[0].id,'321')
  const records={...req,stage:'records',route:'/people/reader/collect',start:15}
  for (const [content,expected] of [
     ['<div id="db-global-nav"><a class="nav-login" href="/passport/login">登录</a></div>','login'],
     ['<p>unknown</p>','shelf'],
     ['<div class="grid-view"><div class="item"><a href="https://elsewhere.example/subject/321/">xx</a></div></div>','links'],
     ['<div class="grid-view"><div class="item"><a href="/subject/321/"><img></a></div></div>','titles'],
     ['<form action="/captcha"></form>','site']
  ]) {
    await page.setContent(content)
    assert.equal((await execute(records)).error,expected)
  }
  await page.goto(origin+'/mine/')
  await page.setContent('<div class="article"><div class="comment"><a href="/people/unrelated/">another user</a></div></div>')
  assert.equal((await execute({...req,stage:'home'})).error,'profile')
  assert.equal(saved,afterFaults)
  let mobileStatus=200, wrongOwner=false, empty=false
  const mobile='https://m.douban.com'
  await page.route(mobile+'/**',async route=>{
    const request=route.request()
    const url=new URL(request.url())
    assert.equal(request.method(),'GET')
    if (url.pathname==='/people/reader/') return route.fulfill({contentType:'text/html; charset=utf-8',body:'<div id="db-global-nav"><a href="/accounts/logout">退出</a></div>'})
    if (url.pathname==='/rexxar/api/v2/user/reader') return route.fulfill({json:{uid:'reader',id:'456'}})
    if (url.pathname==='/rexxar/api/v2/user/456/interests') {
      assert.equal(url.searchParams.get('type'),site)
      assert.ok(['3','30'].includes(url.searchParams.get('count')))
      const state=url.searchParams.get('status')
      const pos=Number(url.searchParams.get('start'))
      const record={user:{id:wrongOwner?'999':'456',name:'读者'},create_time:'2026-02-02 12:12:12',rating:{value:4},status:state,
        subject:{id:'123',title:'模拟条目',type:site==='movie'?'tv':'book',rating:{value:9.4},pic:{normal:'https://img1.doubanio.com/cover.jpg'}}}
      return route.fulfill({status:mobileStatus,json:{start:pos,total:empty?0:2,interests:empty?[]:[record]}})
    }
    return route.abort()
  })
  await page.goto(mobile+'/people/reader/')
  const mobileReq={stage:'mobile',status:'collect',start:0,op:'list'}
  for (const status of ['wish','do','collect']) {
    const result=await execute({...mobileReq,status})
    assert.equal(result.next,1)
    assert.equal(result.rows[0].title,'模拟条目')
    assert.equal(result.rows[0].tv,site==='movie')
    assert.equal(result.rows[0].stars,4)
    assert.equal((await execute({...mobileReq,status,start:1})).next,0)
  }
  const summary=await execute({...mobileReq,summary:true})
  assert.equal(summary.profile.name,'读者')
  assert.equal(summary.verifiedAlias,'reader')
  assert.deepEqual(summary.rows.map(row=>row.status),["collect","do","wish"])
  assert.deepEqual(summary.counts,{collect:2,do:2,wish:2})
  assert.equal(summary.rows[0].updated,'2026-02-02 12:12:12')
  wrongOwner=true
  assert.equal((await execute({...mobileReq,summary:true})).error,'destination')
  assert.equal((await execute(mobileReq)).error,'destination')
  wrongOwner=false
  empty=true
  assert.deepEqual((await execute(mobileReq)).rows,[])
  for(const [code,expected] of [[401,'login'],[403,'denied'],[429,'limited'],[500,'mobile']]){
    mobileStatus=code
    assert.equal((await execute(mobileReq)).error,expected)
  }
  mobileStatus=200
  for (const [html,code] of [['Access denied','denied'],['<title>403 Forbidden</title>拒绝访问','denied'],['Too Many Requests','limited']]) {
    await page.setContent(html)
    assert.equal((await execute(mobileReq)).error,code)
  }
  await page.setContent('<form id="captcha-form"></form>')
  assert.equal((await execute(mobileReq)).error,'site')
  await page.setContent('<form action="/passport/login"></form>')
  assert.equal((await execute(mobileReq)).error,'login')
  await page.setContent('<div id="db-global-nav">已登录</div>')
  empty=false
  assert.equal((await execute(mobileReq)).rows.length,1)
  console.log(site,'mobile records, resumption and HTTP cases passed')
  const avatar='https://img1.doubanio.com/icon/u456.jpg'
  let profileCode=200, profileBody={id:'456',name:'空书架读者',avatar:{large:avatar}}, recordReads=0,profileReads=0
  await page.route(mobile+'/people/456/',route=>route.fulfill({contentType:'text/html; charset=utf-8',body:'<main></main>'}))
  await page.route(mobile+'/rexxar/api/v2/user/456',route=>{
    assert.equal(route.request().method(),'GET')
    profileReads++
    return route.fulfill({status:profileCode,json:profileBody})
  })
  await page.route(mobile+'/rexxar/api/v2/user/456/interests?*',route=>{
    recordReads++
    const state=new URL(route.request().url()).searchParams.get("status")
    const user=state==='done'?{name:'名单读者',id:'456'}:{id:'456',large_avatar:avatar}
    const interests=empty?[]:[{status:state,subject:{id:'789',title:'作品'},user}]
    return route.fulfill({json:{interests,total:interests.length,start:0}})
  })
  await page.goto(mobile+'/people/456/')
  const probe={...mobileReq,profileOnly:true,summary:true}
  empty=true
  assert.deepEqual((await execute(probe)).profile,{name:'空书架读者',avatar})
  assert.equal(recordReads,0)
  assert.equal(profileReads,1)
  assert.deepEqual((await execute({...mobileReq,summary:true})).rows,[])
  empty=false
  assert.deepEqual((await execute({...mobileReq,summary:true})).profile,{name:'名单读者',avatar})
  assert.equal(profileReads,1)
  profileBody={id:'999',name:'其他人'}
  assert.equal((await execute(probe)).error,'destination')
  for (const [code,expected] of [[401,'login'],[403,'denied'],[429,'limited']]) {
    profileCode=code
    assert.equal((await execute(probe)).error,expected)
    profileCode=200
    profileBody={code}
    assert.equal((await execute(probe)).error,expected)
  }
  profileBody={banned:1}
  assert.equal((await execute(probe)).error,'site')
  profileBody={id:'456',avatar:'https://example.com/icon.jpg'}
  await page.setContent('<div class="comment"><div class="user-info"><a href="/people/456/">其他人</a></div></div>')
  assert.deepEqual((await execute(probe)).profile,{name:'',avatar:''})
  await page.setContent('<div class="profile-header"><h1>移动页读者</h1><img class="avatar" src="'+avatar+'"></div>')
  assert.deepEqual((await execute(probe)).profile,{name:'移动页读者',avatar})
  await page.setContent('<div class="profile-header"><h1>小读者 <span>常居地</span><a>编辑个人介绍</a></h1></div>')
  assert.equal((await execute(probe)).profile.name,'小读者')
  await page.setContent('<div class="profile-header"><h1><span class="nickname">自己的账号</span><a>编辑</a></h1></div>')
  assert.equal((await execute(probe)).profile.name,'自己的账号')
  await page.goto(mobile+'/people/reader/')
  const alias=await execute(probe)
  assert.equal(alias.owner,'456')
  assert.equal(alias.alias,'reader')
  assert.equal(alias.verifiedAlias,'reader')
  await page.route(mobile+'/mine/',route=>route.fulfill({contentType:'text/html',body:'<div class="feed"><div class="user-info"><a href="/people/456/">User</a></div></div>'}))
  await page.goto(mobile+'/mine/')
  assert.equal((await execute(probe)).error,'mobile')
  for (const area of ['comment','review','recommendations','friend-list']) {
    await page.setContent('<div class="'+area+'"><div class="user-profile"><a href="/people/456/">Other</a></div></div>')
    assert.equal((await execute(probe)).error,'mobile')
  }
  const before=profileReads
  await page.setContent('<div class="user-info"><a href="/people/456/">My page</a></div><div class="feed"><div class="user-info"><a href="/people/999/">Other</a></div></div>')
  assert.equal((await execute(probe)).owner,'456')
  assert.equal(profileReads,before+1)
  assert.equal(recordReads,6)
  const direct = {...mobileReq,verifyAlias:true}
  const directReads = profileReads
  profileBody={id:'456',uid:'reader'}
  assert.equal((await execute(direct)).verifiedAlias,'reader')
  assert.equal(profileReads,directReads+1)
  assert.equal(recordReads,7)
  profileBody={id:'456',name:'reader'}
  assert.equal((await execute(direct)).verifiedAlias,undefined)
  assert.equal(recordReads,8)
  profileBody={id:'999',uid:'reader'}
  assert.equal((await execute(direct)).error,'destination')
  profileCode=429
  assert.equal((await execute(direct)).error,'limited')
  profileCode=200
  assert.equal(recordReads,8)
  assert.equal(profileReads,directReads+4)
  assert.equal(saved,afterFaults)
  console.log(site,'direct numeric shelf verifies aliases without posting and stops on refusal')
  await page.goto(origin+'/mine/')
  await page.setContent('<div id="db-usr-profile"><a href="/people/reader/"><img alt="站内用户" src="'+avatar+'"></a></div>')
  const home=await execute({...req,stage:'home'})
  assert.deepEqual(home.profile,{name:'站内用户',avatar})
  for (const generic of ['头像','豆瓣','我的豆瓣','头\n像','我的\n豆瓣']) {
    await page.setContent('<div class="nav-user-account"><a href="/people/reader/"><img alt="'+generic+'" src="'+avatar+'"></a><a href="/people/reader/">我的主页</a><a href="/people/reader/">真实读者的账号</a></div>')
    assert.deepEqual((await execute({...req,stage:'home'})).profile,{name:'真实读者',avatar})
  }
  for (const suffix of ['的帐号','的账号']) {
    await page.setContent('<div class="nav-user-account"><a href="/people/reader/">读者'+suffix+'</a></div>')
    assert.equal((await execute({...req,stage:'home'})).profile.name,'读者')
    await page.setContent('<div class="nav-user-account"><a href="/people/reader/">我'+suffix+'</a></div>')
    // The DOM fallback omits both optional fields when the only text is the menu action.
    assert.deepEqual((await execute({...req,stage:'home'})).profile,{})
  }
  await page.setContent('<div class="nav-user-account"><a class="bn-more"><span>读者的帐号</span></a><a href="/people/reader/">我的豆瓣</a></div>')
  assert.equal((await execute({...req,stage:'home'})).profile.name,'读者')
  console.log(site,'profile heading, nested controls and navigation suffix checks passed')
  await page.setContent('<div class="recommendations"><div id="db-usr-profile"><a href="/people/reader/">Other</a></div></div>')
  assert.equal((await execute({...req,stage:'home'})).error,'profile')
  assert.equal(saved,afterFaults)
  console.log(site,'separate numeric profile, empty lists, mismatch, split fields, verified headers and limits passed')
  await page.close()
  console.log(site,'Chromium offline integration passed')
 }
 } finally {await browser.close()}
}
main().catch(e=>{console.error(e);process.exitCode=1})
