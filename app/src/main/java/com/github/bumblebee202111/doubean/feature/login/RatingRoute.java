package com.github.bumblebee202111.doubean.feature.login;

import java.net.URI;
import java.util.Set;

/** Only a mobile rendition of this exact subject can initiate the single preflight fallback. */
public final class RatingRoute {
    private RatingRoute() {}

    public static String destination(String url, String site, String id, boolean viaMine) {
        URI uri = WebPolicy.parse(url);
        if (uri == null || !Set.of("movie", "book").contains(site) || id == null || !id.matches("[0-9]{1,16}")) {
            return "blocked";
        }
        String path = uri.getRawPath().replaceFirst("/$", "");
        String subject = "/subject/" + id;
        if ((site + ".douban.com").equals(uri.getHost())) {
            if (!viaMine && path.equals(subject)) return "ready";
            if (viaMine && (path.equals("/mine") || path.matches("/people/[a-zA-Z0-9_.-]{1,127}"))
                && !path.endsWith("/.") && !path.endsWith("/..")) return "ready";
        }
        if ("m.douban.com".equals(uri.getHost())) {
            if (!viaMine && (path.equals("/" + site + subject)
                || ("movie".equals(site) && path.equals("/tv" + subject)))) return "use-mine";
        }
        String issue = ShelfFlow.issue(ShelfFlow.classify(url, 200, site, null), 200);
        return switch (issue) {
            case "mobile", "redirect" -> "rating-route";
            default -> issue;
        };
    }
}
