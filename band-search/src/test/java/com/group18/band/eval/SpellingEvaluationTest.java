package com.group18.band.eval;

import com.group18.band.logic.SpellingAdvisor;
import com.group18.band.query.QueryParser;
import com.group18.band.query.SpellingCorrector;
import com.group18.band.query.WeightTable;
import com.group18.band.related.SpellingSuggester;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 拼字提示的品質衡量。負責人：C
 *
 * <p>跑 {@code eval/spelling-queries.tsv} 的每個查詢（離線，只用自己的字典：別名字典＋台灣樂團列表，
 * 不問維基百科），算出：
 * <ul>
 *   <li>建議正確率：應該給建議的查詢中，建議和預期完全相同的比例；</li>
 *   <li>誤報數：不該給建議（拼對了、不是樂團名）卻給了建議的查詢數。</li>
 * </ul>
 * 報告寫到 {@code target/spelling-evaluation.md}，也會印在主控台。
 *
 * <p>單獨執行：{@code .\mvnw.cmd test -Dtest=SpellingEvaluationTest}
 */
class SpellingEvaluationTest {

    private static final String QUERIES = "/eval/spelling-queries.tsv";
    private static final String NO_SUGGESTION = "-";

    record Case(String query, String expected, String note) {
        boolean shouldSuggest() {
            return !NO_SUGGESTION.equals(expected);
        }
    }

    record Outcome(Case testCase, String suggested) {
        boolean correct() {
            return testCase.shouldSuggest() ? testCase.expected().equals(suggested) : suggested == null;
        }
    }

    @Test
    void evaluateSpellingSuggestions() throws IOException {
        SpellingAdvisor advisor = new SpellingAdvisor(new QueryParser(WeightTable.defaults()),
                SpellingCorrector.defaults(), SpellingSuggester.NONE, WeightTable.defaults());
        List<Outcome> outcomes = new ArrayList<>();
        for (Case testCase : loadCases()) {
            outcomes.add(new Outcome(testCase, advisor.suggest(testCase.query()).orElse(null)));
        }

        long positives = outcomes.stream().filter(o -> o.testCase().shouldSuggest()).count();
        long correct = outcomes.stream().filter(o -> o.testCase().shouldSuggest() && o.correct()).count();
        long negatives = outcomes.size() - positives;
        long falsePositives = outcomes.stream().filter(o -> !o.testCase().shouldSuggest() && !o.correct()).count();

        String report = report(outcomes, positives, correct, negatives, falsePositives);
        Path out = Path.of("target", "spelling-evaluation.md");
        Files.createDirectories(out.getParent());
        Files.writeString(out, report, StandardCharsets.UTF_8);
        System.out.println(report);

        assertThat(outcomes).hasSizeGreaterThanOrEqualTo(15);
        // 守住目前的水準：之後改字典或門檻時，正確率不能變差、誤報不能變多
        assertThat((double) correct / positives).isGreaterThanOrEqualTo(0.95);
        assertThat(falsePositives).isLessThanOrEqualTo(1);
    }

    private static String report(List<Outcome> outcomes, long positives, long correct, long negatives,
                                 long falsePositives) {
        StringBuilder md = new StringBuilder();
        md.append("# 拼字提示評估\n\n");
        md.append("離線評估，只用自己的字典（別名字典＋台灣樂團列表），不問維基百科。\n\n");
        md.append(String.format(Locale.ROOT, "- 建議正確率：%d / %d（%.0f%%）%n", correct, positives,
                100.0 * correct / positives));
        md.append(String.format(Locale.ROOT, "- 誤報數（不該建議卻建議了）：%d / %d%n%n", falsePositives, negatives));
        md.append("| 查詢 | 預期建議 | 實際建議 | 結果 | 說明 |\n|---|---|---|---|---|\n");
        for (Outcome o : outcomes) {
            Case c = o.testCase();
            String verdict = o.correct() ? "正確" : (c.shouldSuggest() ? "錯誤" : "誤報");
            md.append("| ").append(c.query()).append(" | ").append(c.expected()).append(" | ")
                    .append(o.suggested() == null ? NO_SUGGESTION : o.suggested()).append(" | ")
                    .append(verdict).append(" | ").append(c.note()).append(" |\n");
        }
        return md.toString();
    }

    static List<Case> loadCases() throws IOException {
        List<Case> cases = new ArrayList<>();
        try (InputStream in = SpellingEvaluationTest.class.getResourceAsStream(QUERIES);
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                String[] columns = line.split("\t");
                cases.add(new Case(columns[0].strip(), columns[1].strip(), columns.length > 2 ? columns[2].strip() : ""));
            }
        }
        return cases;
    }
}
