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
  let saved=0, stars=0, refused=false
  const out=[]
  await page.route('**/*',async route=>{
   const req=route.request()
   const url = new URL(req.url())
   assert.equal(url.origin,origin)
   const body = html=>route.fulfill({contentType:'text/html',body:html})
   if (url.pathname==='/mine/') return body('<div id="db-global-nav"><div class="nav-user-account"><a href="/accounts/">我的帐号</a></div></div><div class="article"><h2>读过 <a href="/people/reader/collect">全部</a></h2></div>')
   if (variant==='picture' && url.pathname==='/people/reader/collect') return body(`<div class="article"><ul class="subject-list"><li class="subject-item">
     <div class="pic"><a href="/subject/321/"><img alt="" src="https://img1.doubanio.com/view/sample.jpg"></a></div>
     <div class="info"><h2><a href="/subject/321/">测试书名</a></h2><div class="pub">测试作者</div><span class="rating4-t"></span></div>
     </li></ul></div>`)
   if (url.pathname==='/people/reader/') return body('<div id="db-global-nav"><div class="nav-user-account"><a href="/people/reader/">me</a></div></div>')
   if (url.pathname==='/people/reader/collect') return body(`<div class="grid-view">
     <div class="item"><div class="pic"><img src="https://img1.doubanio.com/view/test.jpg"></div>
     <div class="info"><ul><li class="title"><a href="/subject/321/"><em>测试条目</em> / Test</a></li><li class="intro">测试资料</li>
     <li><span class="rating4-t"></span></li></ul></div></div></div>
     <div class="paginator"><span class="next"><a href="?start=15">下一页</a></span></div>`.replace('href="?start=15"','href="/people/reader/collect?start=15"'))
   if (url.pathname==='/j/subject/321/interest') {
    if (req.method()==='POST') {
      saved++
      const form=new URLSearchParams(req.postData())
      out.push(Object.fromEntries(form.entries()))
      if (!refused) stars=Number(form.get('rating'))
      return route.fulfill({json:{ok:true}})
    }
    const interest=stars?'collect':'wish'
    const form=`<form action="/j/subject/321/interest" method="POST" class="a_interest_form">
     <input type="radio" name="interest" value="wish" ${stars?'':'checked'} />
     <input type="radio" name="interest" value="collect" ${stars?'checked':''} />
     <input type="hidden" name="rating" id="n_rating" value="${stars||''}" />
     <textarea name="comment">保持原样</textarea>
     <input name="tags" value="历史" type="text" />
     <input name="private" type="checkbox" checked>
     <input name="share-shuo" type="checkbox" checked>
     </form>`
    return route.fulfill({json:{interest_status:interest,html:form}})
   }
   return route.abort()
  })
  await page.goto(origin+'/people/reader/')
  async function execute(args) {
    await page.evaluate(script.replace('$args',JSON.stringify({site,id:'321',...args})))
    await page.waitForFunction(()=>window.__doubeanReply!==null)
    return await page.evaluate(()=>window.__doubeanReply)
  }
  assert.deepEqual(await execute({op:'read'}),{status:'wish',stars:0})
  const list=await execute({op:'list',status:'collect',start:0})
  assert.equal(list.next,15)
  assert.deepEqual(list.rows[0],{id:'321',title:'测试条目',meta:'测试资料',image:'https://img1.doubanio.com/view/test.jpg',stars:4})
  assert.equal(saved,0)
  const q={op:'save',stars:4,previous:0,status:'wish'}
  assert.deepEqual(await execute(q),{stars:4,status:'collect'})
  assert.deepEqual(out[0],{rating:'4',interest:'collect',tags:'历史',comment:'保持原样',private:'on'})
  assert.equal((await execute(q)).error,'changed')
  assert.equal(saved,1)
  refused=true
  assert.equal((await execute({...q,status:'collect',stars:5,previous:4})).error,'unconfirmed')
  assert.equal(saved,2)
  await page.evaluate(()=>document.querySelector('#db-global-nav').innerHTML='<a class="nav-login" href="/passport/login">login</a>')
  assert.equal((await execute(q)).error,'login')
  assert.equal(saved,2)
  await page.goto(origin+'/people/reader/')
  variant='picture'
  const req={op:'list',status:'collect',start:0}
  const picture = await execute(req)
  await page.goto(origin+'/mine/')
  const mine = await execute(req)
  console.log(site,'image before heading:',picture.error||'ok','shelf link outside account menu:',mine.error||'ok')
  assert.equal(picture.error,'layout')
  assert.equal(mine.error,'layout')
  await page.close()
  console.log(site,'Chromium offline integration passed')
 }
 } finally {await browser.close()}
}
main().catch(e=>{console.error(e);process.exitCode=1})
