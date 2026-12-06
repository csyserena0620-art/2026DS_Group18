package com.group18.band.crawler;

import com.group18.band.query.QueryParser;
import com.group18.band.query.Scorer;
import com.group18.band.query.WeightTable;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FixtureFetcherTest {

    private final FixtureFetcher fixtures = new FixtureFetcher("fixtures/unit");

    @Test
    void findsBothFilesAndReadsThemAsUtf8() throws FetchException {
        assertThat(fixtures.fetch("https://unit.test/")).contains("首頁測試", "曲風");
        assertThat(fixtures.fetch("https://unit.test/a")).contains("子頁測試", "落日飛車");
    }

    @Test
    void reportsAnUnknownUrlOrMissingResource() {
        assertThatThrownBy(() -> fixtures.fetch("https://not-in-index.test/"))
                .isInstanceOf(FetchException.class).hasMessageContaining("https://not-in-index.test/");
        assertThatThrownBy(() -> fixtures.fetch("https://unit.test/missing"))
                .isInstanceOf(FetchException.class).hasMessageContaining("missing.html");
        assertThatThrownBy(() -> new FixtureFetcher("fixtures/missing").fetch("https://unit.test/"))
                .isInstanceOf(FetchException.class).hasMessageContaining("index.json");
    }

    @Test
    void loadsPackagedSnapshotsWithNormalizedSeedUrls() throws FetchException {
        var packaged = new FixtureFetcher("fixtures");
        assertThat(packaged.fetch("https://www.indievox.com/activity/list")).contains("iNDIEVOX");
        assertThat(packaged.fetch("https://kktix.com/events?category_id=1")).contains("KKTIX");
        assertThat(packaged.fetch("https://www.zepp.co.jp/hall/newtaipei")).contains("Zepp New Taipei");
    }

    @Test
    void providesTheThreeHandCalculatedGoldenPages() throws FetchException {
        var golden = new FixtureFetcher("fixtures/golden");
        var keywords = new QueryParser(WeightTable.defaults()).parse("演唱會 成名曲 曲風 樂團").keywords();
        var scorer = new Scorer();
        String rootUrl = "https://golden.test/";
        var root = Jsoup.parse(golden.fetch(rootUrl), rootUrl);
        assertThat(root.select("script, style")).hasSize(2);
        root.select("script, style").remove();
        assertThat(root.select("a[href]").eachAttr("abs:href"))
                .containsExactly("https://golden.test/a", "https://golden.test/b");
        assertThat(scorer.score(root.body().text(), keywords).score()).isEqualTo(5);
        assertThat(scorer.score(Jsoup.parse(golden.fetch("https://golden.test/a")).body().text(), keywords)
                .score()).isEqualTo(11);
        assertThat(scorer.score(Jsoup.parse(golden.fetch("https://golden.test/b")).body().text(), keywords)
                .score()).isEqualTo(9);
    }
}
