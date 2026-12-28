package com.github.bumblebee202111.doubean.feature.login;

import java.net.URI;
import java.util.Locale;
import java.util.Set;

/** Only fixed, first-party sites can take the top frame. Never accept an external login return URL. */
public final class WebPolicy {
    private WebPolicy() {}
    public static final String HOME = "https://movie.douban.com/mine/";
    public static final String BOOK_HOME = "https://book.douban.com/mine/";
    public static final String LOGIN = "https://accounts.douban.com/passport/login?source=movie&redir=https%3A%2F%2Fmovie.douban.com%2Fmine%2F";
    private static final Set<String> SITES = Set.of("douban.com", "www.douban.com", "movie.douban.com",
        "book.douban.com", "m.douban.com", "accounts.douban.com", "search.douban.com", "sec.douban.com");
    private static final Set<String> HIDDEN = Set.of("group", "groups", "music", "status", "statuses", "subject_feed");

    public static URI parse(String url) {
        if (url == null) return null;
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (!"https".equals(uri.getScheme()) || uri.getRawUserInfo() != null ||
            (uri.getPort() != -1 && uri.getPort() != 443) || uri.getHost() == null ||
            !SITES.contains(uri.getHost().toLowerCase(Locale.ROOT))) return null;
        for (String part : uri.getPath().split("/")) {
            if (HIDDEN.contains(part.toLowerCase(Locale.ROOT))) return null;
        }
        return uri;
    }

    public static boolean proofPage(String url) {
        URI uri = parse(url);
        if (uri == null) return false;
        String path = uri.getRawPath();
        if (!Set.of("www.douban.com","book.douban.com","movie.douban.com").contains(uri.getHost())) return false;
        return path.equals("/") || path.equals("/latest") || path.equals("/latest/")
            || path.equals("/mine") || path.equals("/mine/")
            || path.matches("/people/[A-Za-z0-9_.-]+(/(collect|wish|do|doulists))?/?")
            || path.matches("/subject/[0-9]+/?");
    }

    // Only a locally reconstructed, same-site path can become the next WebView navigation.
    public static String shelfUrl(String site, String route, String status, int offset) {
        if (!Set.of("movie","book").contains(site) || !Set.of("collect","wish","do").contains(status)
            || offset < 0 || route == null || !route.matches("/people/[A-Za-z0-9_.-]{1,127}/" + status)
            || route.startsWith("/people/./") || route.startsWith("/people/../")) return null;
        return "https://" + site + ".douban.com" + route + (offset == 0 ? "" : "?start=" + offset);
    }

    public static AccountState verdict(String url, String marker) {
        if (!proofPage(url)) return AccountState.UNKNOWN;
        if ("1".equals(marker)) return AccountState.ACTIVE;
        if ("0".equals(marker)) return AccountState.SIGNED_OUT;
        return AccountState.UNKNOWN;
    }

    // A public profile URL alone never proves identity. Inspect only site navigation.
    public static final String PROOF = """
        (function(check){
          if (!['https://book.douban.com','https://www.douban.com','https://movie.douban.com'].includes(location.origin)) return -1;
          const path = location.pathname;
          if (!['/','/latest','/latest/','/mine','/mine/'].includes(path)
            && !/^[/]people[/][A-Za-z0-9_.-]+([/](collect|wish|do|doulists))?[/]?$/.test(path)
            && !/^[/]subject[/][0-9]+[/]?$/.test(path)) return -1;
          const nav = document.querySelector('#db-global-nav, .global-nav');
          // Fallback only for an explicit check, in this site's own web session.
          // Read only whether /mine/ resolved to a profile on the same origin.
          function checkMine() {
            if (!check || !['https://movie.douban.com','https://book.douban.com'].includes(location.origin)) return -1;
            if (window.__doubeanResult === undefined) {
              window.__doubeanResult = -1;
              fetch('/mine/', {mode:'same-origin', credentials:'same-origin', cache:'no-store'})
                .then(r => {
                  const final = new URL(r.url);
                  if (r.ok && r.redirected && final.origin === location.origin &&
                      /^[/]people[/][A-Za-z0-9_.-]+[/]?$/.test(final.pathname)) window.__doubeanResult = 1;
                }).catch(() => {});
            }
            return window.__doubeanResult === 1 ? 1 : -1;
          }
          if (!nav) return checkMine();
          const yes = nav.querySelector('a[href*="/accounts/logout"],a[href*="/passport/logout"],a[href*="/passport/exit"],.nav-user-account .bn-more,.nav-user-account a[href*="/accounts/"],.nav-user-account a[href*="/people/"]');
          const no = nav.querySelector('a[href*="/passport/login"],a[href*="/accounts/login"],a.nav-login');
          return yes && no ? -1 : yes ? 1 : no ? 0 : checkMine();
        })(false)
        """;
    public static final String VERIFY = PROOF.replace("})(false)", "})(true)");
}
