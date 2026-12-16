package com.group18.band;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 整合測試（L3）：啟動完整 Spring 應用程式，以 golden fixture 走完 HTTP → Facade → 爬取 → 建樹 → 計分 → 排名。負責人：A
 *
 * <p>golden 資料（src/test/resources/fixtures/golden/，人工驗算見 docs/plan/golden-cases.md）：
 * 根頁 https://golden.test/ 自身 5 分，連到子頁 /a（11 分）與 /b（9 分），總分 25。不連網。
 */
@SpringBootTest(properties = {
        "band.fetch-mode=fixture",
        "band.fixture-dir=fixtures/golden",
        "band.seeds=https://golden.test/",
        // 不連網：關閉外部相關音樂頁面搜尋，查無命中時直接走種子網站的熱門推薦
        "band.related.enabled=false"
})
@AutoConfigureMockMvc
class SearchIntegrationTest {

    private static final String GOLDEN_QUERY = "演唱會 成名曲 曲風 樂團";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void goldenRootAggregatesChildScores() throws Exception {
        mockMvc.perform(get("/api/search").param("q", GOLDEN_QUERY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.query").value(GOLDEN_QUERY))
                // 關鍵字依權重遞減、同權重依字典序（成名曲 U+6210 < 曲風 U+66F2）
                .andExpect(jsonPath("$.keywords[*].text").value(contains("演唱會", "成名曲", "曲風", "樂團")))
                .andExpect(jsonPath("$.keywords[*].weight").value(contains(3, 2, 2, 1)))
                // 只有根頁會排名：子頁 /a、/b 不單獨出現
                .andExpect(jsonPath("$.results.length()").value(1))
                .andExpect(jsonPath("$.results[0].rank").value(1))
                .andExpect(jsonPath("$.results[0].url").value("https://golden.test/"))
                // 子頁合計最多算 5 分，但不低於最高分子頁：5 + 0.5 × max(min(11 + 9, 5), 11)
                .andExpect(jsonPath("$.results[0].ownScore").value(5.0))
                .andExpect(jsonPath("$.results[0].totalScore").value(10.5))
                // 整棵子樹的命中次數：4×3 + 2×2 + 2×2 + 5×1 = 25
                .andExpect(jsonPath("$.results[0].hits['演唱會']").value(4))
                .andExpect(jsonPath("$.results[0].hits['成名曲']").value(2))
                .andExpect(jsonPath("$.results[0].hits['曲風']").value(2))
                .andExpect(jsonPath("$.results[0].hits['樂團']").value(5))
                // topChildren 依總分遞減
                .andExpect(jsonPath("$.results[0].topChildren[*].url")
                        .value(contains("https://golden.test/a", "https://golden.test/b")))
                .andExpect(jsonPath("$.results[0].topChildren[*].totalScore").value(contains(11.0, 9.0)))
                .andExpect(jsonPath("$.warnings").value(empty()));
    }

    @Test
    void queryWithNoHitsFallsBackToRecommendations() throws Exception {
        // 關鍵字完全沒命中（含其他語言）時，改列推薦結果，並說明這不是符合查詢的結果
        for (String q : new String[] {"zzqqxx", "こんにちは", "Bonjour le monde", "\"", "“”"}) {
            mockMvc.perform(get("/api/search").param("q", q))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.results.length()").value(1))
                    .andExpect(jsonPath("$.results[0].url").value("https://golden.test/"))
                    .andExpect(jsonPath("$.warnings.length()").value(1))
                    .andExpect(jsonPath("$.warnings[0]").value(containsString("以下是推薦的音樂資訊")));
        }
    }

    @Test
    void blankQueryIs400() throws Exception {
        mockMvc.perform(get("/api/search").param("q", "   "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_QUERY"));
    }

    @Test
    void unmatchedQuoteStillSearches() throws Exception {
        mockMvc.perform(get("/api/search").param("q", "\"落日飛車"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keywords[0].text").value("落日飛車"))
                .andExpect(jsonPath("$.results.length()").value(1));
    }

    @Test
    void recommendWithoutTaiwanOnlyIsIncomplete() throws Exception {
        mockMvc.perform(post("/api/recommend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"goal\":\"live\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.complete").value(false))
                .andExpect(jsonPath("$.missing").value(contains("taiwanOnly")));
    }
}
