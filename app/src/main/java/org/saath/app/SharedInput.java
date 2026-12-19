package org.saath.app;

/** Validate the declared share surface before reading any URI or provider. */
final class SharedInput {
    enum Kind { TEXT, AUDIO, UNSUPPORTED }

    static Kind kind(String mime) {
        if ("text/plain".equals(mime)) return Kind.TEXT;
        if ("application/ogg".equals(mime) || "audio/*".equals(mime)
                || mime != null && mime.matches("audio/[a-zA-Z0-9][a-zA-Z0-9!#$&^_.+-]*"))
            return Kind.AUDIO;
        return Kind.UNSUPPORTED;
    }

    static boolean isContentDocument(String scheme, String authority) {
        return "content".equals(scheme) && authority != null && !authority.trim().isEmpty();
    }

    private SharedInput() {}
}
