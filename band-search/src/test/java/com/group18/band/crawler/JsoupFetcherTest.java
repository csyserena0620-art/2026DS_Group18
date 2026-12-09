package com.group18.band.crawler;

import org.jsoup.Connection;
import org.junit.jupiter.api.Test;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JsoupFetcherTest {

    @Test
    void returnsSuccessfulHtmlWithMimeParameters() throws Exception {
        Connection.Response response = response(200, "text/html; charset=utf-8");
        when(response.readBody()).thenReturn("<p>樂團</p>");
        assertEquals("<p>樂團</p>", JsoupFetcher.htmlBody(response));
    }

    @Test
    void rejectsHttpErrorsAndNonHtmlResponses() {
        assertThrows(FetchException.class, () -> JsoupFetcher.htmlBody(response(404, "text/html")));
        assertThrows(FetchException.class, () -> JsoupFetcher.htmlBody(response(200, "image/jpeg")));
    }

    @Test
    void rejectsInvalidUrlBeforeConnecting() {
        JsoupFetcher fetcher = new JsoupFetcher(1000, "BandCourse");
        assertThrows(FetchException.class, () -> fetcher.fetch("https://bad host/"));
    }

    private static Connection.Response response(int status, String type) {
        Connection.Response response = mock(Connection.Response.class);
        when(response.statusCode()).thenReturn(status);
        when(response.contentType()).thenReturn(type);
        when(response.bodyStream()).thenReturn(new BufferedInputStream(new ByteArrayInputStream(new byte[0])));
        return response;
    }
}
