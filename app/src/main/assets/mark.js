// Invoked only for a confirmed change on a first-party document. No session data leaves the page.
async function commitMark(q, before, path, opts, read, check, problem, errorOf) {
    const {form,status,stars} = before
    const {desired,score} = q
    if (!['wish','do','collect'].includes(desired) || !Number.isInteger(score) ||
        score < 0 || score > 5 || (score > 0 && desired !== 'collect')) return {error:'request'}
    if (desired === status && (!score || score === stars)) return {status,stars}
    if (q.from !== status || q.previous !== stars) return {error:'changed'}
    const radio = form.querySelector('input[name="interest"][value="'+desired+'"]')
    if (!radio || radio.disabled) return {error:'unsupported'}
    const action = new URL(form.getAttribute('action') || '',location.href)
    if (action.origin !== location.origin || action.pathname !== path || action.username ||
        action.password || form.method !== 'post') return {error:'layout'}

    // Use the site's form protection in the same HTTPS context as the form itself.
    // Only the anti-CSRF value is needed. Never enumerate cookies or read login credentials.
    const body = new URLSearchParams(new FormData(form))
    let ck = action.searchParams.get('ck') || body.get('ck') ||
        document.querySelector('form input[type=hidden][name=ck]')?.value
    if (!ck && globalThis.cookieStore) {
        try { ck = (await globalThis.cookieStore.get('ck'))?.value } catch {}
    }
    ck = (ck || '').replace(/^"([^"]+)"$/,'$1')
    if (!/^[A-Za-z0-9_-]{1,128}$/.test(ck)) return {error:'form-expired'}
    if (body.has('ck')) body.set('ck',ck)
    // Keep existing tags, privacy and text. Do not opt into timeline sharing.
    for (const key of [...body.keys()]) {
        if (/^(share|broadcast|sync)/i.test(key)) body.delete(key)
    }
    body.set('interest',desired)
    if (score) body.set('rating',String(score))
    else if (desired !== 'collect' || !stars) body.delete('rating')
    else body.set('rating',String(stars))

    // One write; a refused request, verification prompt or rate limit stops the transaction.
    try {
        const reply = await fetch(path+'?ck='+encodeURIComponent(ck),{...opts,method:'POST',body})
        check(reply)
        if (reply.status !== 204) {
            const data = await reply.json()
            if (Number(data?.code) >= 500) return {error:'unconfirmed'}
            const issue = problem(data)
            if (issue) return {error:issue==='limited' ? 'unconfirmed' : issue}
        }
    } catch (e) {
        const code = errorOf(e,'unconfirmed')
        if (code === 'denied') return {error:'write-denied'}
        if (code === 'limited') return {error:'write-limited'}
        if (code !== 'network' && code !== 'unconfirmed') return {error:code}
        return {error:'unconfirmed'}
    }
    // Read back both fields. A 200 response alone is not evidence of a saved mark.
    for (const delay of [300,1000,1800]) {
        await new Promise(resolve=>setTimeout(resolve,delay))
        try {
            const fresh = await read()
            if (fresh.status === desired && (!score || fresh.stars === score))
                return {status:fresh.status,stars:fresh.stars}
        } catch (e) {
            const code = errorOf(e,'unconfirmed')
            if (code === 'denied') return {error:'check-denied'}
            return {error:['login','limited','site'].includes(code) ? code : 'unconfirmed'}
        }
    }
    return {error:'unchanged'}
}
