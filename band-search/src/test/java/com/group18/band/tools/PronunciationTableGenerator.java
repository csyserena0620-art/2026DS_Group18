package com.group18.band.tools;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 從 Unicode 官方的 Unihan_Readings.txt 產生讀音表 src/main/resources/pronunciations.tsv（見 query/Pronunciation.java）。
 *
 * <p>平常的建置不會執行。要重新產生時，先從 https://www.unicode.org/Public/UCD/latest/ucd/Unihan.zip 解壓縮，再執行：
 * <pre>
 * .\mvnw.cmd test "-Dtest=PronunciationTableGenerator" "-DunihanReadings=路徑\Unihan_Readings.txt" "-Dsurefire.failIfNoSpecifiedTests=false"
 * </pre>
 */
class PronunciationTableGenerator {

    private static final Path OUTPUT = Path.of("src/main/resources/pronunciations.tsv");
    /** 常用讀音的欄位；多音字（例如「茄」jiā、qié）每個讀音都保留。 */
    private static final Set<String> FIELDS = Set.of("kMandarin", "kHanyuPinlu", "kTGHZ2013");
    private static final Pattern SYLLABLE = Pattern.compile("[\\p{L}\\p{M}]+");
    private static final String TONE_MARKS = "\u0304\u0301\u030C\u0300";

    @Test
    @EnabledIfSystemProperty(named = "unihanReadings", matches = ".+")
    void generate() throws IOException {
        Map<String, Set<String>> charsByReading = new TreeMap<>();
        for (String line : Files.readAllLines(Path.of(System.getProperty("unihanReadings")), StandardCharsets.UTF_8)) {
            String[] columns = line.split("\t");
            if (columns.length < 3 || !FIELDS.contains(columns[1])) {
                continue;
            }
            int codePoint = Integer.parseInt(columns[0].substring(2), 16);
            if (codePoint < 0x4E00 || codePoint > 0x9FFF) {
                continue;
            }
            Matcher syllables = SYLLABLE.matcher(columns[2]);
            while (syllables.find()) {
                charsByReading.computeIfAbsent(numbered(syllables.group()), r -> new LinkedHashSet<>())
                        .add(Character.toString(codePoint));
            }
        }
        List<String> lines = new ArrayList<>();
        lines.add("# 中文字的讀音：拼音＋聲調（5 為輕聲，ü 寫成 v）<TAB>唸這個音的字。多音字會出現在多行。");
        lines.add("# 來源：Unicode Unihan Database 的 kMandarin、kHanyuPinlu、kTGHZ2013（© Unicode, Inc.，https://www.unicode.org/terms_of_use.html）");
        lines.add("# 由 src/test/java/com/group18/band/tools/PronunciationTableGenerator.java 產生，請勿手動修改。");
        charsByReading.forEach((reading, chars) -> lines.add(reading + "\t" + String.join("", chars)));
        Files.write(OUTPUT, lines, StandardCharsets.UTF_8);
    }

    /** fēi → fei1、lǜ → lv4、de → de5。 */
    static String numbered(String pinyin) {
        StringBuilder letters = new StringBuilder();
        int tone = 5;
        for (char c : Normalizer.normalize(pinyin, Normalizer.Form.NFD).toCharArray()) {
            int mark = TONE_MARKS.indexOf(c);
            if (mark >= 0) {
                tone = mark + 1;
            } else if (c == '\u0308') {
                letters.setCharAt(letters.length() - 1, 'v');
            } else if (Character.isLetter(c)) {
                letters.append(c);
            }
        }
        return letters.toString() + tone;
    }
}
