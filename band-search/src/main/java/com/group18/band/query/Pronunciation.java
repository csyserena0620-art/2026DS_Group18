package com.group18.band.query;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 中文字的讀音，以及兩個詞聽起來像不像。負責人：C
 *
 * <p>注音輸入法選錯字時，字形完全不同但讀音相同（告五人 → 搞舞人），用「錯幾個字」的編輯距離看不出來。
 * 這裡逐字比較讀音：
 * <ul>
 *   <li>同一個字或完全同音：{@code 0}；只有聲調不同（旦 dàn／單 dān）：{@value #TONE_ONLY}；</li>
 *   <li>容易混淆的相近音（ㄓㄗ、ㄔㄘ、ㄕㄙ、ㄋㄌ、ㄖㄌ、ㄈㄏ、ㄣㄥ、ㄢㄤ）：{@value #SIMILAR}；</li>
 *   <li>其他：{@value #DIFFERENT}，超過任何門檻，等於不像。</li>
 * </ul>
 * 多音字取最接近的讀音。讀音表在 classpath 的 {@value #TABLE}，不連網。
 */
public final class Pronunciation {

    static final String TABLE = "/pronunciations.tsv";

    static final int TONE_ONLY = 1;
    static final int SIMILAR = 2;
    static final int DIFFERENT = 5;

    /** 一個詞最多列出幾種拼音（多音字的組合）。 */
    private static final int MAX_SPELLINGS = 32;

    /** ㄈ、ㄏ不分：hu＋韻母 → f＋韻母。 */
    private static final Map<String, String> H_AS_F = Map.of("hu", "fu", "hua", "fa", "huan", "fan", "huang", "fang",
            "hui", "fei", "hun", "fen", "hong", "feng", "huo", "fo");

    private static final Map<Integer, List<String>> READINGS = load();

    private Pronunciation() {
    }

    private static Map<Integer, List<String>> load() {
        Map<Integer, List<String>> readings = new HashMap<>();
        try (InputStream in = Pronunciation.class.getResourceAsStream(TABLE)) {
            if (in == null) {
                throw new IOException("找不到讀音表 " + TABLE);
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                int tab = line.indexOf('\t');
                if (line.startsWith("#") || tab < 0) {
                    continue;
                }
                String reading = line.substring(0, tab);
                line.substring(tab + 1).codePoints()
                        .forEach(cp -> readings.computeIfAbsent(cp, c -> new ArrayList<>(1)).add(reading));
            }
        } catch (IOException e) {
            throw new UncheckedIOException("無法讀取讀音表 " + TABLE, e);
        }
        return readings;
    }

    /**
     * 兩個詞的讀音差多少；0 表示完全同音。空白不算。
     *
     * @return 不夠像時回傳 -1。字數不同、中文字少於 2 個的一律不像；
     *         2 個字最多差一個聲調，3 個字最多差 3，4 個字以上最多差 4（都不允許有任何一個字唸起來完全不同）
     */
    public static int distance(String a, String b) {
        int[] s = units(a);
        int[] t = units(b);
        long han = Arrays.stream(s).filter(READINGS::containsKey).count();
        if (s.length != t.length || han < 2) {
            return -1;
        }
        int max = s.length == 2 ? TONE_ONLY : Math.min(s.length, DIFFERENT - 1);
        int total = 0;
        for (int i = 0; i < s.length; i++) {
            total += unitDistance(s[i], t[i]);
            if (total > max) {
                return -1;
            }
        }
        return total;
    }

    private static int[] units(String text) {
        return TextNormalizer.normalize(text).codePoints().filter(cp -> !Character.isWhitespace(cp)).toArray();
    }

    private static int unitDistance(int a, int b) {
        if (a == b) {
            return 0;
        }
        int best = DIFFERENT;
        for (String x : READINGS.getOrDefault(a, List.of())) {
            for (String y : READINGS.getOrDefault(b, List.of())) {
                if (x.equals(y)) {
                    return 0;
                }
                if (syllable(x).equals(syllable(y))) {
                    best = TONE_ONLY;
                } else if (best > SIMILAR && blurred(syllable(x)).equals(blurred(syllable(y)))) {
                    best = SIMILAR;
                }
            }
        }
        return best;
    }

    /** 去掉聲調：fei1 → fei。 */
    private static String syllable(String reading) {
        return reading.substring(0, reading.length() - 1);
    }

    /** 把容易混淆的聲母與韻母寫成同一個，例如 zheng、zeng、zen 都是 zen。 */
    static String blurred(String syllable) {
        String s = H_AS_F.getOrDefault(syllable, syllable);
        if (s.startsWith("zh") || s.startsWith("ch") || s.startsWith("sh")) {
            s = s.charAt(0) + s.substring(2);
        } else if (s.startsWith("n") || s.startsWith("r")) {
            s = "l" + s.substring(1);
        }
        return s.endsWith("ang") || s.endsWith("eng") || s.endsWith("ing") ? s.substring(0, s.length() - 1) : s;
    }

    /** 整個詞不含聲調的拼音，例如「茄子蛋」→ qiezidan、jiazidan（多音字）；含有不是中文的字時為空。 */
    static Set<String> spellings(String text) {
        Set<String> spellings = Set.of("");
        for (int unit : units(text)) {
            Set<String> next = new LinkedHashSet<>();
            for (String prefix : spellings) {
                for (String reading : READINGS.getOrDefault(unit, List.of())) {
                    if (next.size() < MAX_SPELLINGS) {
                        next.add(prefix + syllable(reading));
                    }
                }
            }
            spellings = next;
        }
        return spellings;
    }
}
