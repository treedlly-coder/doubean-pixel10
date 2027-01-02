// Some WebView providers report an error document without onReceivedHttpError.
// Use the navigation status when available. Only inspect short, standalone error text.
function documentIssue() {
    const code = globalThis.performance?.getEntriesByType?.('navigation')?.[0]?.responseStatus
    if (code === 401) return 'login'
    if (code === 429) return 'limited'
    if (code === 403) return 'denied'
    if (code >= 400 && code < 600) return 'http-' + code
    const body = document.body
    if (!body || body.querySelector('#db-global-nav,.article,.subject-list,.grid-view,form,#captcha_image')) return null
    const text = body.textContent?.trim() || ''
    if (text.length > 1024) return null
    const message = ((document.title || '') + ' ' + text).trim()
    if (/^(?:HTTP[ /0-9.]*\s*)?(?:429\b|too many requests\b|请求过于频繁|访问过于频繁)/i.test(message)) return 'limited'
    if (/^(?:HTTP[ /0-9.]*\s*)?(?:403\b|forbidden\b|access denied\b|拒绝访问|访问被拒绝|禁止访问|无权访问)/i.test(message)) return 'denied'
    return null
}

// Optional display fields are independent. Never take an image or display name
// from an unrelated recommendation or the first /people/ link on the page.
function displayFields(user) {
    const first = (...values) => values.find(v=>typeof v==='string' && v.trim())?.trim() || ''
    const pic = user?.avatar
    const images=[user?.large_avatar, user?.avatar_large, pic?.large, pic?.normal, pic?.url, pic]
    const avatar=images.find(value=>{
        if (typeof value!=='string' || value.length>500 || !/^(?:https?:)?\/\//i.test(value)) return false
        try {
            const u=new URL(value,'https://m.douban.com/')
            return !u.username && !u.password && !u.port && /\.(douban|doubanio)\.com$/.test(u.hostname)
        } catch { return false }
    })
    return {name:first(user?.name,user?.nickname).slice(0,60),avatar:avatar||''}
}
const foreignArea='.comment,.comments,.review,.review-item,.feed,.feeds,.status-item,.recommendations,#recommendations,.related-info,.subject-list,.grid-view,.interest-list,.rec-users,.friend-list,.following,.followers'
function headerFields(id) {
    if (!document.querySelectorAll) return {}
    const matches=[...document.querySelectorAll('#db-usr-profile,.nav-user-account,.user-info,.user-profile,.profile-header')]
    for (const box of matches) {
        if (box.closest(foreignArea)) continue
        const links=[...box.querySelectorAll('a[href*="/people/"]')]
        const anchors=links.filter(a=>{
            if (a.closest(foreignArea)) return false
            try {
                const url=new URL(a.getAttribute('href'),location.href)
                return [location.origin,'https://www.douban.com'].includes(url.origin) &&
                    !url.username && !url.password && url.pathname.replace(/\/$/,'')==='/people/'+id
            } catch { return false }
        })
        // Reject mixed profile cards rather than borrowing their name or picture.
        if (links.some(a=>!anchors.includes(a) && /\/people\/[^/?#]+\/?(?:[?#]|$)/.test(a.getAttribute('href')))) continue
        const ownPage=location.pathname.replace(/\/$/,'')==='/people/'+id
        if (!anchors.length && !(ownPage && box.matches('#db-usr-profile,.profile-header,.user-profile'))) continue
        const image=anchors.map(a=>a.querySelector('img')).find(Boolean) ||
            box.querySelector('.avatar img,img.avatar,.userface img,img.userface,.pic img')
        // A heading may also contain location, signature and edit controls.
        // Only a menu label (never a supplied nickname) has a UI suffix.
        const direct = el => [...(el?.childNodes || [])].find(n=>n.nodeType===3 && n.textContent.trim())?.textContent.trim()
        const label=box.querySelector('.nickname,.user-name,.name')
        const menu=box.matches('.nav-user-account')
        const generic=/^(我的豆瓣|我的主页|个人主页|我的帐号|我的账号|豆瓣账号|账户|头像|我的|豆瓣)$/
        const meaningful=v=>v && !generic.test(v.replace(/\s+/g,''))
        const heading=box.querySelector('h1')
        const account=menu && box.querySelector('.bn-more > span,.bn-more')
        const explicit=[label && !label.closest(foreignArea) && label.textContent.trim(),
            heading && !heading.closest(foreignArea) && direct(heading),image?.alt?.trim()].find(meaningful)
        // A generic alt or menu item must not shadow a verified owner link.
        const linked=[account && (direct(account) || direct(account.querySelector('span'))),
            ...anchors.map(a=>a.textContent.trim())].filter(meaningful)
            .map(v=>menu ? v.replace(/的[账帐]号$/,'').trim() : v).find(meaningful)
        const profile=displayFields({name:(explicit || linked || '').replace(/\s+/g,' ').trim(),
            avatar:image?.getAttribute('data-src')||image?.getAttribute('data-original')||image?.getAttribute('src')})
        if (profile.name || profile.avatar) return profile
    }
    return {}
}

// Read only the signed-in mobile profile reached by the app's own /mine/ navigation.
// No account identifiers, page contents, credentials or request headers are logged.
async function mobileShelf(q) {
    if (location.origin !== 'https://m.douban.com' || q.op !== 'list' ||
        !['movie','book'].includes(q.site) || !Number.isSafeInteger(q.start) || q.start < 0)
        return {error:'destination'}
    const state = {collect:'done',do:'doing',wish:'mark'}[q.status]
    if (!state) return {error:'request'}
    const match = location.pathname.match(/^[/]people[/]([a-zA-Z0-9_.-]{1,127})[/]?$/)
    if (document.querySelector('form[action*="/passport/login"],.nav-login')) return {error:'login'}
    if (document.querySelector('#captcha_image,form[action*="/captcha"],#captcha-form')) return {error:'site'}
    let name = match?.[1]
    if (!name && /^[/]mine[/]?$/.test(location.pathname)) {
        const links = document.querySelectorAll('.user-info a[href*="/people/"],.user-profile a[href*="/people/"],.profile-header a[href*="/people/"]')
        const found = new Set()
        for (const link of links) {
            if (link.closest(foreignArea)) continue
            let u
            try { u=new URL(link.getAttribute('href'),location.href) } catch { continue }
            if (u.username || u.password) continue
            const user = u.pathname.match(/^[/]people[/]([a-zA-Z0-9_.-]{1,127})[/]?$/)?.[1]
            if (user && u.origin===location.origin) found.add(user)
        }
        if (found.size===1) name = [...found][0]
    }
    if (!name || name==='.' || name==='..') return {error:'mobile'}
    if (q.route && q.route !== '/people/' + name + '/' + q.status) return {error:'destination'}
    const root = '/rexxar/api/v2/user/'
    const read = async path => {
        const res = await fetch(path, {mode:'same-origin', credentials:'same-origin', cache:'no-store', redirect:'manual',
            ...(q.profileOnly ? {signal:AbortSignal.timeout(4500)} : {})})
        if (res.type==='opaqueredirect') return {error:'site'}
        if (!res.ok) return {error:({401:'login',403:'denied',429:'limited'})[res.status] || 'mobile'}
        const raw = await res.text()
        if (/^\s*</.test(raw) && /captcha|安全验证|访问验证|异常请求|禁止访问|sec\.douban\.com|登录豆瓣|豆瓣登录/i.test(raw)) return {error:'site'}
        let data
        try { data=JSON.parse(raw) } catch { return {error:'mobile'} }
        if (data && !['','false','0','null'].includes(String(data.banned??'').toLowerCase())) return {error:'site'}
        if (data?.code!=null && String(data.code)!=='0') return {error:({401:'login',403:'denied',429:'limited'})[data.code] || 'mobile'}
        return data || {error:'mobile'}
    }
    try {
        const numeric=/^[0-9]{1,20}$/.test(name)
        let id=name, verifiedAlias
        const profile = {name:'',avatar:''}
        function fill(user) {
            const values = displayFields(user)
            profile.name ||= values.name
            profile.avatar ||= values.avatar
        }
        // Only reuse a binding issued by the native reader for this exact
        // loaded document. No mapping survives a redirect, tab or account change.
        if (q.boundAlias===name && /^[0-9]{1,20}$/.test(q.boundId) && !numeric && !q.profileOnly) {
            id=q.boundId
            verifiedAlias=name
        } else if (q.profileOnly || !numeric || (q.verifyAlias===true && q.start===0 && !q.summary)) {
            // A direct shelf can be the first identity seen after an interrupted save.
            // Compare only a UID from a profile whose numeric owner was verified here.
            let user
            try { user=await read(root+encodeURIComponent(name)) }
            catch { user={error:'mobile'} }
            if (user.error && (!numeric || user.error!=='mobile')) return {error:user.error}
            if (numeric && user.id==null && !user.error) user={error:'mobile'}
            if (!user.error) {
                if (numeric ? String(user.id)!==name : String(user.uid)!==name) return {error:'destination'}
                id=String(user.id)
                if (!/^[0-9]{1,20}$/.test(id)) return {error:'mobile'}
                // Only the validated profile can bind a mobile id to a desktop uid.
                if (typeof user.uid==='string' && /^[a-zA-Z0-9_.-]{1,127}$/.test(user.uid) &&
                    user.uid!=='.' && user.uid!=='..') verifiedAlias=user.uid
                fill(user)
            }
        }
        if (q.profileOnly) {
            fill(headerFields(name))
            return {owner:id,alias:name,verifiedAlias,profile,rows:[],next:0}
        }
        const summary = q.summary===true && q.start===0 && q.status==='collect'
        async function pageFor(state, offset, count) {
            const data = await read(root+id+'/interests?type='+q.site+'&status='+state+'&start='+offset+'&count='+count)
            if (data.error) return {error:data.error}
            if (!Array.isArray(data.interests)) return {error:'mobile'}
            if (data.start!=null && Number(data.start)!==offset) return {error:'paging'}
            const rows = []
            for (const mark of data.interests) {
                const item = mark?.subject
                if (!item || !/^[0-9]{1,16}$/.test(String(item.id)) || !item.title) continue
                if (mark.user?.id && String(mark.user.id)!==id) return {error:'destination'}
                if (String(mark.user?.id)===id) fill(mark.user)
                if (mark.status && mark.status!==state) return {error:'destination'}
                if (item.type && !(q.site==='book' ? item.type==='book' : ['tv','movie'].includes(item.type))) continue
                const rating = Number(mark.rating?.value)
                const image = item.pic?.normal || item.cover?.url || item.cover_url || item.pic?.large || ''
                rows.push({id:String(item.id),title:String(item.title).slice(0,150),meta:String(item.card_subtitle||'').slice(0,130),
                    stars:Number.isInteger(rating) && rating>=1 && rating<=5 ? rating : 0,image:String(image).slice(0,500),
                    tv:item.type==='tv'||item.subtype==='tv',
                    status:({done:'collect',doing:'do',mark:'wish'})[state],updated:String(mark.create_time||mark.update_time||'').slice(0,32)})
            }
            if (!rows.length && (data.interests.length || Number(data.total)!==0)) return {error:'mobile'}
            const end=offset+data.interests.length
            const total=Number.isSafeInteger(data.total) && data.total>=end ? data.total : undefined
            return {rows,total,next:rows.length && (end<Number(data.total) || (data.total==null && data.interests.length===30)) ? end : 0}
        }
        const first=await pageFor(state,q.start,summary?3:30)
        if (first.error) return first
        const counts={[q.status]:first.total}
        // One overview per session. Never retry a rejected read or turn a missing total into zero.
        if (summary) {
            for (const [status,kind] of [['do','doing'],['wish','mark']]) {
                const extra=await pageFor(kind,0,3)
                if (extra.error) return {error:extra.error==='mobile'?'summary':extra.error}
                counts[status]=extra.total
                first.rows.push(...extra.rows)
            }
            first.next=0
        }
        return {...first,counts,profile,owner:id,verifiedAlias}
    } catch { return {error:q.summary?'summary':'mobile'} }
}

// Resolve only account-owned links on the page reached from /mine/. Never use an arbitrary profile in a feed.
function shelfPage(q, origin) {
    const here = new URL(location.href)
    const allowed = ['wish','do','collect']
    if (!allowed.includes(q.status) || !Number.isSafeInteger(q.start) || q.start < 0) return {error:'request'}
    const nav = document.querySelector('#db-global-nav,.global-nav')
    if (nav?.querySelector('a[href*="/passport/login"],a[href*="/accounts/login"],a.nav-login') ||
        document.querySelector('form[action*="/passport/login"],iframe[src*="/passport/login"]')) return {error:'login'}
    if (document.querySelector('#captcha_image,form[action*="/captcha"],#captcha-form')) return {error:'site'}
    const profile = /^[/]people[/]([A-Za-z0-9_.-]+)(?:[/](wish|do|collect))?[/]?$/
    const me = here.pathname.match(profile)
    const clean = id => id && id !== '.' && id !== '..' && id.length < 128
    const linkURL = node => {
        const href = node?.getAttribute('href')
        if (!href) return null
        try { return new URL(href,here) } catch { return null }
    }
    if (q.stage !== 'records') {
        if (!me && !/^[/]mine[/]?$/.test(here.pathname) && here.pathname !== '/') return {error:'profile'}
        const found = new Set()
        function lookup(selector, onlyShelf) {
            for (const anchor of document.querySelectorAll(selector)) {
                if (anchor.closest(foreignArea)) continue
                const u = linkURL(anchor)
                if (!u || ![origin,here.origin,'https://www.douban.com'].includes(u.origin)) continue
                const match = u.pathname.match(profile)
                if (!match || !clean(match[1]) || (onlyShelf && !match[2])) continue
                found.add(match[1])
            }
        }
        if (clean(me?.[1])) found.add(me[1])
        if (!found.size) lookup('#db-usr-profile a[href], .nav-user-account a[href], .user-info .avatar a[href], #db-global-nav a[href*="/people/"]', false)
        if (!found.size) lookup('.article h2 a[href],.article .hd a[href], .article .pl a[href], .user-info a[href], .user-profile a[href],.aside .user-info a[href], #db-nav-book a[href], #db-nav-movie a[href],#book h2 a[href],#movie h2 a[href]', true)
        if (found.size !== 1) return {error:'profile'}
        const uid = Array.from(found)[0]
        return {route:'/people/' + uid + '/' + q.status,profile:headerFields(uid)}
    }
    if (here.origin !== origin || !me || me[2] !== q.status || here.pathname.replace(/[/]$/,'') !== q.route)
        return {error:'destination'}
    if (Number(here.searchParams.get('start') || 0) !== q.start) return {error:'paging'}
    const primary = document.querySelector('.article, #content') || document
    const roots = primary.querySelectorAll('.grid-view,.list-view,.subject-list,.interest-list,.item-list,#list')
    const nodes = roots.length ? [...roots] : [primary]
    const rows = []
    const seen = new Set()
    let candidates = 0
    function subjectId(a) {
        const u = linkURL(a)
        if (!u || !['https:','http:'].includes(u.protocol) || u.host !== here.host) return null
        return u.pathname.match(/^[/]subject[/]([0-9]{1,16})[/]?$/)?.[1]
    }
    const text = node => (node?.textContent || '').replace(/\s+/g,' ').trim()
    for (const root of nodes) {
        for (const a of root.querySelectorAll('a[href*="/subject/"]')) {
            if (a.closest('.aside, .recommendations, #recommendations, .comments, .comment, .review, .tags')) continue
            const id = subjectId(a)
            if (!id || seen.has(id)) continue
            const box = a.closest('.subject-item, .item, .interest-item, .subject-card, .list-item, li.subject, tr, .subject-list > li, .interest-list > li, .grid-view > li, .list-view > li') ||
                a.closest('.info, .pic, li, h2, h3')?.parentElement
            if (!box || box === document.body || box === primary && !roots.length) continue
            candidates++
            const links = [...box.querySelectorAll('a[href*="/subject/"]')].filter(n=>subjectId(n)===id)
            // querySelector with comma-separated selectors returns the first node in document order.
            // Look for the actual title before considering an empty poster link.
            const named = links.find(n=>n.closest('h2,h3,.title,.name') && text(n)) || links.find(n=>text(n))
            const img = links.find(n=>n.querySelector('img'))?.querySelector('img') || box.querySelector('img')
            const title = (text(named?.querySelector('em')) || text(named) || links.find(n=>n.title?.trim())?.title ||
                img?.alt || img?.title || '').trim().slice(0,150)
            if (!title) continue
            const meta = text(box.querySelector('.intro,.pub,.subject-abstract,.abstract')).slice(0,130)
            const rank = box.querySelector('[class*="rating"][class*="-t"],[class*="allstar"]')
            const stars = Number(rank?.className.match(/(?:rating([1-5])-t|allstar([1-5])0)/)?.slice(1).find(Boolean) || 0)
            const image = (img?.getAttribute('data-original') || img?.getAttribute('data-src') || img?.getAttribute('src') || '').slice(0,500)
            rows.push({id,title,meta,stars,image})
            seen.add(id)
            if (rows.length >= 50) break
        }
        if (rows.length >= 50) break
    }
    if (!rows.length) {
        if (candidates) return {error:'titles'}
        if (primary.querySelector('.subject-item,.item,.interest-item,.subject-card,.list-item')) return {error:'links'}
        const empty = primary.querySelector('.empty,.no-item,.no-result,.empty-list') ||
            /(?:暂无|还没有|尚未|没有找到|没有符合|目前没有|共\s*0\s*[部本]|[（(]\s*0\s*[)）])/.test(text(primary.querySelector('.pl2,.pl,.empty-tip,.no-data,h1')) + text(document.querySelector('h1'))) ||
            (roots.length && [...roots].every(n=>!text(n) && !n.querySelector('a,img,script')))
        if (!empty) return {error:'shelf'}
    }
    const more = document.querySelector('.paginator .next a, .next > a, a[rel="next"], link[rel="next"]')
    const next = linkURL(more)
    const offset = next && next.origin === origin && next.pathname.replace(/[/]$/,'') === q.route ? Number(next.searchParams.get('start')) : 0
    return {rows, next: Number.isSafeInteger(offset) && offset > q.start ? offset : 0}
}

// Account-menu links only. A public profile path, nickname or arbitrary profile
// in a comment cannot bind a pending choice to an owner.
function markAlias(nav) {
    const aliases = new Set()
    for (const a of nav?.querySelectorAll?.('.nav-user-account a[href*="/people/"]') || []) {
        if (a.closest(foreignArea)) continue
        let u
        try { u = new URL(a.getAttribute('href'),location.href) } catch { continue }
        if (u.username || u.password || ![location.origin,'https://www.douban.com'].includes(u.origin)) continue
        const alias = u.pathname.match(/^[/]people[/]([A-Za-z0-9_.-]{1,127})[/]?$/)?.[1]
        if (alias && alias!=='.' && alias!=='..') aliases.add(alias)
    }
    return aliases.size===1 ? [...aliases][0] : undefined
}

// Runs only on an approved first-party document. Return structured rows or a rating, never form HTML.
async function accountRequest(q) {
    const origin = 'https://' + q.site + '.douban.com'
    if (!['movie','book'].includes(q.site)) return {error:'site'}
    if (q.op === 'list' && ['https://m.douban.com','https://www.douban.com',origin].includes(location.origin)) {
        const problem = documentIssue()
        if (problem) return {error:problem}
    }
    if (q.op === 'list' && q.stage === 'mobile') return mobileShelf(q)
    if (q.op === 'list' && (location.origin === origin || (q.stage === 'home' && location.origin === 'https://www.douban.com'))) {
        return shelfPage(q, origin)
    }
    if (location.origin !== origin) return {error:'site'}
    if (q.op !== 'read' && (q.op !== 'commit' || typeof commitMark !== 'function')) return {error:'request'}
    if (!/^[0-9]{1,16}$/.test(q.id)) return {error:'site'}
    const subject = '/subject/' + q.id
    const here = location.pathname.replace(/[/]$/,'')
    const profile = /^[/]people[/][A-Za-z0-9_.-]{1,127}$/.test(here) && !here.endsWith('/.') && !here.endsWith('/..')
    if (q.viaMine === true ? (here !== '/mine' && !profile) : here !== subject) return {error:'rating-route'}
    const issue = documentIssue()
    if (issue) return {error:issue}
    if (document.querySelector('#captcha_image,form[action*="/captcha"],#captcha-form')) return {error:'site'}
    const nav = document.querySelector('#db-global-nav,.global-nav')
    if (nav?.querySelector('a[href*="/passport/login"], a.nav-login') ||
        document.querySelector('form[action*="/passport/login"]')) return {error:'login'}
    if (q.viaMine === true && !profile && !nav?.querySelector('.nav-user-account,a[href*="/accounts/logout"],a[href*="/passport/logout"]'))
        return {error:'login'}
    const alias = markAlias(nav)
    if (q.expectedAlias && alias !== q.expectedAlias) return {error:'account-changed'}
    const path = '/j' + subject + '/interest'
    const headers = {'X-Requested-With':'XMLHttpRequest', Accept:'application/json, text/javascript, */*; q=0.01'}
    const opts = {mode:'same-origin',credentials:'same-origin',cache:'no-store',redirect:'manual',headers}
    const fail = code => { throw Error(code) }
    function check(res) {
        if (res.type === 'opaqueredirect') fail('site')
        if (!res.ok) fail(({401:'login',403:'denied',429:'limited'})[res.status] || 'network')
    }
    function problem(data) {
        const msg = [data?.msg,data?.message,data?.error,data?.errormsg].filter(x=>typeof x==='string').join(' ')
        if (/登录|login/i.test(msg)) return 'login'
        if (/频繁|稍后再试/.test(msg)) return 'limited'
        if (data?.captcha || /验证|captcha|安全检查/i.test(msg)) return 'site'
        if (data?.ok===false || data?.success===false || data?.error ||
            Number(data?.r)>0 || Number(data?.code)>=400) return 'refused'
    }
    const known = ['login','site','limited','denied','refused','layout','network']
    const errorOf = (e, fallback) => known.includes(e?.message) ? e.message : fallback
    async function read() {
        let response, data
        try { response = await fetch(path,opts) } catch { fail('network') }
        check(response)
        try { data = await response.json() } catch (e) {
            fail(e?.name === 'SyntaxError' ? 'layout' : 'network')
        }
        const issue = problem(data)
        if (issue) fail(issue)
        if (!data?.html) fail('layout')
        const doc = new DOMParser().parseFromString(data.html,'text/html')
        if (doc.querySelector('form[action*="/passport/login"]')) fail('login')
        if (doc.querySelector('#captcha-form,input[name="captcha-solution"]')) fail('site')
        const form = doc.querySelector('form.a_interest_form') || doc.querySelector('form')
        if (!form || !form.querySelector('input[name="interest"][value="collect"]')) fail('layout')
        const selected = form.querySelector('input[name="interest"]:checked')?.value
        const states = {wish:'wish',mark:'wish',do:'do',doing:'do',collect:'collect',done:'collect'}
        // A default checked radio in a new form is not a saved mark.
        const unmarked = Object.hasOwn(data,'interest_status') && [null,'',false,0,'0'].includes(data.interest_status)
        const status = unmarked ? '' : [data.interest_status, selected].map(s=>Object.hasOwn(states,s) ? states[s] : '').find(Boolean) || ''
        const field = form.querySelector('input[name="rating"]:checked') || form.querySelector('input[name="rating"]:not([type=radio])')
        const marker = form.querySelector('#n_rating')
        const stars = [field?.value, marker?.getAttribute?.('rating'), marker?.dataset?.rating, marker?.value,
            data.interest?.rating?.value, data.interest?.rating].map(Number).find(n=>Number.isInteger(n) && n>=1 && n<=5) || 0
        return {form, stars:unmarked ? 0 : stars, status}
    }
    try {
        const before = await read()
        if (q.op === 'commit') return await commitMark(q,before,path,opts,read,check,problem,errorOf)
        return {stars:before.stars,status:before.status, ...(alias ? {markAlias:alias} : {})}
    } catch (e) { return {error:errorOf(e,'layout')} }
}
