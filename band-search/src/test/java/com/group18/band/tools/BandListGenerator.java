package com.group18.band.tools;

import com.group18.band.query.TextNormalizer;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 從維基百科「臺灣樂團列表」的快照產生拼字修正用的樂團名單 src/main/resources/band-names.txt。
 *
 * <p>不在查詢時連網爬維基：名單產生一次後 commit 進 repo，由 {@code KnownBands} 載入。
 * 平常的建置不會執行（類別名稱不符合 Surefire 的預設測試名稱，而且需要系統屬性）；要重新產生時執行：
 * <pre>
 * .\mvnw.cmd test "-Dtest=BandListGenerator" "-DgenerateBandList=true" "-Dsurefire.failIfNoSpecifiedTests=false"
 * </pre>
 *
 * <p>篩選規則：只取表格中「成立日期」欄是年份或「未知」的列（其餘是前一團的成員換行）的第一欄；
 * 「/」分開的視為兩個名稱，第一欄內另起一段的文字（例如「Tizzy Bac」下的「鐵之貝克」）也是名稱；
 * 去掉括號說明（「F.I.R.（飛兒樂團）」→ F.I.R.）與方括號；排除 1 個字、純數字與重複的名稱；保留英文名。
 */
class BandListGenerator {

    static final Path SNAPSHOT = Path.of("src/main/resources/fixtures/wiki-taiwan-bands.html");
    static final Path OUTPUT = Path.of("src/main/resources/band-names.txt");
    static final String SOURCE_URL = "https://zh.wikipedia.org/zh-tw/台灣樂團列表";
    static final String SNAPSHOT_DATE = "2026-12-09";

    private static final Pattern YEAR = Pattern.compile("\\d{4}|未知");
    private static final Pattern PARENTHESES = Pattern.compile("[(（][^()（）]*[)）]");
    private static final Pattern DIGITS = Pattern.compile("\\d+");

    @Test
    @EnabledIfSystemProperty(named = "generateBandList", matches = "true")
    void generate() throws IOException {
        List<String> names = extract(Jsoup.parse(SNAPSHOT.toFile(), "UTF-8"));
        List<String> lines = new ArrayList<>();
        lines.add("# 拼字修正用的台灣樂團名單，一行一個名稱（不併入同義詞表）。");
        lines.add("# 來源：" + SOURCE_URL + "（快照 " + SNAPSHOT.toString().replace('\\', '/') + "，擷取日期 "
                + SNAPSHOT_DATE + "）");
        lines.add("# 產生日期：" + LocalDate.now() + "；由 src/test/java/com/group18/band/tools/BandListGenerator.java 產生，請勿手動修改。");
        lines.addAll(names);
        Files.write(OUTPUT, lines, StandardCharsets.UTF_8);
    }

    /** 依篩選規則取出樂團名，順序與表格相同。 */
    static List<String> extract(Document document) {
        Set<String> seen = new LinkedHashSet<>();
        List<String> names = new ArrayList<>();
        for (Element row : document.select("table tr")) {
            Elements cells = row.select("> td");
            if (cells.size() < 2 || !YEAR.matcher(cells.get(1).text()).find()) {
                continue;
            }
            for (String raw : rawNames(cells.get(0))) {
                for (String part : raw.split("/")) {
                    String name = clean(part);
                    if (isValid(name) && seen.add(TextNormalizer.normalize(name))) {
                        names.add(name);
                    }
                }
            }
        }
        return names;
    }

    /** 第一欄的名稱：本身的文字，加上另起一段（&lt;p&gt;）的別名。 */
    private static List<String> rawNames(Element cell) {
        Element copy = cell.clone();
        List<String> names = new ArrayList<>();
        Elements paragraphs = copy.select("p");
        paragraphs.remove();
        names.add(copy.text());
        for (Element paragraph : paragraphs) {
            names.add(paragraph.text());
        }
        return names;
    }

    /** 去掉括號說明、方括號與前後的空白和底線。 */
    static String clean(String name) {
        String cleaned = name;
        String previous;
        do {
            previous = cleaned;
            cleaned = PARENTHESES.matcher(cleaned).replaceAll("");
        } while (!cleaned.equals(previous));
        cleaned = cleaned.replace("[", "").replace("]", "");
        return cleaned.replaceAll("^[\\s_]+|[\\s_]+$", "");
    }

    static boolean isValid(String name) {
        return name.codePointCount(0, name.length()) > 1 && !DIGITS.matcher(name).matches();
    }
}
