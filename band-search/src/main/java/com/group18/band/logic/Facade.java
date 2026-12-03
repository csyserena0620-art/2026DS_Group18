package com.group18.band.logic;

import com.group18.band.model.RecommendRequest;
import com.group18.band.model.Recommendation;
import com.group18.band.model.SearchResult;
import org.springframework.stereotype.Service;

/**
 * 系統唯一入口（Facade Pattern）。Spring 的 @Service 預設為 singleton scope，
 * 由容器保證整個應用程式只有一個實體（Singleton Pattern）。負責人：A
 */
@Service
public class Facade {

    /** 依傳入的指令分派執行。 */
    public <T> T distribute(AbstractCommand<T> command) {
        return command.execute();
    }

    public SearchResult search(String q, int k) {
        throw new UnsupportedOperationException("TODO(A)");
    }

    public Recommendation recommend(RecommendRequest req) {
        throw new UnsupportedOperationException("TODO(A)");
    }
}
