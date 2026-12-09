package com.group18.band.crawler;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * 從 classpath 讀取 HTML 快照；目錄內的 index.json 格式為 { "正規化網址": "檔名.html" }。負責人：C
 */
public final class FixtureFetcher implements HtmlFetcher {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final TypeReference<Map<String, String>> INDEX_TYPE = new TypeReference<>() {};

    private final String resourcePrefix;
    private Map<String, String> index;

    public FixtureFetcher(String classpathDir) {
        String directory = classpathDir.replaceAll("^/+|/+$", "");
        resourcePrefix = directory.isEmpty() ? "/" : "/" + directory + "/";
    }

    @Override
    public String fetch(String url) throws FetchException {
        String filename = url == null ? null : loadIndex().get(url);
        if (filename == null) {
            throw new FetchException("找不到網址的 HTML 快照：" + url);
        }

        String resource = resourcePrefix + filename;
        try (InputStream html = openResource(resource)) {
            return new String(html.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new FetchException("無法讀取 HTML 快照：" + resource, e);
        }
    }

    private synchronized Map<String, String> loadIndex() throws FetchException {
        if (index == null) {
            String resource = resourcePrefix + "index.json";
            Map<String, String> entries;
            try (InputStream json = openResource(resource)) {
                entries = JSON.readValue(json, INDEX_TYPE);
            } catch (IOException | JacksonException e) {
                throw new FetchException("無法讀取快照索引：" + resource, e);
            }
            if (entries == null || entries.containsValue(null)) {
                throw new FetchException("快照索引必須是網址與檔名的對照表：" + resource);
            }
            index = Map.copyOf(entries);
        }
        return index;
    }

    private static InputStream openResource(String resource) throws FetchException {
        InputStream stream = FixtureFetcher.class.getResourceAsStream(resource);
        if (stream == null) {
            throw new FetchException("找不到快照資源：" + resource);
        }
        return stream;
    }
}
