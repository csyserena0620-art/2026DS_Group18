package com.group18.band.query;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 已知的演藝人員（classpath 上的 {@value #RESOURCE}）：演員、主持人等，不是樂團或歌手。負責人：C
 *
 * <p>每組第一個是目前使用的名字，其餘是舊藝名，例如「郁方、郁芳」；別名會併入 {@link SynonymTable#defaults()}。
 * 和樂團名單分開，是因為搜尋方向不同：這些人要找演藝頁面，用「音樂」去找只會找到別人的演唱會。
 */
public final class KnownEntertainers {

    static final String RESOURCE = "/entertainers.tsv";

    private static final List<List<String>> GROUPS = load();
    private static final Set<String> NAMES = GROUPS.stream().flatMap(List::stream)
            .map(TextNormalizer::normalize).collect(Collectors.toUnmodifiableSet());

    private KnownEntertainers() {
    }

    /** 每個人的所有名字。 */
    static List<List<String>> groups() {
        return GROUPS;
    }

    /** 這個名字（任何寫法）是不是已知的演藝人員。 */
    public static boolean isKnown(String name) {
        return NAMES.contains(TextNormalizer.normalize(name));
    }

    /** 檔案不存在時為空（只是少了名單，不影響搜尋）。 */
    private static List<List<String>> load() {
        try (InputStream in = KnownEntertainers.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                return List.of();
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            return reader.lines()
                    .filter(line -> !line.isBlank() && !line.strip().startsWith("#"))
                    .map(line -> Arrays.stream(line.split("\t")).map(String::strip).filter(s -> !s.isEmpty()).toList())
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("無法讀取演藝人員名單 " + RESOURCE, e);
        }
    }
}
