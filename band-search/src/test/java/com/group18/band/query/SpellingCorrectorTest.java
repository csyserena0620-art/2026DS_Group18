package com.group18.band.query;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class SpellingCorrectorTest {

    private static final SpellingCorrector DEFAULTS = SpellingCorrector.defaults();

    /** 「演唱會」等通用詞不是實體，不修正。 */
    private static final Set<String> GENERIC = Set.of("演唱會", "歌曲", "售票");

    private static String suggest(String... terms) {
        return DEFAULTS.suggest(List.of(terms), term -> !GENERIC.contains(term))
                .map(SpellingCorrector.Suggestion::query)
                .orElse(null);
    }

    @Test
    void correctsAChineseBandNameWithOneWrongCharacter() {
        assertThat(DEFAULTS.correct("落日非車")).hasValueSatisfying(c -> {
            assertThat(c.original()).isEqualTo("落日非車");
            assertThat(c.suggestion()).isEqualTo("落日飛車");
            assertThat(c.distance()).isEqualTo(1);
        });
        assertThat(suggest("落日非車", "演唱會")).isEqualTo("落日飛車 演唱會");
        assertThat(suggest("茄子旦")).isEqualTo("茄子蛋");
    }

    @Test
    void correctsMultiWordEnglishNamesToTheCanonicalName() {
        assertThat(suggest("sunset", "rollercoster")).isEqualTo("落日飛車");
        assertThat(suggest("Sunset", "Rollercoster", "演唱會")).isEqualTo("落日飛車 演唱會");
        assertThat(DEFAULTS.correct("Elephent Gym")).hasValueSatisfying(c -> assertThat(c.suggestion()).isEqualTo("大象體操"));
    }

    @Test
    void correctsMissingAndExtraCharacters() {
        assertThat(suggest("落日車")).isEqualTo("落日飛車");
        assertThat(suggest("茄子蛋蛋")).isEqualTo("茄子蛋");
    }

    @Test
    void namesFromTheTaiwanBandListAreUsedToo() {
        // 八三夭、濁水溪公社只在台灣樂團列表（band-names.txt），不在別名字典
        assertThat(suggest("八三么")).isEqualTo("八三夭");
        assertThat(suggest("濁水西公社")).isEqualTo("濁水溪公社");
    }

    @Test
    void aWordOneCharacterAwayFromABandIsSuggestedByTheThreshold() {
        // 「五月雪」也可能是別的詞，但 3 個字錯 1 個字在門檻內，而且最接近的只有五月天：照門檻給建議（只是提示）
        assertThat(suggest("五月雪")).isEqualTo("五月天");
        // 3 個字錯 2 個字就超過門檻
        assertThat(suggest("五花雪")).isNull();
    }

    @Test
    void thresholdDependsOnLength() {
        assertThat(SpellingCorrector.maxDistance("蛋")).isZero();
        assertThat(SpellingCorrector.maxDistance("告五")).isEqualTo(1);
        assertThat(SpellingCorrector.maxDistance("茄子蛋")).isEqualTo(1);
        assertThat(SpellingCorrector.maxDistance("落日飛車")).isEqualTo(2);
        assertThat(SpellingCorrector.maxDistance("告 五")).isEqualTo(1);   // 空白不算
        // 英文以字母數計算：少於 4 個字母不修正、4～5 個最多錯 1 個、6 個以上最多錯 2 個
        assertThat(SpellingCorrector.maxDistance("no")).isZero();
        assertThat(SpellingCorrector.maxDistance("f.i.r")).isZero();
        assertThat(SpellingCorrector.maxDistance("band")).isEqualTo(1);
        assertThat(SpellingCorrector.maxDistance("MAYDAY")).isEqualTo(2);
        assertThat(SpellingCorrector.maxDistance("cao dong")).isEqualTo(2);
    }

    @Test
    void shortEnglishWordsAreNotTurnedIntoAbbreviatedBandNames() {
        assertThat(suggest("no")).isNull();          // 團名 io
        assertThat(suggest("live", "band")).isNull(); // 團名 B.A.D 差 2 個字母
        assertThat(suggest("no", "party", "for", "cao", "dongg")).isEqualTo("草東沒有派對");
    }

    @Test
    void equallyCloseNamesOfDifferentBandsGiveNoSuggestion() {
        SpellingCorrector corrector = new SpellingCorrector(Map.of("甲乙丙", "甲乙丙", "甲乙丁", "甲乙丁"));
        assertThat(corrector.correct("甲乙戊")).isEmpty();
        // 同一個樂團的不同寫法一樣近，不算不確定
        SpellingCorrector sameBand = new SpellingCorrector(Map.of("落日飛車", "落日飛車", "落日飞车", "落日飛車"));
        assertThat(sameBand.correct("落日飛车")).hasValueSatisfying(c -> assertThat(c.suggestion()).isEqualTo("落日飛車"));
    }

    @Test
    void namesAlreadyInTheDictionaryAreNotCorrected() {
        assertThat(DEFAULTS.isKnown("落日飛車")).isTrue();
        assertThat(DEFAULTS.isKnown("Sunset Rollercoaster")).isTrue();
        assertThat(DEFAULTS.correct("落日飞车")).isEmpty();
        assertThat(suggest("落日飛車", "演唱會")).isNull();
        assertThat(suggest("告五人")).isNull();
    }

    @Test
    void namesThatSoundAlikeAreCorrectedWithConfidence() {
        for (String typo : List.of("搞舞人", "高五仁", "告五仁", "gaowuren", "Gao Wu Ren", "acusefive")) {
            assertThat(DEFAULTS.correct(typo)).as(typo).hasValueSatisfying(c -> {
                assertThat(c.suggestion()).isEqualTo("告五人");
                assertThat(c.soundsAlike()).isTrue();
            });
        }
        // 10 個字母以上的拼音可以打錯 1 個
        assertThat(suggest("luorifeichee")).isEqualTo("落日飛車");
    }

    @Test
    void singersAreCorrectedBySoundOnly() {
        assertThat(DEFAULTS.correct("田賦爭")).hasValueSatisfying(c -> {
            assertThat(c.suggestion()).isEqualTo("田馥甄");
            assertThat(c.soundsAlike()).isTrue();
        });
        assertThat(suggest("周杰論", "演唱會")).isEqualTo("周杰倫 演唱會");
        assertThat(suggest("tianfuzhen")).isEqualTo("田馥甄");
        // 錯 1 個字但唸起來不同：很可能是另一個人，不猜
        assertThat(suggest("林俊宏")).isNull();
        assertThat(suggest("田馥甄")).isNull();
    }

    @Test
    void twoCharacterNamesNeedTheExactSoundToBeConfident() {
        assertThat(DEFAULTS.correct("五佰")).hasValueSatisfying(c -> assertThat(c.soundsAlike()).isTrue());
        assertThat(DEFAULTS.correct("網飛")).hasValueSatisfying(c -> assertThat(c.soundsAlike()).isFalse());
    }

    @Test
    void namesThatOnlyLookAlikeAreSuggestedWithoutConfidence() {
        for (String typo : List.of("五月雪", "落日車", "美秀集困")) {
            assertThat(DEFAULTS.correct(typo)).as(typo).hasValueSatisfying(c -> assertThat(c.soundsAlike()).isFalse());
        }
    }

    @Test
    void differentBandsThatSoundTheSameGiveNoConfidentCorrection() {
        SpellingCorrector corrector = new SpellingCorrector(Map.of("宇宙仁", "宇宙仁", "宇宙人", "宇宙人"));
        assertThat(corrector.correct("與宙任")).isEmpty();
        assertThat(corrector.correct("yuzhouren")).isEmpty();
    }

    @Test
    void singleCharactersAreNeverCorrected() {
        assertThat(DEFAULTS.correct("蛋")).isEmpty();
        assertThat(suggest("車")).isNull();
    }

    @Test
    void genericWordsAndUnknownWordsAreLeftAlone() {
        assertThat(suggest("演唱會")).isNull();
        assertThat(suggest("周杰倫", "演唱會")).isNull();
    }

    @Test
    void knowsHundredsOfNames() {
        assertThat(DEFAULTS.size()).isGreaterThan(200);
    }
}
