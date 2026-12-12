package com.group18.band.query;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EditDistanceTest {

    @Test
    void identicalStringsAreZeroApart() {
        assertThat(EditDistance.distance("落日飛車", "落日飛車")).isZero();
        assertThat(EditDistance.distance("", "")).isZero();
    }

    @Test
    void countsSubstitutionsDeletionsAndInsertions() {
        assertThat(EditDistance.distance("落日非車", "落日飛車")).isEqualTo(1);   // 換字
        assertThat(EditDistance.distance("落日車", "落日飛車")).isEqualTo(1);     // 少字
        assertThat(EditDistance.distance("茄子蛋蛋", "茄子蛋")).isEqualTo(1);     // 多字
        assertThat(EditDistance.distance("kitten", "sitting")).isEqualTo(3);
        assertThat(EditDistance.distance("sunset rollercoster", "sunset rollercoaster")).isEqualTo(1);
    }

    @Test
    void emptyOrNullStringIsTheLengthOfTheOther() {
        assertThat(EditDistance.distance("", "告五人")).isEqualTo(3);
        assertThat(EditDistance.distance("abc", null)).isEqualTo(3);
        assertThat(EditDistance.distance(null, null)).isZero();
    }

    @Test
    void countsUnicodeCodePointsNotJavaChars() {
        // 𠮷（U+20BB7）與 emoji 在 Java 字串中各佔 2 個 char，但都只算 1 個字
        assertThat("𠮷野家".length()).isEqualTo(4);
        assertThat(EditDistance.distance("𠮷野家", "吉野家")).isEqualTo(1);
        assertThat(EditDistance.distance("🎸樂團", "🥁樂團")).isEqualTo(1);
        assertThat(EditDistance.distance("🎸", "")).isEqualTo(1);
    }

    @Test
    void boundedVersionStopsEarlyAndReturnsMaxPlusOne() {
        assertThat(EditDistance.distance("abcdef", "uvwxyz", 2)).isEqualTo(3);
        // 長度差超過上限時不必計算
        assertThat(EditDistance.distance("a", "abcdefgh", 2)).isEqualTo(3);
        // 在上限內時和完整版本相同
        assertThat(EditDistance.distance("落日非車", "落日飛車", 2)).isEqualTo(1);
        assertThat(EditDistance.distance("kitten", "sitting", 3)).isEqualTo(3);
        assertThat(EditDistance.distance("kitten", "sitting", 2)).isEqualTo(3);
        assertThat(EditDistance.distance("same", "same", 0)).isZero();
        assertThat(EditDistance.distance("same", "sane", 0)).isEqualTo(1);
    }

    @Test
    void negativeMaxIsRejected() {
        assertThatThrownBy(() -> EditDistance.distance("a", "b", -1)).isInstanceOf(IllegalArgumentException.class);
    }
}
