// Assist the visible, first-party editor only. Never serialize or submit a form.
function prepareMark(q) {
    if (!['book','movie'].includes(q.site) || location.origin !== 'https://' + q.site + '.douban.com' ||
        !/^[0-9]{1,16}$/.test(q.id) || location.pathname.replace(/[/]$/,'') !== '/subject/' + q.id ||
        !['wish','do','collect'].includes(q.status) || !Number.isInteger(q.stars) ||
        q.stars < 0 || q.stars > 5 || (q.stars && q.status !== 'collect')) return 'stop'
    if (document.querySelector('form[action*="/passport/login"],.nav-login,#captcha-form,#captcha_image')) return 'stop'
    const path = '/j/subject/' + q.id + '/interest'
    function matches(url) {
        try {
            const u = new URL(url,location.href)
            return u.origin === location.origin && !u.username && !u.password && u.pathname === path
        } catch { return false }
    }
    const visible = el => el && el.getClientRects().length > 0 && getComputedStyle(el).visibility !== 'hidden'
    const form = [...document.forms].find(f => visible(f) && f.method === 'post' && matches(f.action) &&
        f.querySelector('input[name="interest"][type=radio]'))
    if (!form) {
        const panel = document.querySelector('#interest_sectl, #interest, .interest-status, .a_interest_ctls')
        if (!panel) return 'wait'
        if (q.locate) panel.scrollIntoView({block:'center'})
        // Open only a matching editor link. Never click a save control, submit button or generic action.
        if (q.open) {
            const link = [...panel.querySelectorAll('a[href]')].find(el => {
                if (!visible(el) || !matches(el.href) || el.target === '_blank') return false
                const label = el.textContent.trim()
                const choice = {wish:['想读','想看'],do:['在读','在看'],collect:['读过','看过']}
                return ['修改','编辑'].includes(label) || choice[q.status].includes(label)
            })
            if (link) {
                link.click()
                return 'opening'
            }
        }
        return 'locate'
    }
    // Only change the local selection in the site's own form. Leave private, tags and comment untouched.
    const radio = form.querySelector('input[name="interest"][type=radio][value="'+q.status+'"]')
    if (!radio || radio.disabled) return 'manual'
    if (!radio.checked) radio.click()
    if (!radio.checked) return 'manual'
    for (const el of form.querySelectorAll('input[type=checkbox][name]')) {
        if (/^(share|broadcast|sync)/i.test(el.name)) el.checked = false
    }
    form.scrollIntoView({block:'center'})
    if (!q.stars) return 'ready'
    const control = form.querySelector('input[type=radio][name=rating][value="'+q.stars+'"]')
    const marker = form.querySelector('#n_rating')
    const field = form.querySelector('input[name=rating]:not([type=radio])')
    const star = form.querySelector('#n_rating_star a[id="star'+q.stars+'"], #n_rating_star [data-rating="'+q.stars+'"], .rating-stars [data-rating="'+q.stars+'"]')
    if (control && !control.disabled) control.click()
    else if (star && !star.closest('button,input') && !star.querySelector('button,input')) {
        star.addEventListener('click',e=>e.preventDefault(),{capture:true,once:true})
        star.click()
    }
    if (control?.checked || Number(field?.value)===q.stars || Number(marker?.getAttribute('rating'))===q.stars) return 'ready'
    // A hidden field without visible feedback isn't a safe preselection. Ask the user to pick the star.
    return 'stars'
}
