package com.group18.band.query;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 拼字修正用的已知樂團名稱：別名字典（{@link BandAliases}）的所有寫法，加上台灣樂團列表
 * （classpath 上的 {@value #BAND_NAMES}，一行一個名稱）。負責人：C
 *
 * <p>樂團列表只用來修正拼字，不併入 {@link SynonymTable}：列表裡的名稱沒有別名可以合併。
 * 列表由測試目錄的 BandListGenerator 從維基百科「臺灣樂團列表」的快照產生，不在查詢時連網。
 */
public final class KnownBands {

    static final String BAND_NAMES = "/band-names.txt";
    static final String SINGER_NAMES = "/singer-names.txt";

    private KnownBands() {
    }

    /** 預設的已知名稱：名稱（任何寫法）→ 標準名。 */
    public static Map<String, String> load() {
        return load(BAND_NAMES);
    }

    /** 華語歌手（{@value #SINGER_NAMES}）；名單很長，只適合用讀音比對。檔案不存在時為空。 */
    public static List<String> singers() {
        try (InputStream in = KnownBands.class.getResourceAsStream(SINGER_NAMES)) {
            return in == null ? List.of() : parseNames(in);
        } catch (IOException e) {
            throw new UncheckedIOException("無法讀取歌手名單 " + SINGER_NAMES, e);
        }
    }

    /** @param resource classpath 上的樂團名單；不存在時只用別名字典 */
    static Map<String, String> load(String resource) {
        try (InputStream in = KnownBands.class.getResourceAsStream(resource)) {
            return merge(BandAliases.load(), in == null ? List.of() : parseNames(in));
        } catch (IOException e) {
            throw new UncheckedIOException("無法讀取樂團名單 " + resource, e);
        }
    }

    /**
     * 合併兩個來源：別名組的每個寫法都對應到該組的標準名（第一個詞）；樂團列表的名稱對應到自己。
     * 同一個名稱（正規化後）在兩邊都有時以別名字典為準，例如列表裡的「五月天」仍對應到別名組的標準名。
     */
    static Map<String, String> merge(List<List<String>> aliasGroups, List<String> bandNames) {
        Map<String, String> names = new LinkedHashMap<>();
        Map<String, String> seen = new LinkedHashMap<>();
        for (List<String> group : aliasGroups) {
            String canonical = group.get(0);
            for (String name : group) {
                if (seen.putIfAbsent(TextNormalizer.normalize(name), canonical) == null) {
                    names.put(name, canonical);
                }
            }
        }
        for (String name : bandNames) {
            if (seen.putIfAbsent(TextNormalizer.normalize(name), name) == null) {
                names.put(name, name);
            }
        }
        return names;
    }

    /** 一行一個名稱；空白行與 # 開頭的註解行略過。 */
    static List<String> parseNames(InputStream in) throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            return reader.lines()
                    .map(String::strip)
                    .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                    .toList();
        }
    }
}
