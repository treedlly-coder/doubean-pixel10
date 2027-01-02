"""In a disposable checkout only, put known data behind the real Compose interface."""
import os, re
from pathlib import Path
assert os.environ.get('DOUBEAN_UI_FIXTURE') == '1'
base = Path('app/src/main/java/com/github/bumblebee202111/doubean')

def patch(path, needle, body):
    text = path.read_text()
    assert text.count(needle) == 1, needle
    path.write_text(text.replace(needle, body))

# Force every lazy path through the same Compose parser used in the app, including
# account-state symbols that may not otherwise be visible in a particular fixture.
vectors = re.findall(r"val (\w+) by symbol", (base/'ui/Glyph.kt').read_text())
assert len(vectors)==27
activity = "        super.onCreate(savedInstanceState)"
names = ",".join("com.github.bumblebee202111.doubean.ui.Glyph."+name for name in vectors)
patch(base/'MainActivity.kt',activity,activity+"""
        val vectors = listOf("""+names+""")
        check(vectors.all { it.viewportWidth==24f && it.viewportHeight==24f })
        android.util.Log.i("FixtureVectors","parsed="+vectors.size)
        val icon=getDrawable(R.mipmap.ic_launcher) as android.graphics.drawable.AdaptiveIconDrawable
        val cup=checkNotNull(icon.foreground)
        val bmp=android.graphics.Bitmap.createBitmap(432,432,android.graphics.Bitmap.Config.ARGB_8888)
        cup.setBounds(0,0,432,432)
        cup.draw(android.graphics.Canvas(bmp))
        val sample=listOf(133 to 204,299 to 204,216 to 308,216 to 122).map { (x,y)->bmp.getPixel(x,y) }
        android.util.Log.i("FixtureVectors","cup="+sample.map { Integer.toHexString(it) })
        check(sample.all { it==getColor(R.color.roast) })
        check(bmp.getPixel(216,212)!=getColor(R.color.roast))
        val preview=cacheDir.resolve("cup.png")
        preview.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
        if (intent.getBooleanExtra("brokenPoster",false)) {
            val item=com.github.bumblebee202111.doubean.data.Title("456","重试图片",
                cacheDir.resolve("absent.png").absolutePath,"",com.github.bumblebee202111.doubean.data.Section.BOOK)
            setContent {
                com.github.bumblebee202111.doubean.core.theme.DoubeanTheme(dynamicColor=false) {
                    com.github.bumblebee202111.doubean.ui.PosterViewer(item) { finish() }
                }
            }
            return
        }
""")

patch(Path('app/build.gradle.kts'), 'listOf("arm64-v8a")', 'listOf("x86_64")')
patch(Path('app/src/main/AndroidManifest.xml'), '<uses-permission android:name="android.permission.INTERNET" />', '')
patch(base/'data/Catalog.kt', 'object Catalog {', '''object Catalog {
    fun samples(section: Section) = (1..18).map { i ->
        val art = "android.resource://com.github.bumblebee202111.doubean.pixel10.test/${com.github.bumblebee202111.doubean.R.drawable.ic_launcher_foreground}"
        Title(i.toString(), section.title + "测试" + i, art, "", section,
            if(section==Section.BOOK) "李明 / 2026 / 测试出版社" else "2026 / 美国 / 动作 历史 奇幻 冒险 / 克里斯托弗",score = "8.6", votes = 625042)
    }
''')
patch(base/'data/Catalog.kt','internal suspend fun landing(section: Section, advance: (ShelfCursor) -> Unit = {}) = withContext(Dispatchers.IO) {',
      '''internal suspend fun landing(section: Section, advance: (ShelfCursor) -> Unit = {}) = samples(section).also { advance(ShelfCursor(it.size,true)) }
    private suspend fun original(section: Section, advance: (ShelfCursor) -> Unit) = withContext(Dispatchers.IO) {''')
patch(base/'data/Details.kt', '        val type = item.section.name.lowercase()', '''        android.util.Log.i("FixtureDetail", "page id="+item.id)
        if (item.id.isNotBlank()) return Details("8.6", "海上的风浪逐渐平息，人们终于看见了家乡的灯火。".repeat(8),
            if (item.section==Section.BOOK) listOf("作者  李明","出版社  测试出版社","ISBN  9780000000002","页数  224","出版时间  2022") else listOf("类型  冒险","导演  张林","地区  中国","集数  12"),
            listOf(Review("123","测试长评","作者")), votes = 625042,
            contents="第一章",authorIntro="介绍",
            distribution = listOf(0.014,0.026,0.113,0.365,0.482),
            related = listOf(Catalog.samples(item.section)[1]),
            cast = listOf(Credit("测试导演","导演",null)))
        val type = item.section.name.lowercase()''')
patch(base/'data/Comments.kt','        require(title.id.matches', '''        android.util.Log.i("FixtureComments", "page id="+title.id+" latest="+latest+" start="+start)
        if (latest && title.id=="2") throw CatalogHttp(403)
        if (title.id=="3" && !latest) {
            val entries = (1..10).map { n -> ShortComment((n+start).toString(),"读者","连续短评"+(n+start),"2026-01-02",4,2) }
            return@withContext CommentPage(entries,if (start==0) 10 else null)
        }
        if (latest) return@withContext CommentPage(listOf(
            ShortComment("11","今天","最新测试短评","2026-12-29",5,2),
            ShortComment("12","昨天","中评测试","2026-12-28",3,2),
            ShortComment("13","读者","差评测试","2026-12-27",2,1)),null)
        return@withContext CommentPage(listOf(ShortComment("1","读者","模拟短评","2026-01-01",4,1),ShortComment("2","影迷","模拟隐藏剧透","2026-01-02",5,1,spoiler=true)),null)
        require(title.id.matches''')
patch(base/'feature/login/AccountData.kt','        val writing = args.optString("op") == "commit"', '''        val markResult = context.cacheDir.resolve("verified-test-"+section.name+args.optString("id"))
        if (args.optString("op")=="commit") {
            check(section==Section.BOOK && args.optString("id")=="1" && args.optString("from")=="wish" && args.optInt("previous")==0)
            check(args.optString("desired")=="collect" && args.optInt("score")==4)
            check(markResult.createNewFile())
            android.util.Log.i("FixtureMark","simulated commit")
            throw SessionProblem("check-denied")
        }
        check(args.optString("op")=="read")
        if (markResult.isFile) {
            android.util.Log.i("FixtureMark","verified existing write")
            return JSONObject().put("status","collect").put("stars",4)
        }
        android.util.Log.i("FixtureMark","requested")
        return JSONObject().put("status","wish").put("stars",0)
        val writing = args.optString("op") == "commit"''')
patch(base/'feature/login/AccountPage.kt','    val respond by rememberUpdatedState(result)', '''    val simulatedPicture = LocalContext.current.cacheDir.resolve("cup.png").absolutePath
    LaunchedEffect(section, status) {
        val titles = com.github.bumblebee202111.doubean.data.Catalog.samples(section)
        result(RecordPage(titles.take(3).map { Record(it, 4, "2026-10-01 00:00:00") }, 0,
            mapOf("wish" to 23, "do" to 5, "collect" to 168), "123", "模拟用户", simulatedPicture), null)
    }
    return
    val respond by rememberUpdatedState(result)''')
patch(base/'ui/Shelf.kt','prefs.getBoolean("verified", false)','true')

patch(base/'data/SubjectSearch.kt','internal object SubjectSearch {','internal object SubjectSearch {\n    private val failNext = java.util.concurrent.atomic.AtomicBoolean(true)')
patch(base/'data/SubjectSearch.kt','        val raw = simple(query)', '''        if (query=="李明") android.util.Log.i("FixtureBlocked","works")
        if (!books && start > 0 && failNext.getAndSet(false)) throw java.net.SocketTimeoutException()
        val section = if (books) Section.BOOK else Section.TV
        val rows = Catalog.samples(section)
        val items = org.json.JSONArray()
        val kind = section.name.lowercase()
        for (row in rows.drop(start).take(if (start==0) 2 else 16)) {
            val target = JSONObject().put("title",query+row.title).put("id",row.id)
                .put("uri","douban://douban.com/$kind/${row.id}").put("card_subtitle",row.subtitle)
                .put("rating",JSONObject().put("value",8.6).put("count",625042))
            items.put(JSONObject().put("target",target).put("layout","subject").put("target_type",kind))
        }
        val subjects = JSONObject().put("start",start).put("total",rows.size).put("items",items)
        val parsed = parse(books,JSONObject().put("subjects",subjects).toString(),start)
        if (query.isNotEmpty()) return@withContext parsed.copy(rows=parsed.rows.map { it.copy(image=rows.first().image) })
        val raw = simple(query)''')

patch(base/'data/Explore.kt','        val raw=Catalog.get(url(section,filters,start)', '''        if (start>=0) return@withContext SearchBatch(Catalog.samples(section).map {
            it.copy(title="探索条目"+it.id,votes=888,year="2023")
        })
        val raw=Catalog.get(url(section,filters,start)''')
patch(base/'data/Annual.kt','        read(Catalog.get("https://blog.', '''        if (year>=2022) return@withContext listOf(AnnualList(Section.BOOK,"年度图书",
            listOf(Prize(1,"年度测试图书","测试作者","8.8",null))))
        read(Catalog.get("https://blog.''')
patch(base/'data/Hints.kt','        val host=if (book) "book" else "movie"\n        val base=', '''        if (term=="Demo" && book) return@withContext emptyList()
        if (term=="Demo") return@withContext listOf(Hint("模拟导演","",true,false,"33"))
        val host=if (book) "book" else "movie"
        val base=''')

patch(base/'data/Companions.kt','        val work=details.work','''        if (item.id=="2") android.util.Log.i("FixtureBlocked","editions")
        if (item.id.isNotBlank()) return@withContext false to listOf(item.copy(id="44",title="候选测试版本"))
        val work=details.work''')

patch(base/'data/BookEditions.kt','        val raw = read(selected.page, "https://book.douban.com/")','''        android.util.Log.i("FixtureEditions","read="+selected.id)
        check(selected.id=="44")
        val raw = "<div id='info'>作者: 李明<br>译者: 模拟译者<br>出版社: 对照出版社<br>装帧: 平装<br>出版年: 2025</div>"''')

patch(base/'data/Details.kt','internal object DetailsSource {','''internal object DetailsSource {
    private val attempts=java.util.concurrent.atomic.AtomicInteger()''')
patch(base/'data/Details.kt','        if (item.section==Section.BOOK || !item.id.matches', '''        if (item.section==Section.MOVIE) {
            android.util.Log.i("FixtureScene","movie lead")
            if (attempts.incrementAndGet()==1) throw java.net.SocketTimeoutException()
            return@withContext item.image
        }
        if (item.id.isNotBlank()) return@withContext null
        if (item.section==Section.BOOK || !item.id.matches''')

patch(base/"data/People.kt","        val hint=who.hint","""        if (who.name=="李明") android.util.Log.i("FixtureBlocked","biography")
        if (who.name.isNotBlank()) return@withContext Biography(bio="模拟人物简介")
        val hint=who.hint""")
patch(base/"data/Details.kt","        require(review.id.matches","""        if (review.id=="123") return@withContext listOf(ReviewBlock("第一段公开长评"),ReviewBlock("第二段测试正文",BlockKind.QUOTE))+List(28) { ReviewBlock("测试段落"+it) }
        require(review.id.matches""")

patch(base/'ui/LibraryOverview.kt','Image(saved.asImageBitmap(),','android.util.Log.i("FixtureAvatar","reused")\n                    Image(saved.asImageBitmap(),')
patch(base/'ui/LibraryOverview.kt','overview.avatarLoaded(profile,generation,it)','android.util.Log.i("FixtureAvatar","decoded")\n                                overview.avatarLoaded(profile,generation,it)')

# Count only dispatches that pass the real attachment and focus checks.
patch(base/'ui/Feedback.kt','performHapticFeedback(kind.pattern)',
    'android.util.Log.i("FixtureFeedback",kind.name)\n        performHapticFeedback(kind.pattern)')

# No live supplemental channels, including in the WebView comparison fixture.
patch(base/'data/Channels.kt','    require(lane in section.channels && offset >= 0 && (!lane.ranked || offset < 250))', '''
    if (offset==0) return samples(section).also { advance(ShelfCursor(it.size,true)) }
    require(lane in section.channels && offset >= 0 && (!lane.ranked || offset < 250))''')

# A process restart now reuses a fresh disk snapshot. Reconstruct only the local
# cover scheme in these disposable fixtures, leaving production HTTPS checks intact.
patch(base/'data/Catalog.kt','        val raw = url?.trim()', '''        if (url?.startsWith("android.resource://")==true) return url
        val raw = url?.trim()''')
