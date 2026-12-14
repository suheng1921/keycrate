/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.internal.util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Small, dependency-free JSON reader/writer.
 * <p>
 * The writer always emits compact output with UTF-8 friendly characters (no {@code \\uXXXX}
 * escaping except for ASCII control characters), so payloads can be written as
 * <em>UTF-8 without BOM</em> as documented in {@code docs/export-format.md}.
 * </p>
 */
public final class Json {

    private static final int MAX_DEPTH = 256;

    private Json() {
    }

    // ---------------------------------------------------------------- model

    /** A JSON value. */
    public sealed interface Value permits Obj, Arr, Str, Num, Bool, Null {
    }

    /** JSON object, preserving insertion order. */
    public static final class Obj implements Value {

        private final Map<String, Value> members = new LinkedHashMap<>();

        public Obj put(String key, Value value) {
            members.put(Objects.requireNonNull(key, "key"), value == null ? Null.INSTANCE : value);
            return this;
        }

        public Obj putString(String key, String value) {
            return put(key, value == null ? Null.INSTANCE : new Str(value));
        }

        public Obj putBoolean(String key, boolean value) {
            return put(key, Bool.of(value));
        }

        public Obj putNumber(String key, long value) {
            return put(key, new Num(Long.toString(value)));
        }

        public Obj putNumber(String key, int value) {
            return putNumber(key, (long) value);
        }

        public Obj putNull(String key) {
            return put(key, Null.INSTANCE);
        }

        public Obj putObject(String key, Obj value) {
            return put(key, value);
        }

        public Obj putArray(String key, Arr value) {
            return put(key, value);
        }

        public Value get(String key) {
            return members.get(key);
        }

        public boolean has(String key) {
            return members.containsKey(key);
        }

        public String string(String key, String fallback) {
            Value value = members.get(key);
            return value instanceof Str str ? str.value() : fallback;
        }

        public String requiredString(String key) throws JsonException {
            Value value = members.get(key);
            if (value instanceof Str str) {
                return str.value();
            }
            throw new JsonException("missing string member: " + key);
        }

        public boolean bool(String key, boolean fallback) {
            Value value = members.get(key);
            return value instanceof Bool b ? b.value() : fallback;
        }

        public int integer(String key, int fallback) {
            Value value = members.get(key);
            if (value instanceof Num num) {
                try {
                    return Integer.parseInt(num.raw());
                } catch (NumberFormatException e) {
                    return fallback;
                }
            }
            return fallback;
        }

        public Arr array(String key) {
            Value value = members.get(key);
            return value instanceof Arr arr ? arr : new Arr();
        }

        public Obj object(String key) {
            Value value = members.get(key);
            return value instanceof Obj obj ? obj : new Obj();
        }

        public Map<String, Value> members() {
            return java.util.Collections.unmodifiableMap(members);
        }
    }

    /** JSON array. */
    public static final class Arr implements Value {

        private final List<Value> items = new ArrayList<>();

        public Arr add(Value value) {
            items.add(value == null ? Null.INSTANCE : value);
            return this;
        }

        public Arr addString(String value) {
            return add(value == null ? Null.INSTANCE : new Str(value));
        }

        public Arr addObject(Obj value) {
            return add(value);
        }

        public int size() {
            return items.size();
        }

        public Value get(int index) {
            return items.get(index);
        }

        public List<Value> items() {
            return java.util.Collections.unmodifiableList(items);
        }
    }

    /** JSON string. */
    public record Str(String value) implements Value {
    }

    /** JSON number, kept as its original token. */
    public record Num(String raw) implements Value {
    }

    /** JSON boolean. */
    public record Bool(boolean value) implements Value {

        private static final Bool TRUE = new Bool(true);
        private static final Bool FALSE = new Bool(false);

        public static Bool of(boolean value) {
            return value ? TRUE : FALSE;
        }
    }

    /** JSON null. */
    public static final class Null implements Value {

        public static final Null INSTANCE = new Null();

        private Null() {
        }
    }

    /** Raised for malformed JSON. */
    public static class JsonException extends Exception {

        private static final long serialVersionUID = 1L;

        public JsonException(String message) {
            super(message);
        }
    }

    // ------------------------------------------------------------- factories

    public static Obj object() {
        return new Obj();
    }

    public static Arr array() {
        return new Arr();
    }

    public static Value of(String value) {
        return value == null ? Null.INSTANCE : new Str(value);
    }

    public static Value of(boolean value) {
        return Bool.of(value);
    }

    public static Value of(long value) {
        return new Num(Long.toString(value));
    }

    // ---------------------------------------------------------------- write

    public static String write(Value value) {
        StringBuilder sb = new StringBuilder(256);
        writeValue(value, sb);
        return sb.toString();
    }

    private static void writeValue(Value value, StringBuilder sb) {
        switch (value) {
            case null -> sb.append("null");
            case Null ignored -> sb.append("null");
            case Str str -> writeString(str.value(), sb);
            case Num num -> sb.append(num.raw());
            case Bool bool -> sb.append(bool.value());
            case Arr arr -> {
                sb.append('[');
                for (int i = 0; i < arr.size(); i++) {
                    if (i > 0) {
                        sb.append(',');
                    }
                    writeValue(arr.get(i), sb);
                }
                sb.append(']');
            }
            case Obj obj -> {
                sb.append('{');
                boolean first = true;
                for (Map.Entry<String, Value> entry : obj.members.entrySet()) {
                    if (!first) {
                        sb.append(',');
                    }
                    first = false;
                    writeString(entry.getKey(), sb);
                    sb.append(':');
                    writeValue(entry.getValue(), sb);
                }
                sb.append('}');
            }
        }
    }

    private static void writeString(String value, StringBuilder sb) {
        sb.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        sb.append('"');
    }

    // ----------------------------------------------------------------- read

    /**
     * Parses a JSON document. A leading UTF-8 byte order mark is tolerated.
     *
     * @param text the JSON text
     * @return the parsed value
     * @throws JsonException when the text is not valid JSON
     */
    public static Value parse(String text) throws JsonException {
        if (text == null) {
            throw new JsonException("empty input");
        }
        String source = text.startsWith("\uFEFF") ? text.substring(1) : text;
        Reader reader = new Reader(source);
        reader.skipWhitespace();
        Value value = reader.readValue(0);
        reader.skipWhitespace();
        if (!reader.atEnd()) {
            throw new JsonException("unexpected trailing content at offset " + reader.offset());
        }
        return value;
    }

    private static final class Reader {

        private final String source;
        private int index;

        Reader(String source) {
            this.source = source;
        }

        int offset() {
            return index;
        }

        boolean atEnd() {
            return index >= source.length();
        }

        void skipWhitespace() {
            while (index < source.length()) {
                char c = source.charAt(index);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                    index++;
                } else {
                    break;
                }
            }
        }

        Value readValue(int depth) throws JsonException {
            if (depth > MAX_DEPTH) {
                throw new JsonException("nesting too deep");
            }
            if (atEnd()) {
                throw new JsonException("unexpected end of input");
            }
            char c = source.charAt(index);
            return switch (c) {
                case '{' -> readObject(depth);
                case '[' -> readArray(depth);
                case '"' -> new Str(readString());
                case 't' -> readLiteral("true", Bool.TRUE);
                case 'f' -> readLiteral("false", Bool.FALSE);
                case 'n' -> readLiteral("null", Null.INSTANCE);
                default -> readNumber();
            };
        }

        private Value readLiteral(String literal, Value value) throws JsonException {
            if (!source.startsWith(literal, index)) {
                throw new JsonException("invalid literal at offset " + index);
            }
            index += literal.length();
            return value;
        }

        private Obj readObject(int depth) throws JsonException {
            index++; // '{'
            Obj obj = new Obj();
            skipWhitespace();
            if (!atEnd() && source.charAt(index) == '}') {
                index++;
                return obj;
            }
            while (true) {
                skipWhitespace();
                String key = readString();
                skipWhitespace();
                expect(':');
                skipWhitespace();
                obj.put(key, readValue(depth + 1));
                skipWhitespace();
                if (atEnd()) {
                    throw new JsonException("unterminated object");
                }
                char c = source.charAt(index);
                if (c == ',') {
                    index++;
                    continue;
                }
                if (c == '}') {
                    index++;
                    return obj;
                }
                throw new JsonException("expected ',' or '}' at offset " + index);
            }
        }

        private Arr readArray(int depth) throws JsonException {
            index++; // '['
            Arr arr = new Arr();
            skipWhitespace();
            if (!atEnd() && source.charAt(index) == ']') {
                index++;
                return arr;
            }
            while (true) {
                skipWhitespace();
                arr.add(readValue(depth + 1));
                skipWhitespace();
                if (atEnd()) {
                    throw new JsonException("unterminated array");
                }
                char c = source.charAt(index);
                if (c == ',') {
                    index++;
                    continue;
                }
                if (c == ']') {
                    index++;
                    return arr;
                }
                throw new JsonException("expected ',' or ']' at offset " + index);
            }
        }

        private void expect(char expected) throws JsonException {
            if (atEnd() || source.charAt(index) != expected) {
                throw new JsonException("expected '" + expected + "' at offset " + index);
            }
            index++;
        }

        private String readString() throws JsonException {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (true) {
                if (atEnd()) {
                    throw new JsonException("unterminated string");
                }
                char c = source.charAt(index++);
                if (c == '"') {
                    return sb.toString();
                }
                if (c != '\\') {
                    sb.append(c);
                    continue;
                }
                if (atEnd()) {
                    throw new JsonException("unterminated escape");
                }
                char escaped = source.charAt(index++);
                switch (escaped) {
                    case '"' -> sb.append('"');
                    case '\\' -> sb.append('\\');
                    case '/' -> sb.append('/');
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case 'u' -> {
                        if (index + 4 > source.length()) {
                            throw new JsonException("truncated \\u escape");
                        }
                        String hex = source.substring(index, index + 4);
                        index += 4;
                        try {
                            sb.append((char) Integer.parseInt(hex, 16));
                        } catch (NumberFormatException e) {
                            throw new JsonException("invalid \\u escape: " + hex);
                        }
                    }
                    default -> throw new JsonException("invalid escape: \\" + escaped);
                }
            }
        }

        private Num readNumber() throws JsonException {
            int start = index;
            if (!atEnd() && (source.charAt(index) == '-' || source.charAt(index) == '+')) {
                index++;
            }
            boolean digits = false;
            while (!atEnd()) {
                char c = source.charAt(index);
                if ((c >= '0' && c <= '9') || c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-') {
                    digits |= c >= '0' && c <= '9';
                    index++;
                } else {
                    break;
                }
            }
            if (!digits) {
                throw new JsonException("invalid number at offset " + start);
            }
            return new Num(source.substring(start, index));
        }
    }
}
