package com.group18.band.crawler;

/**
 * 先用 primary（通常是 live），失敗時改用 fallback（通常是 fixture）。負責人：C
 */
public final class HybridFetcher implements HtmlFetcher {

    public HybridFetcher(HtmlFetcher primary, HtmlFetcher fallback) {
        // TODO(C)
    }

    @Override
    public String fetch(String url) throws FetchException {
        throw new UnsupportedOperationException("TODO(C)");
    }
}
