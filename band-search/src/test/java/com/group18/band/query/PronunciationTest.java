package com.group18.band.query;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PronunciationTest {

    @Test
    void homophonesAreCloserThanToneOrSimilarSounds() {
        assertThat(Pronunciation.distance("落日飛車", "落日飛車")).isZero();
        assertThat(Pronunciation.distance("茄子旦", "茄子蛋")).isZero();
        assertThat(Pronunciation.distance("搞五人", "告五人")).isEqualTo(Pronunciation.TONE_ONLY);
        // ㄓㄗ、ㄣㄥ 不分
        assertThat(Pronunciation.distance("張三豐", "髒三豐")).isEqualTo(Pronunciation.SIMILAR);
        assertThat(Pronunciation.distance("金剛狼", "經剛狼")).isEqualTo(Pronunciation.SIMILAR);
    }

    @Test
    void charactersWithSeveralReadingsUseTheClosestOne() {
        // 茄：jiā（雪茄）與 qié（茄子）
        assertThat(Pronunciation.distance("茄子蛋", "伽子蛋")).isZero();
        assertThat(Pronunciation.spellings("茄子")).contains("qiezi", "jiazi");
    }

    @Test
    void oneCompletelyDifferentSoundIsNeverAlike() {
        assertThat(Pronunciation.distance("跳蚤樂團", "跳浪樂團")).isEqualTo(-1);
        assertThat(Pronunciation.distance("五月雪", "五月天")).isEqualTo(-1);
    }

    @Test
    void shortWordsAreStricterAndLengthsMustMatch() {
        assertThat(Pronunciation.distance("台鳳", "台風")).isEqualTo(Pronunciation.TONE_ONLY);
        assertThat(Pronunciation.distance("抬鳳", "台風")).isEqualTo(Pronunciation.TONE_ONLY);
        assertThat(Pronunciation.distance("太鳳", "台風")).isEqualTo(-1);
        assertThat(Pronunciation.distance("車", "徹")).isEqualTo(-1);
        assertThat(Pronunciation.distance("落日車", "落日飛車")).isEqualTo(-1);
        assertThat(Pronunciation.distance("band", "bend")).isEqualTo(-1);
        assertThat(Pronunciation.distance(null, "")).isEqualTo(-1);
    }

    @Test
    void confusedSoundsAreBlurredTogether() {
        assertThat(Pronunciation.blurred("zheng")).isEqualTo(Pronunciation.blurred("zen"));
        assertThat(Pronunciation.blurred("nan")).isEqualTo(Pronunciation.blurred("lang"));
        assertThat(Pronunciation.blurred("hui")).isEqualTo(Pronunciation.blurred("fei"));
        assertThat(Pronunciation.blurred("hou")).isNotEqualTo(Pronunciation.blurred("fou"));
    }
}
