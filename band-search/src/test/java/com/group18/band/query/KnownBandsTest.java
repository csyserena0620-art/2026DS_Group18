package com.group18.band.query;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class KnownBandsTest {

    @Test
    void loadsTheBandListAndTheAliasDictionary() {
        Map<String, String> names = KnownBands.load();

        // 台灣樂團列表
        assertThat(names).containsEntry("八三夭", "八三夭").containsEntry("濁水溪公社", "濁水溪公社");
        // 別名字典的每個寫法都對應到標準名
        assertThat(names).containsEntry("Sunset Rollercoaster", "落日飛車").containsEntry("落日飞车", "落日飛車");
        assertThat(names.size()).isGreaterThan(200);
    }

    @Test
    void namesInBothSourcesKeepTheAliasCanonicalName() {
        Map<String, String> names = KnownBands.merge(
                List.of(List.of("五月天", "Mayday")), List.of("五月天", "mayday", "八三夭"));

        assertThat(names).containsExactly(Map.entry("五月天", "五月天"), Map.entry("Mayday", "五月天"),
                Map.entry("八三夭", "八三夭"));
    }

    @Test
    void parsesOneNamePerLineSkippingCommentsAndBlankLines() throws IOException {
        String file = "# 來源\n\n八三夭\n  告五人  \n# 註解\n";
        assertThat(KnownBands.parseNames(new ByteArrayInputStream(file.getBytes(StandardCharsets.UTF_8))))
                .containsExactly("八三夭", "告五人");
    }

    @Test
    void missingBandListFallsBackToTheAliasDictionary() {
        Map<String, String> names = KnownBands.load("/no-such-band-names.txt");

        assertThat(names).containsEntry("落日飛車", "落日飛車").doesNotContainKey("八三夭");
    }
}
