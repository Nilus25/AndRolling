package com.imdbselector.domain.query;

import com.imdbselector.domain.exception.InvalidQueryException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class QueryLexer {
    static final int MAX_QUERY_LENGTH = 1000;
    static final int MAX_TOKENS = 100;

    enum TokenType {
        LPAREN,
        RPAREN,
        AND,
        OR,
        NOT,
        LT,
        LTE,
        GT,
        GTE,
        EQ,
        NEQ,
        COLON,
        NUMBER,
        STRING,
        WORD,
        EOF
    }

    record Token(TokenType type, String text, int position) {
    }

    private final String input;
    private final int length;
    private final List<Token> tokens;
    private int cursor;

    private QueryLexer(String input) {
        this.input = input;
        this.length = input.length();
        this.tokens = new ArrayList<>();
        this.cursor = 0;
    }

    static List<Token> tokenize(String input) {
        if (input == null) {
            throw new InvalidQueryException("Query must not be null");
        }
        if (input.length() > MAX_QUERY_LENGTH) {
            throw new InvalidQueryException("Query exceeds maximum length of " + MAX_QUERY_LENGTH + " characters");
        }
        return new QueryLexer(input).scanAll();
    }

    private List<Token> scanAll() {
        while (cursor < length) {
            char current = input.charAt(cursor);
            if (Character.isWhitespace(current)) {
                cursor++;
                continue;
            }
            if (tokens.size() >= MAX_TOKENS) {
                throw new InvalidQueryException("Query exceeds maximum token limit of " + MAX_TOKENS);
            }
            if (tryScanSingleOrOperator(current)) {
                continue;
            }
            if (current == '"' || current == '\'') {
                scanQuotedString(current);
                continue;
            }
            if (Character.isDigit(current)) {
                scanNumber();
                continue;
            }
            if (isWordStart(current)) {
                scanWord();
                continue;
            }
            throw new InvalidQueryException("Unexpected character '" + current + "' at position " + cursor);
        }

        tokens.add(new Token(TokenType.EOF, "", length));
        return tokens;
    }

    private boolean tryScanSingleOrOperator(char current) {
        return switch (current) {
            case '(' -> addSingle(TokenType.LPAREN, "(");
            case ')' -> addSingle(TokenType.RPAREN, ")");
            case ':' -> addSingle(TokenType.COLON, ":");
            case '\u2227' -> addSingle(TokenType.AND, "\u2227");
            case '\u2228' -> addSingle(TokenType.OR, "\u2228");
            case '\u00AC' -> addSingle(TokenType.NOT, "\u00AC");
            case '<' -> scanLessThan();
            case '>' -> scanGreaterThan();
            case '=' -> scanEquals();
            case '!' -> scanBang();
            case '-' -> scanUnaryMinus();
            case '&' -> scanDouble('&', TokenType.AND, "&&");
            case '|' -> scanDouble('|', TokenType.OR, "||");
            default -> false;
        };
    }

    private boolean addSingle(TokenType type, String text) {
        tokens.add(new Token(type, text, cursor));
        cursor++;
        return true;
    }

    private boolean scanLessThan() {
        if (peekMatches('=')) {
            tokens.add(new Token(TokenType.LTE, "<=", cursor));
            cursor += 2;
            return true;
        }
        if (peekMatches('>')) {
            tokens.add(new Token(TokenType.NEQ, "<>", cursor));
            cursor += 2;
            return true;
        }
        return addSingle(TokenType.LT, "<");
    }

    private boolean scanGreaterThan() {
        if (peekMatches('=')) {
            tokens.add(new Token(TokenType.GTE, ">=", cursor));
            cursor += 2;
            return true;
        }
        return addSingle(TokenType.GT, ">");
    }

    private boolean scanEquals() {
        if (peekMatches('=')) {
            tokens.add(new Token(TokenType.EQ, "==", cursor));
            cursor += 2;
            return true;
        }
        return addSingle(TokenType.EQ, "=");
    }

    private boolean scanBang() {
        if (peekMatches('=')) {
            tokens.add(new Token(TokenType.NEQ, "!=", cursor));
            cursor += 2;
            return true;
        }
        return addSingle(TokenType.NOT, "!");
    }

    private boolean scanUnaryMinus() {
        if (cursor + 1 >= length) {
            return false;
        }
        char next = input.charAt(cursor + 1);
        if (isWordStart(next) || next == '"' || next == '\'' || next == '(') {
            return addSingle(TokenType.NOT, "-");
        }
        return false;
    }

    private boolean scanDouble(char expected, TokenType type, String literal) {
        if (!peekMatches(expected)) {
            return false;
        }
        tokens.add(new Token(type, literal, cursor));
        cursor += 2;
        return true;
    }

    private boolean peekMatches(char expected) {
        return cursor + 1 < length && input.charAt(cursor + 1) == expected;
    }

    private void scanQuotedString(char quote) {
        int start = cursor;
        cursor++;
        StringBuilder sb = new StringBuilder();
        boolean closed = false;
        while (cursor < length) {
            char ch = input.charAt(cursor);
            if (ch == '\\' && cursor + 1 < length) {
                sb.append(input.charAt(cursor + 1));
                cursor += 2;
            } else if (ch == quote) {
                closed = true;
                cursor++;
                break;
            } else {
                sb.append(ch);
                cursor++;
            }
        }
        if (!closed) {
            throw new InvalidQueryException("Unterminated quoted string starting at position " + start);
        }
        tokens.add(new Token(TokenType.STRING, sb.toString(), start));
    }

    private void scanNumber() {
        int start = cursor;
        boolean seenDot = false;
        while (cursor < length) {
            char ch = input.charAt(cursor);
            if (Character.isDigit(ch)) {
                cursor++;
            } else if (ch == '.' && !seenDot && cursor + 1 < length && Character.isDigit(input.charAt(cursor + 1))) {
                seenDot = true;
                cursor++;
            } else {
                break;
            }
        }
        tokens.add(new Token(TokenType.NUMBER, input.substring(start, cursor), start));
    }

    private void scanWord() {
        int start = cursor;
        while (cursor < length && isWordPart(input.charAt(cursor))) {
            cursor++;
        }
        String word = input.substring(start, cursor);
        TokenType type = switch (word.toUpperCase(Locale.ROOT)) {
            case "AND" -> TokenType.AND;
            case "OR" -> TokenType.OR;
            case "NOT", "WITHOUT" -> TokenType.NOT;
            default -> TokenType.WORD;
        };
        tokens.add(new Token(type, word, start));
    }

    private static boolean isWordStart(char c) {
        return Character.isLetter(c) || c == '_';
    }

    private static boolean isWordPart(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '-';
    }
}
