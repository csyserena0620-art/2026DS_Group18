package com.group18.band.query;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 樂團別名字典（classpath 上的 {@value #RESOURCE}）。負責人：C
 *
 * <p>每組第一個詞是標準名，其餘是別名，例如「落日飛車、落日飞车、Sunset Rollercoaster」。
 * 這些組別會併入 {@link SynonymTable#defaults()}：查詢「Sunset Rollercoaster」會變成關鍵字「落日飛車」，
 * 計分時網頁裡的中文名、簡體名、英文名都算命中同一個樂團。
 */
public final class BandAliases {

    static final String RESOURCE = "/band-aliases.tsv";

    private BandAliases() {
    }

    /** 讀取預設字典；檔案不存在時回傳空清單（只是少了別名，不影響搜尋）。 */
    public static List<List<String>> load() {
        try (InputStream in = BandAliases.class.getResourceAsStream(RESOURCE)) {
            return in == null ? List.of() : parse(in);
        } catch (IOException e) {
            throw new UncheckedIOException("無法讀取樂團別名字典 " + RESOURCE, e);
        }
    }

    /** 每行以 TAB 分隔；空白行與 # 開頭的註解行略過，只有一個詞的行也略過（沒有別名）。 */
    static List<List<String>> parse(InputStream in) throws IOException {
        List<List<String>> groups = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.strip().startsWith("#")) {
                    continue;
                }
                List<String> group = new ArrayList<>();
                for (String term : line.split("\t")) {
                    if (!term.isBlank()) {
                        group.add(term.strip());
                    }
                }
                if (group.size() >= 2) {
                    groups.add(List.copyOf(group));
                }
            }
        }
        return List.copyOf(groups);
    }
}
