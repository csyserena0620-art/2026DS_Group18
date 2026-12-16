package com.group18.band.eval;

import com.group18.band.crawler.CrawlConfig;
import com.group18.band.crawler.Crawler;
import com.group18.band.crawler.FixtureFetcher;
import com.group18.band.crawler.HTMLHandler;
import com.group18.band.crawler.UrlNormalizer;
import com.group18.band.model.CrawlResult;
import com.group18.band.model.Keyword;
import com.group18.band.model.RankedPage;
import com.group18.band.query.EventDates;
import com.group18.band.query.IntentRanker;
import com.group18.band.query.PageSignals;
import com.group18.band.query.QueryIntent;
import com.group18.band.query.SearchIntent;
import com.group18.band.query.QueryParser;
import com.group18.band.query.Scorer;
import com.group18.band.query.ScoringRules;
import com.group18.band.query.SynonymTable;
import com.group18.band.query.WeightTable;
import com.group18.band.rank.RankingService;
import com.group18.band.rank.WebTree;
import com.group18.band.rank.WebTreeBuilder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 排名品質衡量（計畫書第 18 頁：比較不同權重組合下的 Top-K 排名）。負責人：C
 *
 * <p>用 15 個指定網頁的快照（離線、可重現）跑 {@code eval/ranking-queries.tsv} 的每個查詢，
 * 從「計畫書基準」開始一次加一項優化，記錄正解排第幾名，算出前 1 名命中率、前 3 名命中率與 MRR。
 * 報告寫到 {@code target/ranking-evaluation.md}，也會印在主控台。
 *
 * <p>單獨執行：{@code .\mvnw.cmd test -Dtest=RankingEvaluationTest}
 *
 * <p>注意：快照只有 15 個種子首頁。維基百科種子之間互相連結（例如大港開唱頁連到落日飛車頁），
 * 所以同站的種子頁會被當成子頁爬進來；其他網站的子頁沒有快照，量不到一般子頁打折的效果。
 */
class RankingEvaluationTest {

    private static final int TOP_K = 10;
    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** 從計畫書基準開始，每一步多加一項優化；最後一步即目前預設的優化版。 */
    static final List<ScoringRules> STEPS = List.of(
            ScoringRules.PROPOSAL,
            ScoringRules.PROPOSAL.withSynonyms(true).withName("+同義詞"),
            ScoringRules.PROPOSAL.withSynonyms(true).withWholeEnglishWords(true).withName("+英文完整單字"),
            ScoringRules.PROPOSAL.withSynonyms(true).withWholeEnglishWords(true).withDefaultWeight(3)
                    .withName("+其餘詞權重 3"),
            ScoringRules.PROPOSAL.withSynonyms(true).withWholeEnglishWords(true).withDefaultWeight(3)
                    .withMaxCountedHits(5).withName("+每詞最多 5 次"),
            ScoringRules.PROPOSAL.withSynonyms(true).withWholeEnglishWords(true).withDefaultWeight(3)
                    .withMaxCountedHits(5).withChildWeight(1.0, true).withName("+種子子頁不加回"),
            ScoringRules.PROPOSAL.withSynonyms(true).withWholeEnglishWords(true).withDefaultWeight(3)
                    .withMaxCountedHits(5).withChildWeight(0.5, true).withName("+子頁乘 0.5"),
            ScoringRules.PROPOSAL.withSynonyms(true).withWholeEnglishWords(true).withDefaultWeight(3)
                    .withMaxCountedHits(5).withChildWeight(0.5, true).withCappedChildren(true)
                    .withName("+子頁加分上限"),
            ScoringRules.OPTIMIZED.withName("+標題加分（優化版）"),
            ScoringRules.OPTIMIZED.withName(IntentStep.NAME));

    /**
     * 最後一欄：優化版再加上 IntentRanker（依意圖與實體調整名次，與 SearchBandCommand 相同）。
     * 快照沒有外部搜尋，所以只量得到「本人判斷、網站加權、近期場次」；近期場次以快照擷取日當作今天。
     */
    static final class IntentStep {
        static final String NAME = "+意圖與本人判斷";
        static final IntentRanker RANKER = new IntentRanker(SynonymTable.defaults());
        static final LocalDate SNAPSHOT_DATE = LocalDate.of(2026, 12, 9);
    }

    /** 每棵樹根頁本身的命中次數，以及找演唱會時的日期狀態（與 SearchBandCommand 相同）。 */
    static Map<String, PageSignals> freshnessSignals(List<WebTree> trees, QueryIntent intent) {
        Map<String, PageSignals> signals = new LinkedHashMap<>();
        for (WebTree tree : trees) {
            String text = tree.root().getTitle() + "\n" + tree.root().getBodyText();
            EventDates.Freshness freshness = intent.intent() == SearchIntent.LIVE
                    ? EventDates.assess(text, IntentStep.SNAPSHOT_DATE) : EventDates.Freshness.NONE;
            signals.put(tree.root().getUrl(), new PageSignals(null, freshness, tree.root().getOwnHits()));
        }
        return signals;
    }

    private static Map<String, String> fileToUrl;
    private static List<CrawlResult> crawled;
    private static List<EvalQuery> queries;

    record EvalQuery(String query, Set<String> expectedUrls, String note) {
        boolean answerable() {
            return !expectedUrls.isEmpty();
        }
    }

    /**
     * 一個查詢在一組規則下的結果：正解名次（0 表示前 K 名內沒有）與第 1 名的標題；
     * autoSearch 只有意圖欄才有值：前幾名不是本人，搜尋時會自動到外部找。
     */
    record Outcome(int rank, String top, boolean autoSearch) {
    }

    @BeforeAll
    static void crawlFixtures() throws IOException {
        Map<String, String> index;
        try (InputStream in = RankingEvaluationTest.class.getResourceAsStream("/fixtures/index.json")) {
            index = JSON.readValue(in, new TypeReference<LinkedHashMap<String, String>>() {});
        }
        fileToUrl = new LinkedHashMap<>();
        index.forEach((url, file) -> fileToUrl.put(file.replaceFirst("\\.html$", ""), url));

        Crawler crawler = new Crawler(new HTMLHandler(new FixtureFetcher("fixtures")), new CrawlConfig(1, 15, 0, true));
        crawled = new ArrayList<>();
        for (String seed : index.keySet()) {
            crawled.add(crawler.crawl(seed));
        }
        queries = loadQueries();
    }

    private static List<EvalQuery> loadQueries() throws IOException {
        List<EvalQuery> list = new ArrayList<>();
        try (InputStream in = RankingEvaluationTest.class.getResourceAsStream("/eval/ranking-queries.tsv");
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                String[] cols = line.split("\t", -1);
                Set<String> expected = new HashSet<>();
                if (!cols[1].trim().equals("-")) {
                    for (String file : cols[1].trim().split("\\s+")) {
                        String url = fileToUrl.get(file);
                        if (url == null) {
                            throw new IllegalStateException("查詢集中的快照不存在：" + file);
                        }
                        expected.add(key(url));
                    }
                }
                list.add(new EvalQuery(cols[0].trim(), expected, cols.length > 2 ? cols[2].trim() : ""));
            }
        }
        return list;
    }

    @Test
    void comparesRankingQualityFromTheProposalBaselineToTheOptimizedRules() throws IOException {
        Map<ScoringRules, List<Outcome>> results = new LinkedHashMap<>();
        for (ScoringRules rules : STEPS) {
            List<Outcome> outcomes = new ArrayList<>();
            for (EvalQuery query : queries) {
                outcomes.add(evaluate(rules, query));
            }
            results.put(rules, outcomes);
        }

        String report = report(results);
        Path out = Path.of("target", "ranking-evaluation.md");
        Files.createDirectories(out.getParent());
        Files.writeString(out, report, StandardCharsets.UTF_8);
        System.out.println(report);

        // 品質門檻：優化版在「有正解」的查詢上，前 3 名命中數不能比計畫書基準少
        int baseline = hitsAt(results.get(ScoringRules.PROPOSAL), 3);
        int optimized = hitsAt(results.get(STEPS.get(STEPS.size() - 1)), 3);
        assertThat(optimized).isGreaterThanOrEqualTo(baseline);
    }

    static Outcome evaluate(ScoringRules rules, EvalQuery query) {
        QueryParser parser = rules.queryParser();
        Scorer scorer = rules.scorer();
        RankingService ranking = new RankingService(rules.childWeight(), rules.skipSeedChildren(),
                rules.capChildren());
        WebTreeBuilder builder = new WebTreeBuilder();

        List<WebTree> trees = new ArrayList<>();
        for (CrawlResult result : crawled) {
            WebTree tree = builder.build(result);
            if (tree != null) {
                trees.add(tree);
            }
        }
        List<Keyword> keywords = parser.parse(query.query()).keywords();
        List<RankedPage> ranked;
        boolean autoSearch = false;
        if (IntentStep.NAME.equals(rules.name())) {
            List<RankedPage> all = ranking.rank(trees, (title, body) -> scorer.score(title, body, keywords),
                    Math.max(TOP_K, trees.size()));
            QueryIntent intent = QueryIntent.analyze(keywords, WeightTable.defaults());
            autoSearch = !IntentStep.RANKER.coversEntity(all, intent, freshnessSignals(trees, intent));
            ranked = IntentStep.RANKER.rerank(all, intent, TOP_K, freshnessSignals(trees, intent));
        } else {
            ranked = ranking.rank(trees, (title, body) -> scorer.score(title, body, keywords), TOP_K);
        }

        int rank = 0;
        for (RankedPage page : ranked) {
            if (query.expectedUrls().contains(key(page.url()))) {
                rank = page.rank();
                break;
            }
        }
        String top = ranked.isEmpty() ? "（無結果）" : shortTitle(ranked.get(0).title());
        return new Outcome(rank, top, autoSearch);
    }

    private String report(Map<ScoringRules, List<Outcome>> results) {
        List<ScoringRules> steps = new ArrayList<>(results.keySet());
        StringBuilder md = new StringBuilder();
        md.append("# 排名品質衡量\n\n");
        md.append("資料：15 個指定網頁的快照（離線、可重現）。查詢集：`src/test/resources/eval/ranking-queries.tsv`。\n");
        md.append("表格中的數字是正解排第幾名，`—` 表示不在前 ").append(TOP_K).append(" 名。");
        md.append("每一欄都在前一欄的基礎上多加一項優化。\n\n");

        md.append("## 摘要（只算指定網頁中有正解的 ").append(answerableCount()).append(" 個查詢）\n\n");
        md.append("| 指標 |");
        steps.forEach(s -> md.append(' ').append(s.name()).append(" |"));
        md.append("\n|---|");
        steps.forEach(s -> md.append("---|"));
        md.append('\n');
        appendMetric(md, "第 1 名就是正解", steps, results, o -> hitsAt(o, 1) + " / " + answerableCount());
        appendMetric(md, "正解在前 3 名", steps, results, o -> hitsAt(o, 3) + " / " + answerableCount());
        appendMetric(md, "MRR（越接近 1 越好）", steps, results, o -> String.format(Locale.ROOT, "%.2f", mrr(o)));

        md.append("\n## 每個查詢的正解名次\n\n| 查詢 |");
        steps.forEach(s -> md.append(' ').append(s.name()).append(" |"));
        md.append(" 計畫書基準的第 1 名 | 說明 |\n|---|");
        steps.forEach(s -> md.append("---|"));
        md.append("---|---|\n");
        for (int i = 0; i < queries.size(); i++) {
            EvalQuery query = queries.get(i);
            if (!query.answerable()) {
                continue;
            }
            md.append("| `").append(query.query()).append("` |");
            for (ScoringRules step : steps) {
                int rank = results.get(step).get(i).rank();
                md.append(' ').append(rank == 0 ? "—" : String.valueOf(rank)).append(" |");
            }
            md.append(' ').append(results.get(steps.get(0)).get(i).top()).append(" |");
            md.append(' ').append(query.note()).append(" |\n");
        }

        md.append("\n## 指定網頁中沒有專頁的查詢（優化版的第 1 名）\n\n");
        md.append("這些樂團在 15 個指定網頁裡沒有專頁，排名規則怎麼調都找不到；需要延伸搜尋（mode=extended）。\n\n");
        md.append("| 查詢 | 第 1 名 | 說明 |\n|---|---|---|\n");
        List<Outcome> last = results.get(steps.get(steps.size() - 1));
        for (int i = 0; i < queries.size(); i++) {
            EvalQuery query = queries.get(i);
            if (!query.answerable()) {
                md.append("| `").append(query.query()).append("` | ").append(last.get(i).top()).append(" | ")
                        .append(query.note()).append(" |\n");
            }
        }
        md.append("\n## 本人判斷：會不會自動到外部找本人的頁面（").append(IntentStep.NAME).append("）\n\n");
        md.append("有專頁的查詢應該「不會」（種子裡已經有本人），沒有專頁的應該「會」。\n\n");
        md.append("| 查詢 | 有專頁 | 自動外部搜尋 | 判斷正確 |\n|---|---|---|---|\n");
        int correct = 0;
        for (int i = 0; i < queries.size(); i++) {
            EvalQuery query = queries.get(i);
            boolean auto = last.get(i).autoSearch();
            boolean right = auto != query.answerable();
            correct += right ? 1 : 0;
            md.append("| `").append(query.query()).append("` | ").append(query.answerable() ? "有" : "沒有")
                    .append(" | ").append(auto ? "會" : "不會").append(" | ").append(right ? "✓" : "✗").append(" |\n");
        }
        md.append("\n判斷正確：").append(correct).append(" / ").append(queries.size()).append('\n');

        md.append("\n快照只有 15 個種子首頁。維基百科種子之間互相連結（例如大港開唱頁連到落日飛車頁），")
                .append("所以同站的種子頁會被當成子頁爬進來，「種子子頁不加回」量的就是這個；")
                .append("其他網站的子頁沒有快照，一般子頁打折的效果要用 hybrid／live 模式才看得到。\n");
        return md.toString();
    }

    private interface Metric {
        String of(List<Outcome> outcomes);
    }

    private static void appendMetric(StringBuilder md, String label, List<ScoringRules> steps,
                                     Map<ScoringRules, List<Outcome>> results, Metric metric) {
        md.append("| ").append(label).append(" |");
        for (ScoringRules step : steps) {
            md.append(' ').append(metric.of(results.get(step))).append(" |");
        }
        md.append('\n');
    }

    private static long answerableCount() {
        return queries.stream().filter(EvalQuery::answerable).count();
    }

    static int hitsAt(List<Outcome> outcomes, int n) {
        int hits = 0;
        for (int i = 0; i < queries.size(); i++) {
            int rank = outcomes.get(i).rank();
            if (queries.get(i).answerable() && rank > 0 && rank <= n) {
                hits++;
            }
        }
        return hits;
    }

    static double mrr(List<Outcome> outcomes) {
        double sum = 0;
        for (int i = 0; i < queries.size(); i++) {
            int rank = outcomes.get(i).rank();
            if (queries.get(i).answerable() && rank > 0) {
                sum += 1.0 / rank;
            }
        }
        return sum / answerableCount();
    }

    private static String key(String url) {
        String normalized = UrlNormalizer.normalize(url);
        return normalized == null ? url : normalized;
    }

    private static String shortTitle(String title) {
        if (title == null || title.isBlank()) {
            return "（無標題）";
        }
        String t = title.replace("|", "／").strip();
        return t.length() > 24 ? t.substring(0, 24) + "…" : t;
    }
}
