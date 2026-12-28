package com.github.bumblebee202111.doubean.feature.login;

import java.net.URI;
import java.util.Locale;
import java.util.Set;

/** Only fixed, first-party sites can take the top frame. Never accept an external login return URL. */
public final class WebPolicy {
    private WebPolicy() {}
    public static final String HOME = "https://book.douban.com/latest";
    public static final String LOGIN = "https://accounts.douban.com/passport/login?source=book&redir=https%3A%2F%2Fbook.douban.com%2Flatest";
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
        if ("book.douban.com".equals(uri.getHost())) {
            return path.equals("/latest") || path.equals("/latest/") || path.equals("/");
        }
        return ("www.douban.com".equals(uri.getHost()) || "movie.douban.com".equals(uri.getHost()))
            && path.equals("/");
    }

    public static AccountState verdict(String url, String marker) {
        if (!proofPage(url)) return AccountState.UNKNOWN;
        if ("1".equals(marker)) return AccountState.ACTIVE;
        if ("0".equals(marker)) return AccountState.SIGNED_OUT;
        return AccountState.UNKNOWN;
    }

    // Only a tri-state flag from the navigation area. No credentials, cookies or DOM text.
    public static final String PROOF = """
        (function(){
          const ok = location.origin === 'https://book.douban.com'
            ? ['/','/latest','/latest/'].includes(location.pathname)
            : ['https://www.douban.com','https://movie.douban.com'].includes(location.origin)
              && location.pathname === '/';
          if (!ok) return -1;
          const nav = document.querySelector('#db-global-nav, .global-nav');
          const yes = nav && nav.querySelector('a[href*="/accounts/logout"],a[href*="/passport/logout"]');
          const no = document.querySelector('a[href*="accounts.douban.com/passport/login"],iframe[src*="/passport/login"]');
          return yes && no ? -1 : yes ? 1 : no ? 0 : -1;
        })()
        """;
}
