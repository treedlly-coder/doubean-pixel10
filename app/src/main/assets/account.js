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
            const u = new URL(link.getAttribute('href'),location.href)
            const user = u.pathname.match(/^[/]people[/]([a-zA-Z0-9_.-]{1,127})[/]?$/)?.[1]
            if (user && u.origin===location.origin) found.add(user)
        }
        if (found.size===1) name = [...found][0]
    }
    if (!name || name==='.' || name==='..') return {error:'mobile'}
    if (q.route && q.route !== '/people/' + name + '/' + q.status) return {error:'destination'}
    const root = '/rexxar/api/v2/user/'
    const read = async path => {
        const res = await fetch(path, {mode:'same-origin', credentials:'same-origin', cache:'no-store', redirect:'error'})
        if (!res.ok) return {error:({401:'login',403:'denied',429:'limited'})[res.status] || 'mobile'}
        const data = await res.json()
        return data && !data.code ? data : {error:'mobile'}
    }
    try {
        let id=name
        if (!/^[0-9]{1,20}$/.test(id)) {
            const user = await read(root + encodeURIComponent(name))
            if (user.error) return {error:user.error}
            if (user.uid && String(user.uid)!==name) return {error:'destination'}
            id=String(user.id)
            if (!/^[0-9]{1,20}$/.test(id)) return {error:'mobile'}
        }
        const data = await read(root+id+'/interests?type='+q.site+'&status='+state+'&start='+q.start+'&count=30')
        if (data.error) return {error:data.error}
        if (!Array.isArray(data.interests)) return {error:'mobile'}
        if (data.start!=null && Number(data.start)!==q.start) return {error:'paging'}
        const rows = []
        for (const mark of data.interests) {
            const item = mark?.subject
            if (!item || !/^[0-9]{1,16}$/.test(String(item.id)) || !item.title) continue
            if (mark.user?.id && String(mark.user.id)!==id) return {error:'destination'}
            if (mark.status && mark.status!==state) return {error:'destination'}
            if (item.type && !(q.site==='book' ? item.type==='book' : ['tv','movie'].includes(item.type))) continue
            const rating = Number(mark.rating?.value)
            const image = item.pic?.normal || item.cover?.url || item.cover_url || item.pic?.large || ''
            rows.push({id:String(item.id),title:String(item.title).slice(0,150),meta:String(item.card_subtitle||'').slice(0,130),
                stars:Number.isInteger(rating) && rating>=1 && rating<=5 ? rating : 0,image:String(image).slice(0,500),
                tv:item.type==='tv'||item.subtype==='tv'})
        }
        if (!rows.length && (data.interests.length || Number(data.total)!==0)) return {error:'mobile'}
        const end=q.start+data.interests.length
        return {rows,next:rows.length && (end<Number(data.total) || (data.total==null && data.interests.length===30)) ? end : 0}
    } catch { return {error:'mobile'} }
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
        return {route:'/people/' + uid + '/' + q.status}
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

// Runs only on a first-party document opened from /mine/. Return structured rows or a rating, never form HTML.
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
    if (location.origin !== origin || q.op === 'list') return {error:'site'}
    const profile = /^[/]people[/]([a-zA-Z0-9_.-]+)[/]?$/
    const owner = location.pathname.match(profile)
    const nav = document.querySelector('#db-global-nav,.global-nav')
    if (nav?.querySelector('a[href*="/passport/login"], a.nav-login')) return {error:'login'}
    if (!owner && !/^[/]mine[/]?$/.test(location.pathname)) return {error:'site'}
    if (!owner && !nav?.querySelector('.nav-user-account,a[href*="/accounts/logout"]')) return {error:'login'}
    const opts = {mode:'same-origin', credentials:'same-origin', cache:'no-store', redirect:'error'}
    async function request(path, extra) {
        const res = await fetch(path, {...opts, ...extra})
        if (!res.ok) throw Error('network')
        return res
    }
    if (!/^[0-9]{1,16}$/.test(q.id)) return {error:'site'}
    const path = '/j/subject/' + q.id + '/interest'
    const headers = {'X-Requested-With':'XMLHttpRequest', Accept:'application/json'}
    async function read() {
        const response = await request(path, {headers})
        const data = await response.json()
        if (!data.html) throw Error('layout')
        const doc = new DOMParser().parseFromString(data.html,'text/html')
        const form = doc.querySelector('form')
        if (!form || !form.querySelector('input[name="interest"][value="collect"]')) throw Error('layout')
        const selected = form.querySelector('input[name="interest"]:checked')?.value
        const status = (Object.hasOwn(data,'interest_status') ? data.interest_status : selected) || ''
        const control = form.querySelector('#n_rating,input[name="rating"]')
        const value = Number(control?.value || control?.getAttribute('rating') || 0)
        const stars = Number.isInteger(value) && value >= 1 && value <= 5 ? value : 0
        return {form, stars, status:['wish','do','collect'].includes(status) ? status : ''}
    }
    const {form, stars, status} = await read()
    if (q.op === 'read') return {stars, status}
    if (q.op !== 'save' || !Number.isInteger(q.stars) || q.stars < 1 || q.stars > 5) return {error:'request'}
    if (q.previous !== stars || q.status !== status) return {error:'changed'}
    if (stars === q.stars && status === 'collect') return {stars,status}
    const target = new URL(form.getAttribute('action') || '', origin)
    if (target.origin !== origin || target.pathname !== path || form.method.toLowerCase() !== 'post') return {error:'layout'}
    // Preserve the current form (including visibility, tags and comment). Never opt into sharing.
    const body = new URLSearchParams(new FormData(form))
    for (const key of [...body.keys()]) if (/^(share|broadcast|sync)/i.test(key)) body.delete(key)
    body.set('interest','collect')
    body.set('rating',String(q.stars))
    try {
        await request(path,{method:'POST',headers,body})
        const confirmed = await read()
        if (confirmed.stars === q.stars && confirmed.status === 'collect') return {stars:q.stars, status:'collect'}
    } catch (_) {}
    return {error:'unconfirmed'}
}
