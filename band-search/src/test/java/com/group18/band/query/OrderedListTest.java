package com.group18.band.query;

import com.group18.band.model.Keyword;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class OrderedListTest {

    @Test
    void insertsAtTheHeadMiddleAndTailAndIgnoresDuplicates() {
        var list = new OrderedList();
        assertThat(list.toList()).isEmpty();
        assertThat(list.size()).isZero();

        list.add(new Keyword("曲風", 2));
        list.add(new Keyword("樂團", 1));
        list.add(new Keyword("演唱會", 3));
        list.add(new Keyword("成名曲", 2));
        list.add(new Keyword("樂團", 10));

        assertThat(list.size()).isEqualTo(4);
        assertThat(list.toList()).containsExactly(
                new Keyword("演唱會", 3), new Keyword("成名曲", 2),
                new Keyword("曲風", 2), new Keyword("樂團", 1));
        assertThat(list.outputScore(Map.of("演唱會", 2, "樂團", 3)))
                .isEqualTo("演唱會 ×2 ×3 = 6\n樂團 ×3 ×1 = 3\n合計 9");
    }
}
