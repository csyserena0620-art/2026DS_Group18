package com.group18.band.presentation;

import com.group18.band.config.BandProperties;
import com.group18.band.logic.Facade;
import com.group18.band.model.RecommendRequest;
import com.group18.band.model.Recommendation;
import com.group18.band.model.SearchResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST API，規格見 docs/plan/01-architecture.md §7。負責人：A
 */
@RestController
@RequestMapping("/api")
public class SearchController {

    private final Facade facade;
    private final BandProperties properties;

    public SearchController(Facade facade, BandProperties properties) {
        this.facade = facade;
        this.properties = properties;
    }

    @GetMapping("/search")
    public SearchResult search(@RequestParam("q") String q, @RequestParam(value = "k", required = false) Integer k,
                               @RequestParam(value = "mode", required = false) String mode) {
        int requested = (k == null) ? properties.search().defaultK() : k;
        // k 限制在 1 ~ maxK：k ≤ 0 時至少回 1 筆，確保一定有結果
        int clamped = Math.max(1, Math.min(requested, properties.search().maxK()));
        // mode=extended：延伸模式，另外用外部搜尋結果當候選網頁；其他值或未提供時為基準模式
        if ("extended".equalsIgnoreCase(mode == null ? "" : mode.trim())) {
            return facade.search(q, clamped, true);
        }
        return facade.search(q, clamped);
    }

    @PostMapping("/recommend")
    public Recommendation recommend(@RequestBody RecommendRequest request) {
        return facade.recommend(request);
    }

    @GetMapping("/sources")
    public List<String> sources() {
        return properties.seeds();
    }
}
