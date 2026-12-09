package com.group18.band.crawler;

import com.group18.band.model.PageContent;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 取得 HTML、解析標籤與正文、擷取子連結。負責人：B
 */
public final class HTMLHandler {

    private static final Set<String> BINARY_EXTENSIONS = Set.of(
            "pdf", "jpg", "jpeg", "png", "gif", "zip", "mp3", "mp4");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);

    private final HtmlFetcher fetcher;

    public HTMLHandler(HtmlFetcher fetcher) {
        this.fetcher = fetcher;
    }

    /** 委派給 fetcher 取得原始 HTML。 */
    public String getHTML(String url) throws FetchException {
        return fetcher.fetch(url);
    }

    /** 以 jsoup 解析，再用 TagStack 迭代走訪 DOM 擷取正文、標題與連結。 */
    public PageContent parseTags(String url, String html) {
        Document document = Jsoup.parse(html, url);
        document.select("script, style, noscript, template").remove();

        Set<String> links = new LinkedHashSet<>();
        for (Element anchor : document.select("a[href]")) {
            String normalized = UrlNormalizer.normalize(anchor.absUrl("href"));
            if (normalized != null) {
                links.add(normalized);
            }
        }
        return new PageContent(UrlNormalizer.normalize(url), document.title(),
                bodyText(document.body()), List.copyOf(links));
    }

    private static String bodyText(Element body) {
        StringBuilder text = new StringBuilder();
        TagStack ancestors = new TagStack();
        Node node = body;
        while (node != null) {
            appendBoundary(node, text);
            if (node instanceof TextNode textNode) {
                text.append(textNode.getWholeText());
            }

            if (node.childNodeSize() > 0) {
                ancestors.pushNode(node);
                node = node.childNode(0);
                continue;
            }
            // 當這一層沒有下一個節點時，沿堆疊回到最近仍有兄弟節點的祖先。
            while (node.nextSibling() == null && !ancestors.isEmpty()) {
                appendBoundary(node, text);
                node = ancestors.popNode();
            }
            appendBoundary(node, text);
            node = node == body ? null : node.nextSibling();
        }
        return WHITESPACE.matcher(text).replaceAll(" ").strip();
    }

    private static void appendBoundary(Node node, StringBuilder text) {
        if (node instanceof Element element && (element.isBlock() || element.normalName().equals("br"))) {
            text.append(' ');
        }
    }

    /** 過濾後的子連結（排除 null、二進位檔；sameHostOnly 時只留同 host）。 */
    public List<String> getSubLinks(PageContent page, String rootHost, boolean sameHostOnly) {
        List<String> links = new ArrayList<>();
        for (String link : page.links()) {
            URI uri = UrlNormalizer.httpUri(link);
            if (uri == null || (sameHostOnly && !uri.getHost().equalsIgnoreCase(rootHost))) {
                continue;
            }
            String path = uri.getPath();
            int dot = path.lastIndexOf('.');
            if (dot > path.lastIndexOf('/') && BINARY_EXTENSIONS.contains(path.substring(dot + 1).toLowerCase(Locale.ROOT))) {
                continue;
            }
            links.add(link);
        }
        return List.copyOf(links);
    }
}
