package com.group18.band.logic;

import com.group18.band.query.EditDistance;
import com.group18.band.query.KnownEntertainers;
import com.group18.band.query.Pronunciation;
import com.group18.band.query.QueryParser;
import com.group18.band.query.SearchIntent;
import com.group18.band.query.SpellingCorrector;
import com.group18.band.query.TextNormalizer;
import com.group18.band.query.WeightTable;
import com.group18.band.related.SpellingSuggester;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * 拼錯時建議的查詢。負責人：C
 *
 * <p>唸起來差不多的（{@link Advice#confident}）由 SearchBandCommand 直接改用建議的查詢搜尋；
 * 其餘只在結果上方顯示「你是不是要找：落日飛車 演唱會」。
 *
 * <ol>
 *   <li>先用自己的字典（{@link SpellingCorrector}：別名字典＋台灣樂團列表）以編輯距離修正實體（樂團名等）；</li>
 *   <li>字典給不出建議、而且查詢中有字典裡沒有的實體時，才問外部服務（維基百科搜尋的拼字建議），
 *       避免每次查詢都多一個網路請求；外部建議和原查詢相同、或差異超過編輯距離門檻
 *       （{@link SpellingCorrector#maxDistance}，避免換成完全不同的詞）就不採用。</li>
 * </ol>
 */
public final class SpellingAdvisor {

    /**
     * @param query     建議的查詢，例如「落日飛車 演唱會」
     * @param originals 原本疑似拼錯的詞，例如「落日非車」
     * @param confident 唸起來差不多，有把握直接採用
     */
    public record Advice(String query, List<String> originals, boolean confident) {
    }

    private final QueryParser parser;
    private final SpellingCorrector corrector;
    private final SpellingSuggester suggester;
    private final WeightTable weights;

    public SpellingAdvisor(QueryParser parser, SpellingCorrector corrector, SpellingSuggester suggester,
                           WeightTable weights) {
        this.parser = parser;
        this.corrector = corrector;
        this.suggester = suggester;
        this.weights = weights;
    }

    /** @return 建議的查詢；不需要修正時為空值 */
    public Optional<String> suggest(String raw) {
        return advise(raw).map(Advice::query);
    }

    /** 同 {@link #suggest}，另外附上改了哪些詞、有沒有把握。 */
    public Optional<Advice> advise(String raw) {
        List<String> terms = parser.terms(raw);
        if (terms == null || terms.isEmpty()) {
            return Optional.empty();
        }
        // 同義詞表裡的詞（例如簡體或英文別名）與已知的演藝人員本身就是正確的寫法，不修正
        Predicate<String> isCandidate = term -> isEntity(term) && parser.canonical(term).equals(term)
                && !KnownEntertainers.isKnown(term);
        Optional<SpellingCorrector.Suggestion> own = corrector.suggest(terms, isCandidate);
        if (own.isPresent()) {
            SpellingCorrector.Suggestion suggestion = own.get();
            return Optional.of(new Advice(suggestion.query(),
                    suggestion.corrections().stream().map(SpellingCorrector.Correction::original).toList(),
                    suggestion.soundsAlike()));
        }

        List<String> unknown = terms.stream()
                .filter(term -> isCandidate.test(term) && !corrector.isKnown(term))
                .toList();
        if (unknown.isEmpty()) {
            return Optional.empty();
        }
        String original = String.join(" ", terms);
        Optional<String> external;
        try {
            external = suggester.suggest(original);
        } catch (RuntimeException e) {
            return Optional.empty();
        }
        return external.filter(suggestion -> isCloseCorrection(original, suggestion))
                .map(suggestion -> new Advice(suggestion, unknown,
                        Pronunciation.distance(original, suggestion) >= 0));
    }

    /** 外部建議要和原查詢不同（正規化後），而且差異在編輯距離門檻內。 */
    static boolean isCloseCorrection(String original, String suggestion) {
        String from = TextNormalizer.normalize(original);
        String to = TextNormalizer.normalize(suggestion);
        if (to.isEmpty() || to.equals(from)) {
            return false;
        }
        int max = SpellingCorrector.maxDistance(from);
        return max > 0 && EditDistance.distance(from, to, max) <= max;
    }

    /** 實體：不是權重表裡的通用詞（演唱會、曲風…），也不是意圖詞（售票、歌曲…）。 */
    private boolean isEntity(String term) {
        String canonical = parser.canonical(term);
        return !weights.contains(canonical) && !SearchIntent.isIntentWord(canonical)
                && !SearchIntent.isIntentWord(term);
    }
}
