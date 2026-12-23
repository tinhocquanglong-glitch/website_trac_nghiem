package com.tttn.webthitracnghiem.service;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Keeps the small HTML subset produced by the lesson editor, including scientific symbols, formulas, and images. */
public final class LessonPlanContentSanitizer {
    private static final Pattern BLOCKED = Pattern.compile(
            "(?is)<(script|style|iframe|object|embed|form|svg|math)[^>]*>.*?</\\1>");
    private static final Pattern TAG = Pattern.compile("(?is)<(/?)([a-z0-9]+)([^>]*)>");
    private static final Pattern FONT_SIZE = Pattern.compile(
            "(?i)\\bsize\\s*=\\s*['\"]?(7[0-2]|[1-6][0-9]|[1-9])['\"]?");
    private static final Pattern SRC_ATTR = Pattern.compile("(?i)\\bsrc\\s*=\\s*['\"]([^'\"]*)['\"]");

    private LessonPlanContentSanitizer() {
    }

    public static String sanitize(String value) {
        if (value == null || value.trim().isEmpty()) return null;
        String input = BLOCKED.matcher(normalizeUnicode(value)).replaceAll("")
                .replaceAll("(?i)javascript\\s*:", "");
        Matcher matcher = TAG.matcher(input);
        StringBuffer output = new StringBuffer();
        while (matcher.find()) {
            String tag = matcher.group(2).toLowerCase(Locale.ROOT);
            String replacement = "";
            if (isAllowed(tag)) {
                if ("br".equals(tag)) {
                    replacement = "<br>";
                } else if ("font".equals(tag)) {
                    Matcher size = FONT_SIZE.matcher(matcher.group(3));
                    replacement = size.find()
                            ? "<font size=\"" + size.group(1) + "\">"
                            : "<span>";
                    if (!matcher.group(1).isEmpty()) replacement = "</font>";
                } else if ("span".equals(tag)) {
                    if (!matcher.group(1).isEmpty()) {
                        replacement = "</span>";
                    } else {
                        Matcher classMatcher = Pattern.compile("(?i)\\bclass\\s*=\\s*['\"]([^'\"]*)['\"]").matcher(matcher.group(3));
                        if (classMatcher.find()) {
                            String className = classMatcher.group(1).replaceAll("[^a-zA-Z0-9_\\-\\s]", "");
                            replacement = "<span class=\"" + className + "\">";
                        } else {
                            replacement = "<span>";
                        }
                    }
                } else if ("img".equals(tag)) {
                    if (matcher.group(1).isEmpty()) { // opening / void tag only
                        String attrs = matcher.group(3);
                        String src = extractSafeSrc(attrs);
                        if (src != null) {
                            String alt = extractAttribute(attrs, "alt");
                            if (alt == null || alt.isBlank()) alt = "Hình ảnh bài dạy";
                            String style = extractAttribute(attrs, "style");
                            StringBuilder imgTag = new StringBuilder("<img src=\"").append(src).append("\"");
                            imgTag.append(" class=\"img-fluid lesson-plan-img\"");
                            imgTag.append(" alt=\"").append(escapeHtmlAttr(alt)).append("\"");
                            if (style != null && !style.isBlank()) {
                                String safeStyle = sanitizeStyle(style);
                                if (!safeStyle.isBlank()) {
                                    imgTag.append(" style=\"").append(safeStyle).append("\"");
                                }
                            } else {
                                imgTag.append(" style=\"max-width: 100%; height: auto; margin: 8px 0; border-radius: 4px;\"");
                            }
                            imgTag.append(">");
                            replacement = imgTag.toString();
                        }
                    }
                } else {
                    replacement = "<" + matcher.group(1) + tag + ">";
                }
            }
            matcher.appendReplacement(output, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(output);
        return output.toString().trim();
    }

    private static String extractSafeSrc(String attrs) {
        if (attrs == null) return null;
        Matcher m = SRC_ATTR.matcher(attrs);
        if (!m.find()) return null;
        String src = m.group(1).trim();
        String lower = src.toLowerCase(Locale.ROOT);
        if (lower.startsWith("javascript:") || lower.startsWith("vbscript:") || lower.startsWith("data:text/")) {
            return null;
        }
        if (src.startsWith("/") || src.startsWith("http://") || src.startsWith("https://")
                || src.startsWith("data:image/")) {
            return src.replace("\"", "&quot;").replace("<", "").replace(">", "");
        }
        return null;
    }

    private static String extractAttribute(String attrs, String name) {
        if (attrs == null) return null;
        Pattern p = Pattern.compile("(?i)\\b" + Pattern.quote(name) + "\\s*=\\s*['\"]([^'\"]*)['\"]");
        Matcher m = p.matcher(attrs);
        return m.find() ? m.group(1).trim() : null;
    }

    private static String escapeHtmlAttr(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;")
                .replace("\"", "&quot;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    private static String sanitizeStyle(String style) {
        if (style == null) return "";
        String[] rules = style.split(";");
        StringBuilder sb = new StringBuilder();
        for (String rule : rules) {
            String[] parts = rule.split(":", 2);
            if (parts.length == 2) {
                String prop = parts[0].trim().toLowerCase(Locale.ROOT);
                String val = parts[1].trim();
                if (prop.matches("^(max-width|width|max-height|height|margin|margin-[a-z]+|border-radius|display|box-shadow|vertical-align)$")
                        && val.matches("^[a-zA-Z0-9_#%\\-\\.\\s,\\(\\)]+$")) {
                    sb.append(prop).append(": ").append(val).append("; ");
                }
            }
        }
        return sb.toString().trim();
    }

    /** Removes malformed UTF-16 and database-hostile control characters from imported HTML. */
    private static String normalizeUnicode(String value) {
        StringBuilder clean = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char current = value.charAt(i);
            if (Character.isHighSurrogate(current)) {
                if (i + 1 < value.length() && Character.isLowSurrogate(value.charAt(i + 1))) {
                    clean.append(current).append(value.charAt(++i));
                }
                continue;
            }
            if (Character.isLowSurrogate(current)) continue;
            if (current == '\t' || current == '\n' || current == '\r'
                    || (!Character.isISOControl(current) && !isNoncharacter(current))) {
                clean.append(current);
            }
        }
        return Normalizer.normalize(clean, Normalizer.Form.NFC);
    }

    private static boolean isNoncharacter(int codePoint) {
        int low = codePoint & 0xFFFF;
        return (low >= 0xFDD0 && low <= 0xFDEF) || low == 0xFFFE || low == 0xFFFF;
    }

    /**
     * Readable plain text of sanitized lesson HTML: one line per paragraph or list item.
     * Stored next to the HTML for search and as input for question generation.
     */
    public static String toPlainText(String html) {
        if (html == null || html.trim().isEmpty()) return null;
        String text = html.replaceAll("(?i)<img[^>]*alt=['\"]([^'\"]*)['\"][^>]*>", "\n[Hình ảnh: $1]\n")
                .replaceAll("(?i)<img[^>]*>", "\n[Hình ảnh]\n")
                .replaceAll("(?i)<br\\s*/?>", "\n")
                .replaceAll("(?i)</(p|li|ul|ol)>", "\n")
                .replaceAll("(?i)<li>", "- ")
                .replaceAll("(?s)<[^>]*>", "")
                .replace("&nbsp;", " ")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&amp;", "&");
        StringBuilder result = new StringBuilder();
        for (String line : text.split("\n")) {
            String cleaned = line.replaceAll("[ \\t\\x0B\\f\\r]+", " ").trim();
            if (!cleaned.isEmpty()) result.append(cleaned).append('\n');
        }
        return result.length() == 0 ? null : result.toString().trim();
    }

    private static boolean isAllowed(String tag) {
        return "p".equals(tag) || "br".equals(tag) || "strong".equals(tag)
                || "b".equals(tag) || "em".equals(tag) || "i".equals(tag)
                || "u".equals(tag) || "ul".equals(tag) || "ol".equals(tag)
                || "li".equals(tag) || "font".equals(tag)
                || "sub".equals(tag) || "sup".equals(tag) || "span".equals(tag)
                || "table".equals(tag) || "thead".equals(tag) || "tbody".equals(tag)
                || "tr".equals(tag) || "th".equals(tag) || "td".equals(tag)
                || "img".equals(tag);
    }
}
