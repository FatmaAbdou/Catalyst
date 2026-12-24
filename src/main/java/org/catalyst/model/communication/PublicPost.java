package org.catalyst.model.communication;

/** A published organization post displayed to every signed-in user. */
public record PublicPost(
        int communicationId,
        String channel,
        String subject,
        String content,
        String author,
        String publishedAt) {

    public String displayText() {
        String heading = subject == null || subject.isBlank() ? "(no title)" : subject;
        return publishedAt + " | " + channel + " | " + heading
                + " | By " + (author == null ? "Catalyst" : author)
                + "\\n" + (content == null ? "" : content);
    }
}
