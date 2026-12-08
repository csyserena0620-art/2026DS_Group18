package com.group18.band.crawler;

import org.junit.jupiter.api.Test;

import java.net.URI;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RobotsRulesTest {

    @Test
    void selectsAndMergesMatchingAgentGroupsAndUsesLongestRule() {
        RobotsRules rules = RobotsRules.parse("""
                User-agent: *
                Disallow: /
                User-agent: Group18-BandSearch
                Disallow: /private
                Allow: /private/events
                User-agent: group18-bandsearch
                Disallow: /drafts
                """, "Group18-BandSearch/1.0 (course project)");
        assertTrue(rules.allows(URI.create("https://example.org/")));
        assertFalse(rules.allows(URI.create("https://example.org/private")));
        assertTrue(rules.allows(URI.create("https://example.org/private/events/latest")));
        assertFalse(rules.allows(URI.create("https://example.org/drafts")));
    }

    @Test
    void matchesWildcardsEndAnchorsQueryAndNormalizedEncoding() {
        RobotsRules rules = RobotsRules.parse("""
                User-agent: *
                Disallow: /*.pdf$
                Disallow: /活動?q=private
                Disallow: /download
                Allow: /download
                Disallow: /%7Eband/drafts
                """, "BandCourse");
        assertFalse(rules.allows(URI.create("https://example.org/docs/lineup.pdf")));
        assertTrue(rules.allows(URI.create("https://example.org/docs/lineup.pdf?view=public")));
        assertFalse(rules.allows(URI.create("https://example.org/%e6%b4%bb%e5%8b%95?q=private")));
        assertTrue(rules.allows(URI.create("https://example.org/download")));
        assertFalse(rules.allows(URI.create("https://example.org/~band/drafts")));
    }
}
