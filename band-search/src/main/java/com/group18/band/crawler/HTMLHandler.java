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

    private static final String MENU_AREAS = "nav, header, footer, aside, a[hreflang], [role=navigation], "
            + "[role=banner], [role=contentinfo], .navbox, .mw-editsection, #mw-navigation, #mw-panel, #footer";
    /** 登入、購物車、條款等功能頁的路徑片段。 */
    private static final Set<String> FUNCTION_SEGMENTS = Set.of(
            "login", "logout", "signin", "sign_in", "sign-in", "signup", "sign_up", "sign-up", "register", "password",
            "changelanguage", "cart", "checkout", "privacy", "privacy-policy", "terms", "terms-of-service", "tos", "cookie-policy");
    private static final Pattern LANGUAGE_SWITCH = Pattern.compile("(?:^|&)(?:lang|locale|language|uselang|variant)=");
    private static final Pattern PAGINATION = Pattern.compile("[?&](?:page|paged|p)=\\d+|/page/\\d+$");
    /** 維基百科條目以外的頁面（特殊頁面、說明、分類、檔案、討論…）。 */
    private static final Pattern WIKI_NAMESPACE = Pattern.compile("(?i)^/(?:wiki|zh(?:-[a-z]+)?)/"
            + "(?:Special|Wikipedia|WP|Project|Help|File|Image|Category|Template|Portal|Talk|User|MediaWiki|Module|Draft"
            + "|特殊|维基百科|維基百科|帮助|幫助|说明|說明|文件|檔案|档案|图像|圖像|分类|分類|模板|樣板|讨论|討論"
            + "|用户|用戶|使用者|模块|模組|主题|主題)(?:[ _]talk|讨论|討論|对话|對話)?:");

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

        // 內文的連結排前面：每個種子只爬少數子頁，選單、頁尾的連結排到最後才不會用掉名額。
        Set<String> links = new LinkedHashSet<>();
        Set<String> menuLinks = new LinkedHashSet<>();
        for (Element anchor : document.select("a[href]")) {
            String normalized = UrlNormalizer.normalize(anchor.absUrl("href"));
            if (normalized != null) {
                (anchor.closest(MENU_AREAS) == null ? links : menuLinks).add(normalized);
            }
        }
        links.addAll(menuLinks);
        return new PageContent(UrlNormalizer.normalize(url), document.title(),
                bodyText(document.body()), List.copyOf(links));
    }

    /** 網頁自己宣告的正式網址（link rel=canonical）；沒有宣告時為 null。重新導向來的頁面會指到真正的那一頁。 */
    static String canonicalUrl(String url, String html) {
        Element link = Jsoup.parse(html, url).selectFirst("link[rel=canonical][href]");
        return link == null ? null : UrlNormalizer.normalize(link.absUrl("href"));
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

    private static boolean isFunctionPage(URI uri) {
        String path = uri.getPath();
        for (String segment : path.toLowerCase(Locale.ROOT).split("/")) {
            if (FUNCTION_SEGMENTS.contains(segment)) {
                return true;
            }
        }
        String query = uri.getRawQuery();
        if (query != null && LANGUAGE_SWITCH.matcher(query).find()) {
            return true;
        }
        return uri.getHost().toLowerCase(Locale.ROOT).endsWith(".wikipedia.org")
                && (path.startsWith("/w/") || WIKI_NAMESPACE.matcher(path).find());
    }

    /**
     * 過濾後的子連結（排除 null、二進位檔、登入等功能頁；sameHostOnly 時只留同 host）。
     * 列表的第 2、3 頁等分頁排在最後，先讀各篇內容。
     */
    public List<String> getSubLinks(PageContent page, String rootHost, boolean sameHostOnly) {
        List<String> links = new ArrayList<>();
        List<String> paginated = new ArrayList<>();
        for (String link : page.links()) {
            URI uri = UrlNormalizer.httpUri(link);
            if (uri == null || (sameHostOnly && !uri.getHost().equalsIgnoreCase(rootHost))
                    || isFunctionPage(uri)) {
                continue;
            }
            String path = uri.getPath();
            int dot = path.lastIndexOf('.');
            if (dot > path.lastIndexOf('/') && BINARY_EXTENSIONS.contains(path.substring(dot + 1).toLowerCase(Locale.ROOT))) {
                continue;
            }
            (PAGINATION.matcher(link).find() ? paginated : links).add(link);
        }
        links.addAll(paginated);
        return List.copyOf(links);
    }
}
