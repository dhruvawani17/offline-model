package org.saath.app;

public final class SharedInputTest {
    private static void expect(Object want, Object actual) {
        if (!want.equals(actual)) throw new AssertionError("Expected " + want + " but got " + actual);
    }

    public static void main(String[] args) {
        expect(SharedInput.Kind.TEXT, SharedInput.kind("text/plain"));
        for (String mime : new String[]{"audio/*", "audio/ogg", "audio/x-m4a", "audio/vnd.wave", "application/ogg"})
            expect(SharedInput.Kind.AUDIO, SharedInput.kind(mime));
        for (String mime : new String[]{null, "", "text/html", "image/png", "application/octet-stream",
                "audio/", "audio/ogg/extra", "audio/ogg; charset=utf-8"})
            expect(SharedInput.Kind.UNSUPPORTED, SharedInput.kind(mime));
        expect(true, SharedInput.isContentDocument("content", "android.example.documents"));
        for (String scheme : new String[]{null, "", "file", "https", "android.resource"})
            expect(false, SharedInput.isContentDocument(scheme, "example"));
        for (String authority : new String[]{null, "", "  "})
            expect(false, SharedInput.isContentDocument("content", authority));
        System.out.println("23 share boundary checks passed");
    }
}
