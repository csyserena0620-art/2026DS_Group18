package com.group18.band.crawler;

/**
 * 先用 primary（通常是 live），失敗時改用 fallback（通常是 fixture）。負責人：C
 */
public final class HybridFetcher implements HtmlFetcher {

    private final HtmlFetcher primary;
    private final HtmlFetcher fallback;

    public HybridFetcher(HtmlFetcher primary, HtmlFetcher fallback) {
        this.primary = primary;
        this.fallback = fallback;
    }

    @Override
    public String fetch(String url) throws FetchException {
        try {
            return primary.fetch(url);
        } catch (FetchException primaryFailure) {
            try {
                return fallback.fetch(url);
            } catch (FetchException fallbackFailure) {
                FetchException failure = new FetchException("無法讀取 " + url
                        + "。主要來源：" + primaryFailure.getMessage()
                        + "。備援來源：" + fallbackFailure.getMessage(), primaryFailure);
                failure.addSuppressed(fallbackFailure);
                throw failure;
            }
        }
    }
}
