package com.group18.band.tools;

import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 確認 commit 進 repo 的 band-names.txt 與快照一致，以及篩選規則。 */
class BandListGeneratorTest {

    @Test
    void committedBandListMatchesTheSnapshot() throws IOException {
        List<String> expected = BandListGenerator.extract(Jsoup.parse(BandListGenerator.SNAPSHOT.toFile(), "UTF-8"));
        List<String> committed = Files.readAllLines(BandListGenerator.OUTPUT, StandardCharsets.UTF_8).stream()
                .filter(line -> !line.isBlank() && !line.startsWith("#"))
                .toList();

        assertThat(committed).isEqualTo(expected);
        assertThat(Files.readString(BandListGenerator.OUTPUT, StandardCharsets.UTF_8))
                .startsWith("# ").contains(BandListGenerator.SOURCE_URL).contains("產生日期：");
    }

    @Test
    void extractsBandNamesWithTheFilteringRules() {
        String html = """
                <table>
                <tr><th>團名</th><th>成立日期</th></tr>
                <tr><td>F.I.R.（飛兒樂團）</td><td>2002年</td></tr>
                <tr><td>19(樂團)</td><td>2011年</td></tr>
                <tr><td>五堅情/W0LF四堅情</td><td>2012年</td></tr>
                <tr><td>Tizzy Bac <p>鐵之貝克</p></td><td>1999年</td></tr>
                <tr><td>[Kiss組合](台灣女子音樂組合)</td><td>未知</td></tr>
                <tr><td>某成員</td><td>另一位成員</td></tr>
                <tr><td>丸</td><td>2001年</td></tr>
                <tr><td>f.i.r.</td><td>2003年</td></tr>
                </table>""";

        assertThat(BandListGenerator.extract(Jsoup.parse(html)))
                .containsExactly("F.I.R.", "五堅情", "W0LF四堅情", "Tizzy Bac", "鐵之貝克", "Kiss組合");
    }
}
