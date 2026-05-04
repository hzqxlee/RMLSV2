package com.rms.common;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * MyBatis 返回 {@code List<Map<String,Object>>} 时，Map 的 key 就是 JDBC 列标签（带下划线），
 * 不受 {@code mapUnderscoreToCamelCase} 影响。这个工具把 snake_case 的 Map key 转成 camelCase，
 * 统一前后端约定。
 */
public final class MapUtils {
    private MapUtils() {}

    public static List<Map<String, Object>> toCamelKeys(List<Map<String, Object>> rows) {
        if (rows == null) return List.of();
        List<Map<String, Object>> out = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            Map<String, Object> converted = new LinkedHashMap<>(row.size());
            for (Map.Entry<String, Object> e : row.entrySet()) {
                converted.put(snakeToCamel(e.getKey()), e.getValue());
            }
            out.add(converted);
        }
        return out;
    }

    public static String snakeToCamel(String s) {
        if (s == null || s.isEmpty() || s.indexOf('_') < 0) return s == null ? null : s.toLowerCase();
        StringBuilder sb = new StringBuilder(s.length());
        boolean upperNext = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '_') { upperNext = true; continue; }
            char lower = Character.toLowerCase(ch);
            sb.append(upperNext ? Character.toUpperCase(lower) : lower);
            upperNext = false;
        }
        return sb.toString();
    }
}
