package com.group18.band.presentation;

import com.group18.band.config.BandProperties;
import com.group18.band.logic.Facade;
import com.group18.band.model.Keyword;
import com.group18.band.model.RecommendRequest;
import com.group18.band.model.Recommendation;
import com.group18.band.model.SearchResult;
import com.group18.band.query.InvalidQueryException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * SearchController 與 ApiExceptionHandler 測試（Facade 以 Mockito 假造）。負責人：A
 */
@WebMvcTest(SearchController.class)
@EnableConfigurationProperties(BandProperties.class)
class SearchControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private Facade facade;

    private static SearchResult emptyResult(String q) {
        return new SearchResult(q, List.of(new Keyword(q, 1)), List.of(), List.of());
    }

    @Test
    void searchUsesDefaultK() throws Exception {
        when(facade.search("樂團", 10)).thenReturn(emptyResult("樂團"));

        mockMvc.perform(get("/api/search").param("q", "樂團"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.query").value("樂團"))
                .andExpect(jsonPath("$.keywords[0].weight").value(1));
    }

    @Test
    void kLargerThanMaxKIsClamped() throws Exception {
        when(facade.search(anyString(), anyInt())).thenReturn(emptyResult("樂團"));

        mockMvc.perform(get("/api/search").param("q", "樂團").param("k", "999"))
                .andExpect(status().isOk());
        verify(facade).search("樂團", 50);
    }

    @Test
    void modeExtendedTurnsOnExtendedSearch() throws Exception {
        when(facade.search(anyString(), anyInt(), org.mockito.ArgumentMatchers.anyBoolean()))
                .thenReturn(emptyResult("落日飛車"));

        mockMvc.perform(get("/api/search").param("q", "落日飛車").param("mode", "Extended"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.extraSources").isArray());
        verify(facade).search("落日飛車", 10, true);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-5"})
    void kBelowOneIsClampedToOne(String k) throws Exception {
        when(facade.search(anyString(), anyInt())).thenReturn(emptyResult("樂團"));

        mockMvc.perform(get("/api/search").param("q", "樂團").param("k", k))
                .andExpect(status().isOk());
        verify(facade).search("樂團", 1);
    }

    @Test
    void invalidQueryBecomes400Json() throws Exception {
        when(facade.search(anyString(), anyInt())).thenThrow(new InvalidQueryException("引號未成對"));

        mockMvc.perform(get("/api/search").param("q", "\"落日飛車"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_QUERY"))
                .andExpect(jsonPath("$.message").value("引號未成對"));
    }

    @Test
    void recommendReturnsRecommendation() throws Exception {
        RecommendRequest req = new RecommendRequest("live", null, null, null);
        when(facade.recommend(req)).thenReturn(new Recommendation(false, List.of("taiwanOnly"), List.of(), "", ""));

        mockMvc.perform(post("/api/recommend").contentType(MediaType.APPLICATION_JSON).content("{\"goal\":\"live\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.complete").value(false))
                .andExpect(jsonPath("$.missing[0]").value("taiwanOnly"));
    }

    @Test
    void sourcesListsSeeds() throws Exception {
        mockMvc.perform(get("/api/sources"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(15));
    }
}
