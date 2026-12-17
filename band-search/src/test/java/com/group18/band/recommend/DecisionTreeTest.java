package com.group18.band.recommend;

import com.group18.band.model.RecommendRequest;
import com.group18.band.model.Recommendation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DecisionTreeTest {

    private final DecisionTree tree = DecisionTree.defaultTree();

    @Test
    void recommendsLiveKeywordsForBothTaiwanBranches() {
        Recommendation taiwan = tree.evaluate(new RecommendRequest("live", true, null, null));
        Recommendation worldwide = tree.evaluate(new RecommendRequest("live", false, null, null));

        assertThat(taiwan.suggestedKeywords()).containsExactly("演唱會", "台灣");
        assertThat(taiwan.explanation()).isNotBlank();
        assertThat(worldwide.suggestedKeywords()).containsExactly("演唱會");
        assertThat(worldwide.explanation()).isNotBlank();
    }

    @Test
    void recommendsWorksAndStyleKeywords() {
        Recommendation works = tree.evaluate(new RecommendRequest("works", null, null, null));
        Recommendation style = tree.evaluate(new RecommendRequest("style", null, null, null));

        assertThat(works.suggestedKeywords()).containsExactly("成名曲");
        assertThat(style.suggestedKeywords()).containsExactly("曲風");
    }

    @Test
    void reportsMissingGoalAndMissingTaiwanAnswer() {
        Recommendation missingGoal = tree.evaluate(new RecommendRequest("  ", null, null, null));
        Recommendation missingTaiwan = tree.evaluate(new RecommendRequest("live", null, null, null));

        assertThat(missingGoal)
                .isEqualTo(new Recommendation(false, List.of("goal"), List.of(), "", ""));
        assertThat(missingTaiwan)
                .isEqualTo(new Recommendation(false, List.of("taiwanOnly"), List.of(), "", ""));
        assertThat(tree.evaluate(null))
                .isEqualTo(new Recommendation(false, List.of("goal"), List.of(), "", ""));
    }

    @Test
    void treatsUnknownGoalAsMissingGoal() {
        Recommendation result = tree.evaluate(new RecommendRequest("concert", false, null, null));

        assertThat(result)
                .isEqualTo(new Recommendation(false, List.of("goal"), List.of(), "", ""));
    }

    @Test
    void quotesBandNamesContainingWhitespace() {
        Recommendation result = tree.evaluate(
                new RecommendRequest("live", true, null, "  落日 飛車  "));

        assertThat(result.suggestedQuery()).isEqualTo("\"落日 飛車\" 演唱會 台灣");
    }

    @Test
    void addsTrimmedGenreButIgnoresBlankGenre() {
        Recommendation withGenre = tree.evaluate(
                new RecommendRequest("style", null, "  indie  ", null));
        Recommendation blankGenre = tree.evaluate(
                new RecommendRequest("style", null, "   ", null));

        assertThat(withGenre.suggestedKeywords()).containsExactly("曲風", "indie");
        assertThat(blankGenre.suggestedKeywords()).containsExactly("曲風");
        assertThat(blankGenre.suggestedQuery()).isEqualTo("曲風");
    }

    @Test
    void combinesBandLiveAndTaiwanRecommendations() {
        Recommendation result = tree.evaluate(
                new RecommendRequest("live", true, null, "告五人"));

        assertThat(result)
                .isEqualTo(new Recommendation(
                        true,
                        List.of(),
                        List.of("演唱會", "台灣"),
                        "告五人 演唱會 台灣",
                        "尋找台灣的演唱會與展演資訊。"));
    }

    @Test
    void quotesGenresContainingWhitespaceOnlyInTheQuery() {
        Recommendation result = tree.evaluate(new RecommendRequest("style", null, " indie rock ", "Tizzy Bac"));

        assertThat(result.suggestedKeywords()).containsExactly("曲風", "indie rock");
        assertThat(result.suggestedQuery()).isEqualTo("\"Tizzy Bac\" 曲風 \"indie rock\"");
    }

    @Test
    void doesNotQuoteTwice() {
        Recommendation result = tree.evaluate(new RecommendRequest("style", null, "\"indie rock\"", null));

        assertThat(result.suggestedQuery()).isEqualTo("曲風 \"indie rock\"");
    }
}
