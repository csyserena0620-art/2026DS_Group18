package com.group18.band.crawler;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 依 robots.txt 的使用者代理與最長路徑比對規則判斷是否允許。 */
final class RobotsRules {

    private record Rule(boolean allow, String pattern) {
    }

    private final List<Rule> rules;
    private RobotsRules(List<Rule> rules) {
        this.rules = rules;
    }

    static RobotsRules allowAll() {
        return new RobotsRules(List.of());
    }

    static RobotsRules parse(String text, String userAgent) {
        String product = userAgent.split("[/\\s]", 2)[0].toLowerCase(Locale.ROOT);
        List<Rule> specific = new ArrayList<>();
        List<Rule> wildcard = new ArrayList<>();
        List<String> agents = new ArrayList<>();
        boolean hasRules = false;
        boolean hasSpecificGroup = false;

        for (String line : text.replaceFirst("^\\uFEFF", "").split("\\R")) {
            int comment = line.indexOf('#');
            String[] parts = (comment >= 0 ? line.substring(0, comment) : line).split(":", 2);
            if (parts.length != 2) {
                continue;
            }
            String value = parts[1].strip();
            switch (parts[0].strip().toLowerCase(Locale.ROOT)) {
                case "user-agent" -> {
                    if (hasRules) {
                        agents.clear();
                        hasRules = false;
                    }
                    String agent = value.toLowerCase(Locale.ROOT);
                    agents.add(agent);
                    hasSpecificGroup |= agent.equals(product);
                }
                case "allow", "disallow" -> {
                    if (agents.isEmpty()) {
                        continue;
                    }
                    hasRules = true;
                    if (value.startsWith("/")) {
                        Rule rule = new Rule(parts[0].strip().equalsIgnoreCase("allow"), comparisonForm(value));
                        if (agents.contains(product)) {
                            specific.add(rule);
                        } else if (agents.contains("*")) {
                            wildcard.add(rule);
                        }
                    }
                }
                default -> { }
            }
        }
        return new RobotsRules(hasSpecificGroup ? specific : wildcard);
    }

    boolean allows(URI url) {
        String path = url.getRawPath().isEmpty() ? "/" : url.getRawPath();
        if (url.getRawQuery() != null) {
            path += "?" + url.getRawQuery();
        }
        path = comparisonForm(path);
        Rule best = null;
        for (Rule rule : rules) {
            if ((best == null || rule.pattern().length() > best.pattern().length()
                    || (rule.pattern().length() == best.pattern().length() && rule.allow()))
                    && matches(path, rule.pattern())) {
                best = rule;
            }
        }
        return best == null || best.allow();
    }

    private static boolean matches(String path, String rule) {
        boolean exact = rule.endsWith("$");
        String pattern = exact ? rule.substring(0, rule.length() - 1) : rule;
        int pathIndex = 0;
        int ruleIndex = 0;
        int lastWildcard = -1;
        int wildcardEnd = 0;

        while (pathIndex < path.length()) {
            if (ruleIndex == pattern.length() && !exact) {
                return true;
            }
            if (ruleIndex < pattern.length() && pattern.charAt(ruleIndex) == '*') {
                lastWildcard = ruleIndex++;
                wildcardEnd = pathIndex;
            } else if (ruleIndex < pattern.length() && pattern.charAt(ruleIndex) == path.charAt(pathIndex)) {
                ruleIndex++;
                pathIndex++;
            } else if (lastWildcard >= 0) {
                ruleIndex = lastWildcard + 1;
                pathIndex = ++wildcardEnd;
            } else {
                return false;
            }
        }
        while (ruleIndex < pattern.length() && pattern.charAt(ruleIndex) == '*') {
            ruleIndex++;
        }
        return ruleIndex == pattern.length();
    }

    /** 統一非 ASCII 字元與百分比編碼，僅解碼 RFC 3986 的非保留字元。 */
    private static String comparisonForm(String input) {
        StringBuilder result = new StringBuilder(input.length());
        for (int index = 0; index < input.length(); ) {
            int codePoint = input.codePointAt(index);
            if (codePoint == '%' && index + 2 < input.length()) {
                int high = Character.digit(input.charAt(index + 1), 16);
                int low = Character.digit(input.charAt(index + 2), 16);
                if (high >= 0 && low >= 0) {
                    int value = high * 16 + low;
                    String unreserved = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~";
                    if (unreserved.indexOf(value) >= 0) {
                        result.append((char) value);
                    } else {
                        result.append(input.substring(index, index + 3).toUpperCase(Locale.ROOT));
                    }
                    index += 3;
                    continue;
                }
            }
            if (codePoint > 127) {
                byte[] bytes = Character.toString(codePoint).getBytes(StandardCharsets.UTF_8);
                for (byte value : bytes) {
                    result.append('%').append(Character.toUpperCase(Character.forDigit((value & 0xff) >>> 4, 16)))
                            .append(Character.toUpperCase(Character.forDigit(value & 0xf, 16)));
                }
            } else {
                result.append((char) codePoint);
            }
            index += Character.charCount(codePoint);
        }
        return result.toString();
    }
}
