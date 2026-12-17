package com.group18.band.logic;

import com.group18.band.crawler.CrawlService;
import com.group18.band.crawler.UrlNormalizer;
import com.group18.band.model.CrawlResult;
import com.group18.band.model.Keyword;
import com.group18.band.model.ParsedQuery;
import com.group18.band.model.RankedPage;
import com.group18.band.model.ScoreDetail;
import com.group18.band.model.SearchResult;
import com.group18.band.query.EventDates;
import com.group18.band.query.IntentRanker;
import com.group18.band.query.KnownEntertainers;
import com.group18.band.query.PageSignals;
import com.group18.band.query.QueryIntent;
import com.group18.band.query.QueryParser;
import com.group18.band.query.Scorer;
import com.group18.band.query.SearchIntent;
import com.group18.band.query.SpellingCorrector;
import com.group18.band.query.SynonymTable;
import com.group18.band.query.TextNormalizer;
import com.group18.band.query.WeightTable;
import com.group18.band.rank.PageScorer;
import com.group18.band.rank.RankingService;
import com.group18.band.rank.WebNode;
import com.group18.band.rank.WebTree;
import com.group18.band.rank.WebTreeBuilder;
import com.group18.band.related.RelatedPageFinder;
import com.group18.band.related.Topic;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 階層加權搜尋：解析查詢 → 爬取（快取）→ 建樹 → 後序計分 → 依意圖調整分數 → RankHeap 取前 K 名。負責人：A
 *
 * <p>流程見 docs/plan/01-architecture.md §4.1。單一種子讀取失敗不會讓整個搜尋失敗，只會計入 warnings。
 *
 * <p>排名前會先判斷查詢意圖與實體（{@link QueryIntent}，例如「落日飛車 演唱會」→ 演出資訊、找落日飛車），
 * 排名後由 {@link IntentRanker} 調整：講本人的頁面往前、沒提到本人的往後、適合此意圖的網站加權。
 * 種子網站有命中、但前幾名都不是本人的頁面時，會自動到外部找本人的頁面一起排名（和延伸模式相同）。
 * 第一輪外部搜尋提到本人的頁面不到 {@link #ENOUGH_PAGES} 個時，去掉意圖詞再搜第二輪，合併後一起排名。
 *
 * <p>搜尋一定要有東西可看，而且不顯示「查無結果」；改列拆字結果或熱門演出時，會在 warnings 說明這些不是直接符合的結果。
 * 使用者的關鍵字在種子網站完全沒命中時，依序嘗試：
 * <ol>
 *   <li>音樂相關：用 {@link RelatedPageFinder} 到外部找「關鍵字＋音樂」的頁面（例如寶可夢 → 寶可夢動畫音樂列表），
 *       只保留同時提到使用者關鍵字與 {@link #MUSIC_KEYWORDS} 的頁面，避免出現完全不相關的結果；</li>
 *   <li>演藝相關：改找「關鍵字＋演員」，保留同時提到關鍵字與 {@link #ENTERTAINMENT_KEYWORDS}（或音樂詞）的頁面；</li>
 *   <li>拆字：把中日韓文的關鍵字拆成單字（例如「郁方」→「郁」「方」），再找一次演藝相關頁面；</li>
 *   <li>外部都找不到時，改用 {@link #FALLBACK_KEYWORDS} 在種子網站中排名，列出熱門的樂團演出資訊；</li>
 *   <li>仍沒有命中，就直接列出已爬到的來源首頁。</li>
 * </ol>
 */
public final class SearchBandCommand extends AbstractCommand<SearchResult> {

    /** 外部頁面必須至少提到其中一個，才算「與音樂相關」。 */
    static final List<Keyword> MUSIC_KEYWORDS = List.of(
            new Keyword("主題曲", 3), new Keyword("主题曲", 3), new Keyword("歌曲", 2), new Keyword("歌手", 2),
            new Keyword("配樂", 2), new Keyword("配乐", 2), new Keyword("原聲帶", 2), new Keyword("原声带", 2),
            new Keyword("音樂", 1), new Keyword("音乐", 1), new Keyword("專輯", 1), new Keyword("专辑", 1),
            new Keyword("作曲", 1), new Keyword("演唱會", 1), new Keyword("樂團", 1));

    /** 演藝相關的頁面至少要提到其中一個（或一個音樂詞）。 */
    static final List<Keyword> ENTERTAINMENT_KEYWORDS = List.of(
            new Keyword("演員", 2), new Keyword("演员", 2), new Keyword("藝人", 2), new Keyword("艺人", 2),
            new Keyword("出道", 2), new Keyword("主持人", 1), new Keyword("偶像", 1), new Keyword("電影", 1),
            new Keyword("电影", 1), new Keyword("電視劇", 1), new Keyword("电视剧", 1), new Keyword("綜藝", 1),
            new Keyword("综艺", 1), new Keyword("戲劇", 1), new Keyword("戏剧", 1), new Keyword("舞台劇", 1));

    /** 演藝層級的過濾詞：演藝詞加上音樂詞（歌手也是演藝人員）。 */
    private static final List<Keyword> ENTERTAINMENT_OR_MUSIC = concat(ENTERTAINMENT_KEYWORDS, MUSIC_KEYWORDS);

    /** 名字附近出現這些詞，就當成在講音樂人或藝人（正體與簡體）。 */
    private static final List<String> SHOWBIZ_TERMS = Stream.concat(
            ENTERTAINMENT_OR_MUSIC.stream().map(Keyword::text),
            Stream.of("演藝", "演艺", "女星", "男星", "主演", "飾演", "饰演", "影集", "連續劇", "电视", "模特兒", "單曲",
                    "单曲", "主持", "唱片")).toList();

    /** 外部也找不到時，在種子網站中改用的通用關鍵字（權重與 WeightTable 一致）。 */
    static final List<Keyword> FALLBACK_KEYWORDS = List.of(
            new Keyword("演唱會", 3), new Keyword("曲風", 2), new Keyword("成名曲", 2),
            new Keyword("樂團", 1), new Keyword("音樂祭", 1), new Keyword("售票", 1));

    /** 判斷實體用：權重表內的通用詞（演唱會、曲風…）不算實體。 */
    private static final WeightTable WEIGHTS = WeightTable.defaults();

    private final IntentRanker intentRanker = new IntentRanker(SynonymTable.defaults());
    private final String query;
    private final int k;
    private final QueryParser parser;
    private final CrawlService crawlService;
    private final WebTreeBuilder treeBuilder;
    private final RankingService rankingService;
    private final Scorer scorer;
    private final List<String> seeds;
    private final RelatedPageFinder relatedFinder;
    private final boolean extended;
    /** 判斷演唱會日期是不是近期用的「今天」。 */
    private final LocalDate today;
    /** 外部搜尋來的頁面（根頁網址）在搜尋引擎結果中的名次。 */
    private final Map<String, Integer> engineRanks = new HashMap<>();
    /** 拼字提示；null 表示不提示。 */
    private SpellingAdvisor spellingAdvisor;

    /** 台灣時間，判斷演唱會日期用。 */
    static final ZoneId TAIPEI = ZoneId.of("Asia/Taipei");

    /** 基準模式：只用指定網頁（種子）排名。 */
    public SearchBandCommand(String query, int k, QueryParser parser, CrawlService crawlService,
                             WebTreeBuilder treeBuilder, RankingService rankingService, Scorer scorer,
                             List<String> seeds, RelatedPageFinder relatedFinder) {
        this(query, k, parser, crawlService, treeBuilder, rankingService, scorer, seeds, relatedFinder, false);
    }

    /** @param extended true 時另外用這次的查詢到外部搜尋，把結果也當成候選網頁（延伸模式，需要網路） */
    public SearchBandCommand(String query, int k, QueryParser parser, CrawlService crawlService,
                             WebTreeBuilder treeBuilder, RankingService rankingService, Scorer scorer,
                             List<String> seeds, RelatedPageFinder relatedFinder, boolean extended) {
        this(query, k, parser, crawlService, treeBuilder, rankingService, scorer, seeds, relatedFinder, extended,
                LocalDate.now(TAIPEI));
    }

    /** @param today 判斷演唱會日期是不是近期用的日期（測試時固定，結果才可重現） */
    public SearchBandCommand(String query, int k, QueryParser parser, CrawlService crawlService,
                             WebTreeBuilder treeBuilder, RankingService rankingService, Scorer scorer,
                             List<String> seeds, RelatedPageFinder relatedFinder, boolean extended, LocalDate today) {
        this.today = today;
        this.extended = extended;
        this.query = query;
        this.k = k;
        this.parser = parser;
        this.crawlService = crawlService;
        this.treeBuilder = treeBuilder;
        this.rankingService = rankingService;
        this.scorer = scorer;
        this.seeds = List.copyOf(seeds);
        this.relatedFinder = relatedFinder;
    }

    /** @throws com.group18.band.query.InvalidQueryException 查詢格式錯誤（由 QueryParser 拋出） */
    @Override
    public SearchResult execute() {
        // 1. 解析查詢；格式錯誤直接往外拋，由 ApiExceptionHandler 轉成 400
        ParsedQuery typed = parser.parse(query);

        // 2–3. 同時取得所有種子的爬取結果（已快取；來不及爬完的先用已讀到的部分），
        //      每次查詢都新建 WebTree，不共用可變狀態
        List<WebTree> trees = new ArrayList<>();
        int failedPages = 0;
        for (CrawlResult crawled : crawlService.getOrCrawlAll(seeds)) {
            failedPages += crawled.failedUrls().size();
            WebTree tree = treeBuilder.build(crawled);
            if (tree != null) {
                trees.add(tree);
            }
        }

        // 2b. 拼錯字：唸起來差不多的（例如「搞舞人」→ 告五人）直接改用正確的查詢搜尋並說明，其餘只提示
        SpellingAdvisor.Advice spelling = adviseSpelling();
        boolean corrected = spelling != null && spelling.confident() && !isQuoted(query)
                && !mentionedInSeeds(trees, spelling.originals());
        ParsedQuery parsed = corrected ? parser.parse(spelling.query()) : typed;
        List<Keyword> keywords = parsed.keywords();

        // 3a. 判斷意圖（演唱會／歌曲／曲風）與實體（樂團名等真正要找的對象）
        QueryIntent intent = QueryIntent.analyze(keywords, WEIGHTS);
        // 已知的演員、主持人（例如「郁方」）直接找演藝頁面，用音樂去找會找到別人的演唱會
        boolean entertainer = isKnownEntertainer(intent);
        Topic topic = entertainer ? Topic.ENTERTAINMENT : topicOf(intent.intent());

        // 3b. 延伸模式：用這次的查詢到外部搜尋，把找到的頁面也當成種子，和指定網頁一起排名
        List<String> extraSources = new ArrayList<>();
        if (extended) {
            extraSources.addAll(addSearchedSeeds(intent, keywords, topic, trees));
        }

        // 4. 後序計分（含標題加分）、子頁分數打折加回母頁。這裡只計分，
        //    名次要等依意圖調整後才確定，到 4c 再用 RankHeap 取前 K 名
        PageScorer pageScorer = (title, text) -> scorer.score(title, text, keywords);
        List<RankedPage> candidates = rankingService.score(trees, pageScorer);
        Map<String, PageSignals> signals = pageSignals(trees, intent);

        // 4b. 種子網站有命中，但前幾名都不是「本人」（例如茄子蛋只在大港開唱頁被提到一次）：自動到外部找本人的頁面
        //     （看的是使用者會看到的前幾名，也就是依意圖調整後的名次）
        if (!extended && !candidates.isEmpty() && !intentRanker.coversEntity(
                intentRanker.rerank(candidates, intent, IntentRanker.COVERAGE_TOP_N, signals), intent, signals)) {
            List<String> added = addSearchedSeeds(intent, keywords, topic, trees);
            if (!added.isEmpty()) {
                extraSources.addAll(added);
                candidates = rankingService.score(trees, pageScorer);
                signals = pageSignals(trees, intent);
            }
        }

        // 4c. 依意圖與實體調整分數：講本人的頁面往前、沒提到本人的往後、適合此意圖的網站加權、
        //     搜尋引擎排越前面越可信、找演唱會時近期場次優先，再以容量 K 的 RankHeap 取前 K 名
        List<RankedPage> ranked = intentRanker.rerank(candidates, intent, k, signals);

        String notice = null;

        // 5. 種子網站沒命中：依序到外部找音樂相關（依意圖）→ 演藝相關 → 拆字後的演藝相關頁面
        if (ranked.isEmpty() && !keywords.isEmpty() && !entertainer) {
            List<WebTree> found = findRelated(keywords, topic);
            ranked = relatedPages(found, keywords, MUSIC_KEYWORDS, 1, null);
            // 名單裡沒有的名字，音樂頁面又很少：可能是演員、主持人（例如「郁方」），演藝頁面也找來一起排
            if (!ranked.isEmpty() && ranked.size() < ENOUGH_PAGES && mayBeSomeoneElse(intent)) {
                List<WebTree> both = new ArrayList<>(found);
                both.addAll(findRelated(keywords, Topic.ENTERTAINMENT));
                ranked = relatedPages(both, keywords, ENTERTAINMENT_OR_MUSIC, 1, intent);
            }
        }
        if (ranked.isEmpty() && !keywords.isEmpty()) {
            ranked = relatedPages(findRelated(keywords, Topic.ENTERTAINMENT), keywords, ENTERTAINMENT_OR_MUSIC, 1,
                    mayBeSomeoneElse(intent) ? intent : null);
        }
        if (ranked.isEmpty()) {
            List<Keyword> characters = splitCharacters(keywords);
            if (!characters.isEmpty()) {
                // 單字很容易在無關頁面中出現，至少要提到一半的字（「郁方」1 個、「木柵動物園」3 個）
                int minHits = (characters.size() + 1) / 2;
                ranked = relatedPages(findRelated(characters, Topic.ENTERTAINMENT), characters, ENTERTAINMENT_OR_MUSIC,
                        minHits, null);
                if (!ranked.isEmpty()) {
                    notice = "找不到完全符合「" + shorten(parsed.raw()) + "」的內容，以下只有部分文字相符";
                }
            }
        }

        // 6. 仍沒有結果：在種子網站中列出熱門樂團演出資訊，再不行就直接列出來源首頁
        if (ranked.isEmpty() && !trees.isEmpty()) {
            ranked = rankingService.rank(trees, (title, text) -> scorer.score(text, FALLBACK_KEYWORDS), k);
            if (ranked.isEmpty()) {
                ranked = listRoots(trees, k);
            }
            notice = keywords.isEmpty() ? "沒有可以搜尋的關鍵字，以下是推薦的音樂資訊"
                    : "找不到和「" + shorten(parsed.raw()) + "」相關的內容，以下是推薦的音樂資訊";
        }

        // 7. 組成回應
        List<String> warnings = new ArrayList<>();
        if (corrected) {
            warnings.add("已用「" + shorten(spelling.query()) + "」搜尋；如果要找的就是「" + shorten(typed.raw())
                    + "」，請在前後加上雙引號");
        }
        if (notice != null) {
            warnings.add(notice);
        }
        if (failedPages > 0) {
            warnings.add("有 " + failedPages + " 個網頁無法讀取，結果可能不完整");
        }
        // 8. 樂團名疑似拼錯時附上建議的查詢；只提示，這次的結果仍照使用者原本的查詢
        String suggestedQuery = spelling == null || corrected ? null : spelling.query();
        return new SearchResult(typed.raw(), keywords, ranked, warnings, List.copyOf(extraSources), suggestedQuery);
    }

    /** 提示訊息中的查詢最多顯示 {@value #MAX_SHOWN_QUERY} 個字，避免超長輸入佔滿畫面。 */
    static String shorten(String text) {
        String shown = text.strip();
        if (shown.codePointCount(0, shown.length()) <= MAX_SHOWN_QUERY) {
            return shown;
        }
        return shown.substring(0, shown.offsetByCodePoints(0, MAX_SHOWN_QUERY)) + "…";
    }

    private static final int MAX_SHOWN_QUERY = 30;

    /** 拼字建議；沒有設定、不需要修正或失敗時為 null（失敗不影響搜尋結果）。 */
    private SpellingAdvisor.Advice adviseSpelling() {
        if (spellingAdvisor == null) {
            return null;
        }
        try {
            return spellingAdvisor.advise(query).orElse(null);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** 使用者加了雙引號，表示就是要找這些字。 */
    private static boolean isQuoted(String text) {
        return text.chars().anyMatch(c -> c == '"' || c == '“' || c == '”' || c == '＂');
    }

    /** 原本的字真的出現在指定網頁裡：可能是另一個樂團或歌名，不自動改。 */
    private static boolean mentionedInSeeds(List<WebTree> trees, List<String> originals) {
        List<String> terms = originals.stream().map(TextNormalizer::normalize).toList();
        boolean[] mentioned = {false};
        for (WebTree tree : trees) {
            tree.postOrderTraverse(node -> {
                if (!mentioned[0]) {
                    String text = TextNormalizer.normalize(node.getTitle() + " " + node.getBodyText());
                    mentioned[0] = terms.stream().anyMatch(text::contains);
                }
            });
        }
        return mentioned[0];
    }

    /**
     * 修正拼錯的樂團名：有把握時直接改用正確的查詢，否則提示「你是不是要找：…」。沒有設定時不處理。
     *
     * @return 這個指令本身，方便串接
     */
    public SearchBandCommand withSpellingAdvisor(SpellingAdvisor advisor) {
        this.spellingAdvisor = advisor;
        return this;
    }

    /**
     * 每棵樹（以根頁網址為鍵）的排名訊號：外部搜尋引擎的名次，找演唱會時根頁本身的日期狀態，
     * 以及根頁本身的命中次數（要在計分之後呼叫）。
     * 只看根頁：子頁多半是導覽列連到的其他文章，日期和這一頁的活動無關。
     */
    Map<String, PageSignals> pageSignals(List<WebTree> trees, QueryIntent intent) {
        Map<String, PageSignals> signals = new HashMap<>();
        // 名單裡沒有的名字可能是同名的其他人，要看名字附近有沒有音樂、演藝的詞
        boolean checkShowbiz = mayBeSomeoneElse(intent);
        for (WebTree tree : trees) {
            if (tree.root() == null) {
                continue;
            }
            String url = tree.root().getUrl();
            Integer engineRank = engineRanks.get(url);
            EventDates.Freshness freshness = intent.intent() == SearchIntent.LIVE
                    ? EventDates.assess(tree.root().getTitle() + "\n" + tree.root().getBodyText(), today)
                    : EventDates.Freshness.NONE;
            Integer showbizTerms = checkShowbiz
                    ? intentRanker.termsNear(tree.root().getTitle() + "\n" + tree.root().getBodyText(),
                            intent.entities(), SHOWBIZ_TERMS)
                    : null;
            signals.put(url, new PageSignals(engineRank, freshness, tree.root().getOwnHits(), showbizTerms));
        }
        return signals;
    }

    /** 查詢意圖對應的外部搜尋主題。 */
    static Topic topicOf(SearchIntent intent) {
        return switch (intent) {
            case LIVE -> Topic.LIVE;
            case SONG -> Topic.SONG;
            case STYLE -> Topic.STYLE;
            case GENERAL -> Topic.MUSIC;
        };
    }

    /**
     * 計畫書第 3 頁：「或以 Google 搜尋回來的連結作為候選網頁」。用 {@link RelatedPageFinder}
     * （Tavily 或維基百科）搜尋「實體＋意圖詞」（例如「茄子蛋」＋「演唱會 售票 演出」），
     * 把和指定網頁不重複、而且有提到全部實體的結果加入 trees，回傳加入的網址。
     * 外部服務失敗時不加任何頁面，搜尋照常只用指定網頁。
     *
     * <p>兩輪搜尋：第一輪提到本人的頁面不夠時，改用「實體＋音樂」再搜一次，兩輪合併去重。
     * 第一輪已經是用音樂找、又不是已知的樂團或歌手時（例如演員「郁方」），第二輪改用「實體＋演藝」。
     * 已知的演藝人員第一輪就是用演藝找，不搜第二輪。
     * 不從網頁挑新詞來搜：音樂網頁裡最常一起出現的是別的樂團名，會把搜尋帶離使用者要找的對象。
     * 每次最多多呼叫 1 次外部搜尋；第一輪完全沒找到、而種子網站也可能沒命中時（延伸模式）不搜第二輪，
     * 因為後面還有音樂、演藝、拆字三層備援。
     */
    private List<String> addSearchedSeeds(QueryIntent intent, List<Keyword> keywords, Topic topic,
                                          List<WebTree> trees) {
        if (keywords.isEmpty()) {
            return List.of();
        }
        List<WebTree> found;
        try {
            found = relatedFinder.find(intent.searchTerms(keywords), topic);
        } catch (RuntimeException e) {
            return List.of();
        }
        recordEngineRanks(found, 0);
        int firstRoundSize = found.size();
        found = mentioningEntities(found, intent);
        Topic secondTopic = topic == Topic.MUSIC ? Topic.ENTERTAINMENT : Topic.MUSIC;
        if (intent.hasEntities() && found.size() < ENOUGH_PAGES && (!found.isEmpty() || !extended)
                && !isKnownEntertainer(intent) && (secondTopic == Topic.MUSIC || !isKnownArtist(intent))) {
            List<WebTree> second;
            try {
                second = relatedFinder.find(intent.searchTerms(keywords), secondTopic);
            } catch (RuntimeException e) {
                // 第二輪失敗：保留第一輪的結果
                second = List.of();
            }
            // 第二輪的名次接在第一輪後面，第二輪的第 1 名不會和第一輪的第 1 名一樣可信
            // （改找演藝時例外：第一輪的方向就不對，名次沒有比較可信）
            recordEngineRanks(second, secondTopic == Topic.ENTERTAINMENT ? 0 : firstRoundSize);
            found = new ArrayList<>(found);
            found.addAll(mentioningEntities(second, intent));
        }
        if (found.isEmpty()) {
            return List.of();
        }

        Set<String> known = new HashSet<>();
        Set<String> knownTitles = new HashSet<>();
        for (String seed : seeds) {
            known.add(urlKey(seed));
        }
        for (WebTree tree : trees) {
            known.add(urlKey(tree.root().getUrl()));
            knownTitles.add(titleKey(tree.root().getTitle()));
        }
        List<String> added = new ArrayList<>();
        for (WebTree tree : found) {
            String url = tree.root().getUrl();
            String title = titleKey(tree.root().getTitle());
            // 網址不同、標題相同多半是同一頁（例如歌曲條目轉址到樂團條目），只留搜尋引擎排較前面的那筆
            if (!title.isEmpty() && knownTitles.contains(title)) {
                continue;
            }
            if (known.add(urlKey(url))) {
                trees.add(tree);
                added.add(url);
                knownTitles.add(title);
            }
        }
        return List.copyOf(added);
    }

    /** 要找的全部都是名單裡的樂團或歌手。 */
    private static boolean isKnownArtist(QueryIntent intent) {
        return intent.entities().stream().allMatch(entity -> SpellingCorrector.defaults().isKnown(entity.text()));
    }

    /** 只輸入名字，而且全部都是名單裡的演員、主持人等演藝人員。 */
    private static boolean isKnownEntertainer(QueryIntent intent) {
        return intent.intent() == SearchIntent.GENERAL && intent.hasEntities()
                && intent.entities().stream().allMatch(entity -> KnownEntertainers.isKnown(entity.text()));
    }

    /** 只輸入名字、而且樂團與歌手名單裡沒有：可能是演員等其他藝人，也可能是同名的無關人物。 */
    private static boolean mayBeSomeoneElse(QueryIntent intent) {
        return intent.intent() == SearchIntent.GENERAL && intent.hasEntities() && !isKnownArtist(intent);
    }

    /** 第一輪外部搜尋至少要有這麼多個提到本人的頁面，才不搜第二輪。 */
    static final int ENOUGH_PAGES = 3;

    /** 回傳順序就是搜尋引擎的排名（過濾前的名次），從 offset + 1 開始編號；同一頁保留先出現的名次。 */
    private void recordEngineRanks(List<WebTree> found, int offset) {
        for (int i = 0; i < found.size(); i++) {
            engineRanks.putIfAbsent(found.get(i).root().getUrl(), offset + i + 1);
        }
    }

    /** 外部搜尋常夾帶只和意圖詞有關的頁面（例如別的樂團的演唱會），只留下提到本人的。 */
    private List<WebTree> mentioningEntities(List<WebTree> found, QueryIntent intent) {
        return found.stream()
                .filter(tree -> intentRanker.textMentionsAll(tree.root().getTitle(), tree.root().getBodyText(),
                        intent.entities()))
                .toList();
    }

    /**
     * 比對重複用的標題：去掉前後空白、不分大小寫；沒有標題時為空字串。
     * 中文維基百科的後綴依網址變體有繁簡兩種寫法（維基百科，自由的百科全書／维基百科，自由的百科全书），視為相同；
     * 後綴不直接拿掉，別的網站標題剛好也是「茄子蛋」時才不會被當成同一頁。
     */
    private static String titleKey(String title) {
        return title == null ? ""
                : WIKIPEDIA_TITLE.matcher(title.strip().toLowerCase(Locale.ROOT)).replaceFirst(" - 維基百科");
    }

    private static final Pattern WIKIPEDIA_TITLE =
            Pattern.compile("\\s*[-–—]\\s*(?:維基百科|维基百科)(?:[，,]\\s*自由的百科全[書书])?$");

    /** 到外部找「關鍵字＋主題詞」的頁面；失敗時當成沒找到。 */
    private List<WebTree> findRelated(List<Keyword> keywords, Topic topic) {
        try {
            List<WebTree> found = relatedFinder.find(keywords.stream().map(Keyword::text).toList(), topic);
            recordEngineRanks(found, 0);
            return found;
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    /**
     * 把外部找到的頁面以使用者關鍵字加上主題關鍵字計分，
     * 只保留同時命中至少 minQueryHits 個使用者關鍵字與一個主題關鍵字的頁面，最多 k 筆。
     *
     * @param rerankBy 不為 null 時再依本人、演藝相關程度調整名次
     */
    private List<RankedPage> relatedPages(List<WebTree> related, List<Keyword> keywords, List<Keyword> topicKeywords,
                                          int minQueryHits, QueryIntent rerankBy) {
        if (related.isEmpty()) {
            return List.of();
        }

        Set<String> userTerms = new HashSet<>();
        for (Keyword keyword : keywords) {
            userTerms.add(keyword.text());
        }
        List<Keyword> topicOnly = new ArrayList<>();
        Set<String> topicTerms = new HashSet<>();
        for (Keyword keyword : topicKeywords) {
            if (!userTerms.contains(keyword.text())) {
                topicOnly.add(keyword);
                topicTerms.add(keyword.text());
            }
        }

        boolean person = rerankBy != null && isKnownEntertainer(rerankBy);
        List<RankedPage> scored = rankingService.rank(related, (title, text) -> relatedScore(text, keywords, topicOnly, person),
                related.size());
        if (rerankBy != null) {
            scored = intentRanker.rerank(scored, rerankBy, related.size(), pageSignals(related, rerankBy));
        }
        List<RankedPage> relevant = new ArrayList<>();
        Set<String> seenUrls = new HashSet<>();
        Set<String> seenTitles = new HashSet<>();
        for (RankedPage page : scored) {
            if (relevant.size() >= k) {
                break;
            }
            Set<String> hit = page.hits().keySet();
            // 命中次數只算正文，關鍵字只出現在標題也算有提到
            boolean mentionsQuery = keywords.stream()
                    .filter(keyword -> hit.contains(keyword.text())
                            || intentRanker.textMentionsAll(page.title(), null, List.of(keyword)))
                    .count() >= minQueryHits;
            boolean mentionsTopic = hit.stream().anyMatch(topicTerms::contains);
            // 同一頁的不同網址（例如鏡像站）標題相同，只留分數最高的那一筆
            if (mentionsQuery && mentionsTopic && isFirstOccurrence(page, seenUrls, seenTitles)) {
                relevant.add(new RankedPage(relevant.size() + 1, page.url(), page.title(), page.totalScore(),
                        page.ownScore(), page.hits(), page.topChildren(), page.baseScore()));
            }
        }
        return List.copyOf(relevant);
    }

    /**
     * 外部頁面的分數 = min(使用者關鍵字分數, {@link #QUERY_SCORE_CAP}) + 主題關鍵字分數。
     * 使用者關鍵字分數設上限，排序主要看音樂（或演藝）內容多寡；
     * 否則像「寶可夢遊戲機制」這種大量提到寶可夢、卻很少談音樂的頁面會排在「寶可夢動畫音樂列表」前面。
     *
     * @param person 找的是名單裡的演藝人員：主題分數不超過關鍵字分數，別人的演唱會頁只提到一次名字時，不會因為音樂詞多而排在前面
     */
    private ScoreDetail relatedScore(String text, List<Keyword> userKeywords, List<Keyword> topicKeywords,
                                     boolean person) {
        ScoreDetail query = scorer.score(text, userKeywords);
        ScoreDetail topic = scorer.score(text, topicKeywords);
        Map<String, Integer> hits = new LinkedHashMap<>(query.hits());
        hits.putAll(topic.hits());
        double queryScore = Math.min(query.score(), QUERY_SCORE_CAP);
        return new ScoreDetail(queryScore + (person ? Math.min(topic.score(), queryScore) : topic.score()), hits);
    }

    /**
     * 網址（見 {@link #urlKey}）或標題（見 {@link #titleKey}）已經出現過就算重複；
     * 結果已依分數排序，所以留下的是分數最高的那筆。沒有標題的頁面只比對網址。
     */
    private static boolean isFirstOccurrence(RankedPage page, Set<String> seenUrls, Set<String> seenTitles) {
        String url = urlKey(page.url());
        String title = titleKey(page.title());
        if (seenUrls.contains(url) || (!title.isEmpty() && seenTitles.contains(title))) {
            return false;
        }
        seenUrls.add(url);
        if (!title.isEmpty()) {
            seenTitles.add(title);
        }
        return true;
    }

    /** 比對重複用的網址，見 {@link UrlNormalizer#samePageKey}。 */
    static String urlKey(String url) {
        return UrlNormalizer.samePageKey(url);
    }

    /**
     * 把兩個字以上的關鍵字拆成單一的中日韓文字，例如「郁方」→「郁」「方」，權重沿用原關鍵字；
     * 英文等其他文字不拆（拆成字母沒有意義）。沒有可拆的關鍵字時回傳空清單。
     */
    static List<Keyword> splitCharacters(List<Keyword> keywords) {
        Set<String> original = new HashSet<>();
        for (Keyword keyword : keywords) {
            original.add(keyword.text());
        }
        Map<String, Keyword> characters = new LinkedHashMap<>();
        for (Keyword keyword : keywords) {
            String text = keyword.text();
            if (text.codePointCount(0, text.length()) < 2) {
                continue;
            }
            text.codePoints().filter(SearchBandCommand::isCjk).forEach(cp -> {
                String ch = Character.toString(cp);
                if (!original.contains(ch)) {
                    characters.putIfAbsent(ch, new Keyword(ch, keyword.weight()));
                }
            });
        }
        return List.copyOf(characters.values());
    }

    private static boolean isCjk(int codePoint) {
        Character.UnicodeScript script = Character.UnicodeScript.of(codePoint);
        return script == Character.UnicodeScript.HAN || script == Character.UnicodeScript.HIRAGANA
                || script == Character.UnicodeScript.KATAKANA || script == Character.UnicodeScript.HANGUL;
    }

    private static List<Keyword> concat(List<Keyword> first, List<Keyword> second) {
        List<Keyword> all = new ArrayList<>(first);
        all.addAll(second);
        return List.copyOf(all);
    }

    /** 外部頁面中，使用者關鍵字最多貢獻多少分。 */
    static final double QUERY_SCORE_CAP = 10;

    /** 不計分，直接依種子順序列出各來源的首頁（最多 k 筆）。 */
    private static List<RankedPage> listRoots(List<WebTree> trees, int k) {
        List<RankedPage> pages = new ArrayList<>();
        for (WebTree tree : trees) {
            if (pages.size() >= k) {
                break;
            }
            WebNode root = tree.root();
            if (root != null) {
                pages.add(new RankedPage(pages.size() + 1, root.getUrl(), root.getTitle(), 0, 0, Map.of(), List.of()));
            }
        }
        return List.copyOf(pages);
    }
}
