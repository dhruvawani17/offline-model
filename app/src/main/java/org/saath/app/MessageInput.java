package org.saath.app;

/** Preflight only: never truncates, changes or stores the submitted message. */
final class MessageInput {
    private static final int LIMIT=8192;

    private MessageInput(){}

    /** Null means the original message can be passed to the local check unchanged. */
    static String validationError(CharSequence text){
        if(text!=null){
            if(text.length()>LIMIT)return "Shorten the message to 8,192 characters or fewer.";
            for(int at=0;at<text.length();){
                int cp=Character.codePointAt(text,at);
                at+=Character.charCount(cp);
                if(!Character.isWhitespace(cp) && !Character.isSpaceChar(cp)
                        && !Character.isISOControl(cp) && Character.getType(cp)!=Character.FORMAT)return null;
            }
        }
        return "Enter or paste a message or link to check.";
    }
}
