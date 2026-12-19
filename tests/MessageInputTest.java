package org.saath.app;

import java.util.Arrays;

/** Host test: compile with MessageInput.java and run org.saath.app.MessageInputTest. */
public final class MessageInputTest {
    private static void valid(CharSequence v){
        if(MessageInput.validationError(v)!=null)throw new AssertionError("Expected valid input");
    }
    private static void rejected(CharSequence v,String fragment){
        String msg=MessageInput.validationError(v);
        if(msg==null || !msg.contains(fragment))throw new AssertionError("Expected "+fragment);
    }
    public static void main(String[] args){
        rejected(null,"Enter or paste");
        rejected("","Enter or paste");
        rejected(" \t\r\n\u00a0\u200b\u200d\u202f\ufeff","Enter or paste");
        valid("  पेमेंट कब हुआ?\n");
        valid("https://example.invalid");
        valid("💬");
        char[] exact=new char[8192];
        Arrays.fill(exact,'x');
        valid(new String(exact));
        rejected(new String(exact)+"x","Shorten");
        StringBuilder editable=new StringBuilder("\u200b");
        rejected(editable,"Enter or paste");
        editable.append("तपासा");
        String snapshot=editable.toString();
        valid(editable);
        if(!snapshot.contentEquals(editable))throw new AssertionError("Input changed");
        System.out.println("10 message input checks passed");
    }
}
