package com.group18.band.model;

import java.util.List;

/**
 * 解析後的查詢。負責人：A（合約，凍結）
 *
 * @param raw      使用者原始輸入
 * @param keywords 已依 OrderedList 規則排序（weight 遞減、同權重依 text 遞增），且無重複
 */
public record ParsedQuery(String raw, List<Keyword> keywords) {
}
