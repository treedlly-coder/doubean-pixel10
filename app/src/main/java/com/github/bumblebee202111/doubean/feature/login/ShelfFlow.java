package com.github.bumblebee202111.doubean.feature.login;

import java.net.URI;
import java.util.Set;

// The account navigation bar cannot complete a shelf operation. Only decoded rows do.
public final class ShelfFlow {
    public enum Step { HOME, LIST, MOBILE, LOGIN, VERIFY, REDIRECT, DENIED, LIMITED, HTTP, BLOCKED }
    private ShelfFlow() {}

    public static Step classify(String url, int status, String site, String route) {
        URI uri = WebPolicy.parse(url);
        if (uri == null || !Set.of("book","movie").contains(site)) return Step.BLOCKED;
        String h = uri.getHost();
        String path = uri.getPath().replaceFirst("/$", "");
        if (status == 429) return Step.LIMITED;
        if (status >= 500) return Step.HTTP;
        if ("sec.douban.com".equals(h) || path.matches(".*/(captcha|verify|verify_phone|security)(/.*)?")) return Step.VERIFY;
        if (status == 401 || "accounts.douban.com".equals(h) || path.endsWith("/login")) return Step.LOGIN;
        if (status == 403) return Step.DENIED;
        if (status >= 400) return Step.HTTP;
        if ("m.douban.com".equals(h)) return Step.MOBILE;
        if (route != null && h.equals(site+".douban.com") && path.equals(route)) return Step.LIST;
        if ((h.equals(site+".douban.com") || h.equals("www.douban.com"))
            && (path.isEmpty() || path.equals("/mine") || path.matches("/people/[A-Za-z0-9_.-]+"))) return Step.HOME;
        return Step.REDIRECT;
    }

    public static String issue(Step s, int status) {
        return switch (s) {
            case LOGIN -> "login";
            case VERIFY -> "site";
            case LIMITED -> "limited";
            case DENIED -> "denied";
            case HTTP -> "http-" + status;
            case BLOCKED -> "blocked";
            case MOBILE -> "mobile";
            default -> "redirect";
        };
    }
}
