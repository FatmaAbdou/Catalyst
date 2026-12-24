package org.catalyst.model.volunteer;

import java.util.Objects;

/** Rendered certificate document. */
public final class Document implements CharSequence {
    private final String content;

    public Document(String content) {
        this.content = Objects.requireNonNull(content, "content");
    }

    public String content() {
        return content;
    }

    @Override
    public int length() {
        return content.length();
    }

    @Override
    public char charAt(int index) {
        return content.charAt(index);
    }

    @Override
    public CharSequence subSequence(int start, int end) {
        return content.subSequence(start, end);
    }

    @Override
    public String toString() {
        return content;
    }
}
