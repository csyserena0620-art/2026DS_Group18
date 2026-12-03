package com.group18.band;

import com.group18.band.config.BandProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 骨架冒煙測試：應用程式能啟動、設定能讀取、API 路由存在。負責人：A
 * 各功能完成後，由 A 的整合測試（SearchIntegrationTest）取代 501 的斷言。
 */
@SpringBootTest
@AutoConfigureMockMvc
class SkeletonSmokeTest {

    @Autowired
    private BandProperties properties;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void propertiesAreBound() {
        assertThat(properties.seeds()).hasSize(20);
        assertThat(properties.fetchMode()).isEqualTo("fixture");
        assertThat(properties.crawl().maxPagesPerRoot()).isEqualTo(15);
        assertThat(properties.search().maxK()).isEqualTo(50);
    }

    @Test
    void sourcesEndpointListsSeeds() throws Exception {
        mockMvc.perform(get("/api/sources"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(20));
    }

    @Test
    void unfinishedSearchReturns501() throws Exception {
        mockMvc.perform(get("/api/search").param("q", "演唱會"))
                .andExpect(status().isNotImplemented())
                .andExpect(jsonPath("$.error").value("NOT_IMPLEMENTED"));
    }
}
