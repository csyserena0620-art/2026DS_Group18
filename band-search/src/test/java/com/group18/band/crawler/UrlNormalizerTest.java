package com.group18.band.crawler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class UrlNormalizerTest {

    @Test
    void normalizesSchemeHostDefaultPortTrailingSlashAndFragment() {
        assertEquals("https://example.org/Shows", UrlNormalizer.normalize("HTTPS://EXAMPLE.ORG:443/Shows/#lineup"));
        assertEquals("http://example.org/", UrlNormalizer.normalize("http://Example.ORG:80#top"));
        assertEquals("https://example.org/", UrlNormalizer.normalize("https://example.org/"));
    }

    @Test
    void preservesNonDefaultPortsAndRawPathAndQuery() {
        String url = "https://EXAMPLE.ORG:8443/A%2Fb/%E6%A8%82%E5%9C%98/?event=this%20week&name=A%2FB";
        String expected = "https://example.org:8443/A%2Fb/%E6%A8%82%E5%9C%98?event=this%20week&name=A%2FB";
        assertEquals(expected, UrlNormalizer.normalize(url));
        assertEquals(expected, UrlNormalizer.normalize(expected));
        assertEquals("example.org", UrlNormalizer.host(url));
    }

    @Test
    void siteGroupsSubdomainsButNotDifferentTaiwaneseCompanies() {
        assertEquals("kktix.cc", UrlNormalizer.site("https://thewalllivehouse.kktix.cc/"));
        assertEquals("kktix.cc", UrlNormalizer.site("https://vagabondfest.kktix.cc/"));
        assertEquals("legacy.com.tw", UrlNormalizer.site("https://www.legacy.com.tw/"));
        assertEquals("zepp.co.jp", UrlNormalizer.site("https://www.zepp.co.jp/hall/newtaipei"));
        assertEquals("tixcraft.com", UrlNormalizer.site("https://tixcraft.com/activity"));
        assertEquals("", UrlNormalizer.site("not a url"));
    }

    @Test
    void rejectsNonHttpRelativeAndMalformedUrls() {
        assertNull(UrlNormalizer.normalize("mailto:booking@example.org"));
        assertNull(UrlNormalizer.normalize("javascript:void(0)"));
        assertNull(UrlNormalizer.normalize("/bands/example"));
        assertNull(UrlNormalizer.normalize("//example.org/bands"));
        assertNull(UrlNormalizer.normalize("https://exa mple.org/"));
        assertNull(UrlNormalizer.normalize("http://example.org:65536/"));
        assertNull(UrlNormalizer.normalize(null));
        assertNull(UrlNormalizer.host("https:///missing-host"));
    }
}
