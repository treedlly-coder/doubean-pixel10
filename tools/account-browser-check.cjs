const { chromium } = require('playwright-core')
const { strict: assert } = require('node:assert')
const fs = require('node:fs')
const account = fs.readFileSync('app/src/main/assets/account.js', 'utf8')
const script = fs.readFileSync('app/src/main/java/com/github/bumblebee202111/doubean/feature/login/AccountPage.kt','utf8')
    .split('evaluate("""')[1].split('""".trimIndent')[0].replace('$script',()=>account)
async function main(){
 const browser = await chromium.launch({channel:'chrome',headless:true,args:['--disable-background-networking']})
 try {
 for (const site of ['book','movie']) {
  const page = await browser.newPage()
  const origin='https://'+site+'.douban.com'
  let variant="original"
  let saved=0, stars=0, status="wish", refused=false
  const out=[]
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
    if (req.method()==='POST') {
      saved++
      const form=new URLSearchParams(req.postData())
      out.push(Object.fromEntries(form.entries()))
      if (refused) return route.fulfill({status:403,body:'denied'})
      status=form.get('interest')
      stars=Number(form.get('rating'))
      return route.fulfill({json:{ok:true}})
    }
    const interest=status
    const form=`<form action="/j/subject/321/interest" method="POST" class="a_interest_form">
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
    await page.evaluate(script.replace('$args',JSON.stringify({site,id:'321',...args})))
    await page.waitForFunction(()=>window.__doubeanReply!==null)
    return await page.evaluate(()=>window.__doubeanReply)
  }
  await page.goto(origin+'/subject/321/')
  assert.deepEqual(await execute({op:'read'}),{status:'wish',stars:0})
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
  assert.deepEqual(await execute({op:'read',viaMine:true}),{status:'wish',stars:0})
  assert.equal((await execute({op:'read',viaMine:true,id:'../123'})).error,'site')
  assert.equal(saved,0)
  if (site==='book') await page.goto(origin+'/mine/')
  assert.equal((await execute({op:'save',viaMine:true,stars:4,previous:0,status:'wish'})).error,'request')
  assert.equal(saved,0)
  await page.goto(origin+'/subject/321/')
  const editor = fs.readFileSync('app/src/main/assets/mark.js','utf8')
  const prepare = (status,stars,id='321')=>page.evaluate(editor+'; prepareMark('+JSON.stringify({site,id,status,stars,locate:true,open:true})+')')
  const form = `<form method="post" action="/j/subject/321/interest">
    <input type="radio" name="interest" value="wish" checked>
    <input type="radio" name="interest" value="do">
    <input type="radio" name="interest" value="collect">
    <input name="rating" type="hidden" id="n_rating" value="">
    <span id="n_rating_star"><a href="#" id="star4" onclick="document.getElementById('n_rating').value=4">4</a></span>
    <input name="tags" value="历史">
    <textarea name="comment">保留</textarea>
    <input type="checkbox" name="private" checked>
    <input type="checkbox" name="share-shuo" checked>
    <button id="save" type="submit">保存</button>
  </form>`
  async function mount() {
    await page.setContent('<div id="interest_sectl"><a href="/j/subject/321/interest">修改</a></div>')
    await page.evaluate(html=>{
      document.querySelector('a').onclick = e=>{
        e.preventDefault()
        document.querySelector('#interest_sectl').innerHTML=html
        document.forms[0].onsubmit=async e=>{
          e.preventDefault()
          const response=await fetch(e.target.action,{method:'POST',body:new URLSearchParams(new FormData(e.target))})
          document.title=String(response.status)
        }
      }
    },form)
  }
  await mount()
  assert.equal(await prepare('do',0),'opening')
  assert.equal(await prepare('do',0),'ready')
  await page.goto(origin+'/subject/321/')
  assert.deepEqual(await execute({op:'read'}),{status:'wish',stars:0})
  assert.equal(saved,0)
  for (const [choice,score] of [['wish',0],['do',0],['collect',0],['collect',4]]) {
    const before=saved
    await mount()
    assert.equal(await prepare(choice,score,'322'),'stop')
    assert.equal(await prepare(choice,score),'opening')
    assert.equal(await prepare(choice,score),'ready')
    assert.equal(saved,before)
    assert.equal(await page.locator('input[name=interest]:checked').inputValue(),choice)
    assert.equal(await page.locator('[name=rating]').inputValue(),score?String(score):'')
    await page.click('#save')
    await page.waitForFunction(()=>document.title==='200')
    assert.equal(saved,before+1)
    assert.deepEqual(out.at(-1),{interest:choice,rating:score?String(score):'',tags:'历史',comment:'保留',private:'on'})
    assert.deepEqual(await execute({op:'read'}),{status:choice,stars:score})
  }
  refused=true
  await mount()
  assert.equal(await prepare('do',0),'opening')
  assert.equal(await prepare('do',0),'ready')
  await page.click('#save')
  await page.waitForFunction(()=>document.title==='403')
  assert.equal(saved,5)
  assert.deepEqual(await execute({op:'read'}),{status:'collect',stars:4})
  await page.setContent(form.replace('/j/subject/321/interest','https://elsewhere.example/j/subject/321/interest'))
  assert.equal(await prepare('do',0),'wait')
  await page.setContent('<div class="nav-login">login</div>'+form)
  assert.equal(await prepare('do',0),'stop')
  console.log(site,'visible mark editor, user save, HTTP 403, unchanged records passed')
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
  assert.equal(saved,5)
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
      assert.equal(url.searchParams.get('count'),'30')
      const state=url.searchParams.get('status')
      const pos=Number(url.searchParams.get('start'))
      const record={user:{id:wrongOwner?'999':'456'},rating:{value:4},status:state,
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
  wrongOwner=true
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
  await page.close()
  console.log(site,'Chromium offline integration passed')
 }
 } finally {await browser.close()}
}
main().catch(e=>{console.error(e);process.exitCode=1})
