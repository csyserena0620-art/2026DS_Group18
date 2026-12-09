package com.group18.band.crawler;

import org.jsoup.Connection;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.Properties;

@Disabled("種子網址調查會連線，請在本機手動執行 main")
class SeedProbe {

    @Test
    void probeSeeds() throws IOException {
        main(new String[0]);
    }

    public static void main(String[] args) throws IOException {
        Properties properties = new Properties();
        try (InputStream config = SeedProbe.class.getResourceAsStream("/application.properties")) {
            properties.load(config);
        }
        CrawlHttp http = new CrawlHttp(
                Integer.parseInt(properties.getProperty("band.crawl.timeout-ms")),
                properties.getProperty("band.crawl.user-agent"),
                Long.parseLong(properties.getProperty("band.crawl.delay-ms")));

        String[] seeds = properties.getProperty("band.seeds").split(",");
        for (int index = 0; index < seeds.length; index++) {
            printStats(index + 1, URI.create(seeds[index].strip()), http);
        }
    }

    private static void printStats(int number, URI seed, CrawlHttp http) {
        String status = "—";
        String length = "—";
        String javaScript = "未判定";
        String robots = "允許";

        try {
            Connection.Response response = http.get(seed);
            status = Integer.toString(response.statusCode());
            if (CrawlHttp.isSuccess(response.statusCode()) && CrawlHttp.isHtml(response.contentType())) {
                Document document = response.parse();
                boolean hasScripts = !document.select("script").isEmpty();
                document.select("script, style, noscript, template").remove();
                String text = document.body().text();
                int count = text.codePointCount(0, text.length());
                length = Integer.toString(count);
                javaScript = count >= 100 ? "已有正文" : hasScripts ? "疑似需要" : "正文偏少";
            } else {
                response.bodyStream().close();
            }
        } catch (CrawlHttp.RobotsException exception) {
            robots = exception.denied ? "禁止" : "未確認";
        } catch (IOException | IllegalArgumentException exception) {
            status = exception.getClass().getSimpleName();
        }
        System.out.printf("| %02d | %s | %s | %s | %s | %s |%n",
                number, seed, status, length, javaScript, robots);
    }
}
