package com.github.bumblebee202111.doubean;

import com.github.bumblebee202111.doubean.feature.login.AccountState;
import com.github.bumblebee202111.doubean.feature.login.ShelfFlow;
import com.github.bumblebee202111.doubean.feature.login.RatingRoute;
import com.github.bumblebee202111.doubean.feature.login.ShelfFlow.Step;
import com.github.bumblebee202111.doubean.feature.login.WebPolicy;

public class PolicyChecks {
    static int count;
    static void check(boolean ok) {
        count++;
        if (!ok) throw new AssertionError("Web policy case " + count);
    }
    public static void main(String[] args) {
        check(WebPolicy.parse(WebPolicy.LOGIN) != null);
        check(WebPolicy.parse("https://book.douban.com/subject/100/") != null);
        check(WebPolicy.parse("https://movie.douban.com:443/mine/") != null);
        for (String invalid : new String[]{ null, "", "javascript:void(0)", "file:///tmp/a",
            "http://accounts.douban.com", "https://accounts.douban.com.example.com/",
            "https://accounts.douban.com@elsewhere.example/", "https://x@movie.douban.com/",
            "https://m.douban.com:8080/", "https://www.douban.com/group/abc",
            "https://music.douban.com/", "https://www.douban.com/%67roup/",
            "https://www.douban.com/people/1/statuses", "douban://douban.com/account/verify_phone",
            "https://www.douban.com/ bad" }) {
            check(WebPolicy.parse(invalid) == null);
            check(WebPolicy.verdict(invalid,"1") == AccountState.UNKNOWN);
        }
        check(WebPolicy.verdict(WebPolicy.HOME, "1") == AccountState.ACTIVE);
        check(WebPolicy.verdict(WebPolicy.HOME, "0") == AccountState.SIGNED_OUT);
        check(WebPolicy.verdict(WebPolicy.HOME, "-1") == AccountState.UNKNOWN);
        check(WebPolicy.verdict(WebPolicy.HOME, null) == AccountState.UNKNOWN);
        check(WebPolicy.verdict(WebPolicy.LOGIN, "1") == AccountState.UNKNOWN);
        check(WebPolicy.verdict("https://www.douban.com/people/123/", "-1") == AccountState.UNKNOWN);
        check(WebPolicy.verdict("https://www.douban.com/?success=true", null) == AccountState.UNKNOWN);
        check(WebPolicy.verdict("https://movie.douban.com/", "1") == AccountState.ACTIVE);
        check(WebPolicy.verdict("https://movie.douban.com/people/abc_123/", "1") == AccountState.ACTIVE);
        check(WebPolicy.verdict("https://movie.douban.com/people/abc_123/", null) == AccountState.UNKNOWN);
        check(WebPolicy.verdict("https://sec.douban.com/a", "1") == AccountState.UNKNOWN);
        check(WebPolicy.verdict("https://book.douban.com/subject/99/", "1") == AccountState.ACTIVE);
        check("https://book.douban.com/people/alice-1/collect".equals(WebPolicy.shelfUrl("book","/people/alice-1/collect","collect",0)));
        check("https://movie.douban.com/people/99/do?start=15".equals(WebPolicy.shelfUrl("movie","/people/99/do","do",15)));
        check(WebPolicy.shelfUrl("movie","/people/1/wish","collect",0) == null);
        check(WebPolicy.shelfUrl("book","/people/../collect","collect",0) == null);
        check(WebPolicy.shelfUrl("book","//example.org/people/1/collect","collect",0) == null);
        check(WebPolicy.shelfUrl("book","/people/1/collect?key=x","collect",0) == null);
        check(WebPolicy.shelfUrl("www","/people/1/collect","collect",0) == null);
        check(WebPolicy.shelfUrl("book","/people/1/do","do",-1) == null);
        String route = "/people/alice/collect";
        String mine = "https://movie.douban.com/mine/";
        String target = "https://movie.douban.com" + route;
        check(ShelfFlow.classify(mine,200,"movie",route)==Step.HOME);
        check(ShelfFlow.classify(target+"?start=15",200,"movie",route)==Step.LIST);
        check(ShelfFlow.classify("https://movie.douban.com/people/bob/collect",200,"movie",route)==Step.REDIRECT);
        check(ShelfFlow.classify(target,200,"book",route)==Step.REDIRECT);
        check(ShelfFlow.classify(target,401,"movie",route)==Step.LOGIN);
        check(ShelfFlow.classify(target,403,"movie",route)==Step.DENIED);
        check(ShelfFlow.classify(target,429,"movie",route)==Step.LIMITED);
        check(ShelfFlow.classify(target,502,"movie",route)==Step.HTTP);
        check(ShelfFlow.classify("https://sec.douban.com/a",200,"movie",route)==Step.VERIFY);
        check(ShelfFlow.classify("https://m.douban.com/people/alice/",200,"movie",route)==Step.MOBILE);
        check(ShelfFlow.classify("https://accounts.douban.com/passport/login",200,"movie",route)==Step.LOGIN);
        check(ShelfFlow.classify("https://movie.douban.com.invalid/verify",200,"movie",route)==Step.BLOCKED);
        check(ShelfFlow.classify("https://book.douban.com/people/alice/collect/",200,"book",route)==Step.LIST);
        for (String site : new String[]{"movie","book"}) {
            String base = "https://" + site + ".douban.com";
            String mobile = "https://m.douban.com/" + site + "/subject/987/?source=test";
            check(RatingRoute.destination(base + "/subject/987/",site,"987",false).equals("ready"));
            check(RatingRoute.destination(base + "/subject/987/",site,"987",true).equals("rating-route"));
            check(RatingRoute.destination(mobile,site,"987",false).equals("use-mine"));
            check(RatingRoute.destination(mobile,site,"987",true).equals("rating-route"));
            check(RatingRoute.destination(base + "/mine/",site,"987",true).equals("ready"));
            check(RatingRoute.destination(base + "/people/alice/",site,"987",true).equals("ready"));
            check(RatingRoute.destination(base + "/people/alice/",site,"987",false).equals("rating-route"));
            check(RatingRoute.destination(base + "/people/../",site,"987",true).equals("rating-route"));
            check(RatingRoute.destination(base + "/subject/9870",site,"987",false).equals("rating-route"));
            check(RatingRoute.destination("https://m.douban.com/" + site + "/subject/666/",site,"987",false).equals("rating-route"));
            check(RatingRoute.destination("https://sec.douban.com/verify",site,"987",false).equals("site"));
            check(RatingRoute.destination(WebPolicy.LOGIN,site,"987",true).equals("login"));
            check(RatingRoute.destination("https://m.douban.com.example.com/" + site + "/subject/987/",site,"987",false).equals("blocked"));
        }
        check(RatingRoute.destination("https://m.douban.com/tv/subject/987/","movie","987",false).equals("use-mine"));
        check(RatingRoute.destination("https://m.douban.com/tv/subject/987/","book","987",false).equals("rating-route"));
        System.out.println(count + " checks passed");
    }
}
