// Runs only on a first-party document opened from /mine/. Return structured rows or a rating, never form HTML.
async function accountRequest(q) {
    const origin = 'https://' + q.site + '.douban.com'
    if (!['movie','book'].includes(q.site) || location.origin !== origin) return {error:'site'}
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
    if (q.op === 'list') {
        if (!['wish','do','collect'].includes(q.status) || !Number.isSafeInteger(q.start) || q.start < 0) return {error:'site'}
        const profileLink = nav?.querySelector('.nav-user-account a[href*="/people/"]')
        const uid = owner?.[1] || (profileLink && new URL(profileLink.href).pathname.match(profile)?.[1])
        if (!uid || uid === '.' || uid === '..') return {error:'layout'}
        const path = '/people/' + uid + '/' + q.status
        const res = await request(path + '?start=' + q.start + '&sort=time&mode=grid')
        const doc = new DOMParser().parseFromString(await res.text(), 'text/html')
        if (doc.querySelector('#db-global-nav a[href*="/passport/login"], iframe[src*="/passport/login"]')) return {error:'login'}
        const entries = doc.querySelectorAll('.grid-view .item, .list-view .item, .subject-item, .article .item')
        const rows = []
        for (const box of entries) {
            const link = box.querySelector('.title a[href*="/subject/"],h2 a[href*="/subject/"],.info a[href*="/subject/"],a[href*="/subject/"]')
            if (!link) continue
            const url = new URL(link.getAttribute('href'),origin)
            const id = url.pathname.match(/^[/]subject[/]([0-9]{1,16})[/]?$/)?.[1]
            if (url.origin !== origin || !id) continue
            const img = box.querySelector('img')
            const title = (link.querySelector('em')?.textContent || link.textContent.trim() || link.title || img?.alt || '').trim().slice(0,150)
            if (!title) continue
            const meta = (box.querySelector('.intro,.pub,.subject-abstract')?.textContent || '').trim().slice(0,130)
            const tag = box.querySelector('[class*="rating"][class*="-t"],[class*="allstar"]')
            const stars = Number(tag?.className.match(/(?:rating([1-5])-t|allstar([1-5])0)/)?.slice(1).find(Boolean) || 0)
            rows.push({id, title, meta, stars, image:(img?.getAttribute('data-original') || img?.getAttribute('src') || '').slice(0,500)})
            if (rows.length === 50) break
        }
        if (!rows.length && (entries.length || !doc.querySelector('.grid-view,.list-view,.subject-list,.article .pl2,.article .empty'))) return {error:'layout'}
        const more = doc.querySelector('.paginator .next a,link[rel="next"]')
        const next = more && new URL(more.getAttribute('href'),origin)
        const start = next && next.origin === origin && next.pathname.replace(/[/]$/, '') === path ? Number(next.searchParams.get('start')) : 0
        return {rows, next: Number.isSafeInteger(start) && start > q.start ? start : 0}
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
