package com.luduran.robidojo;

import java.util.*;

/** Parser e escritor JSON mínimos, auditáveis e sem dependência externa. */
public final class Json {
    private final String s; private int i;
    private Json(String s) { this.s = s == null ? "" : s; }

    public static Object parse(String text) {
        Json j = new Json(text); j.ws(); Object v = j.value(); j.ws();
        if (j.i != j.s.length()) throw new IllegalArgumentException("JSON com conteúdo após o valor");
        return v;
    }
    @SuppressWarnings("unchecked")
    public static Map<String,Object> object(String text) {
        Object v = parse(text);
        if (!(v instanceof Map)) throw new IllegalArgumentException("JSON não é objeto");
        return (Map<String,Object>) v;
    }
    private void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
    private char next() { if (i >= s.length()) throw new IllegalArgumentException("JSON incompleto"); return s.charAt(i++); }
    private void expect(char c) { ws(); if (next() != c) throw new IllegalArgumentException("JSON inválido, esperado " + c); }
    private Object value() {
        ws(); if (i >= s.length()) throw new IllegalArgumentException("JSON vazio");
        char c = s.charAt(i);
        if (c == '{') return map(); if (c == '[') return list(); if (c == '"') return string();
        if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
        if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
        if (s.startsWith("null", i)) { i += 4; return null; }
        int start = i;
        while (i < s.length() && "-+0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
        if (start == i) throw new IllegalArgumentException("JSON inválido na posição " + i);
        return Double.parseDouble(s.substring(start, i));
    }
    private Map<String,Object> map() {
        expect('{'); Map<String,Object> m = new LinkedHashMap<>(); ws();
        if (i < s.length() && s.charAt(i) == '}') { i++; return m; }
        while (true) {
            ws(); String k = string(); expect(':'); m.put(k, value()); ws();
            char c = next(); if (c == '}') return m; if (c != ',') throw new IllegalArgumentException("JSON inválido em objeto");
        }
    }
    private List<Object> list() {
        expect('['); List<Object> l = new ArrayList<>(); ws();
        if (i < s.length() && s.charAt(i) == ']') { i++; return l; }
        while (true) {
            l.add(value()); ws(); char c = next();
            if (c == ']') return l; if (c != ',') throw new IllegalArgumentException("JSON inválido em lista");
        }
    }
    private String string() {
        expect('"'); StringBuilder b = new StringBuilder();
        while (i < s.length()) {
            char c = s.charAt(i++);
            if (c == '"') return b.toString();
            if (c != '\\') { b.append(c); continue; }
            char e = next();
            switch (e) {
                case '"' -> b.append('"'); case '\\' -> b.append('\\'); case '/' -> b.append('/');
                case 'b' -> b.append('\b'); case 'f' -> b.append('\f'); case 'n' -> b.append('\n');
                case 'r' -> b.append('\r'); case 't' -> b.append('\t');
                case 'u' -> { b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; }
                default -> throw new IllegalArgumentException("Escape JSON inválido");
            }
        }
        throw new IllegalArgumentException("String JSON sem fechamento");
    }
    public static String write(Object v) {
        if (v == null) return "null";
        if (v instanceof String str) return quote(str);
        if (v instanceof Number || v instanceof Boolean) return v.toString();
        if (v instanceof Map<?,?> m) {
            StringJoiner j = new StringJoiner(",", "{", "}");
            m.forEach((k, x) -> j.add(quote(String.valueOf(k)) + ":" + write(x))); return j.toString();
        }
        if (v instanceof Collection<?> c) {
            StringJoiner j = new StringJoiner(",", "[", "]");
            c.forEach(x -> j.add(write(x))); return j.toString();
        }
        return quote(String.valueOf(v));
    }
    public static String quote(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\""); case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n"); case '\r' -> b.append("\\r"); case '\t' -> b.append("\\t");
                default -> { if (c < 32) b.append(String.format("\\u%04x", (int) c)); else b.append(c); }
            }
        }
        return b.append('"').toString();
    }
    public static String str(Map<String,Object> m, String k) {
        Object v = m == null ? null : m.get(k); return v == null ? "" : String.valueOf(v);
    }
    @SuppressWarnings("unchecked")
    public static Map<String,Object> mapOf(Object v) { return v instanceof Map ? (Map<String,Object>) v : Map.of(); }
    @SuppressWarnings("unchecked")
    public static List<Object> listOf(Object v) { return v instanceof List ? (List<Object>) v : List.of(); }
}
