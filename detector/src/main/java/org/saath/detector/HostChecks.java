package org.saath.detector;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import static org.saath.detector.Pressure.*;

/** Optional first-party browser and payment hooks. No origin lookup, account or transaction data. */
public final class HostChecks {
    private HostChecks(){}
    public enum Origin { EXPECTED, UNEXPECTED, INVALID }
    /**
     * Compare a login/payment destination with the host application's own exact HTTPS hosts.
     * Supply canonical ASCII domain names, never derive the expected list from message content.
     * No wildcard, prefix or subdomain inheritance. An expected host is not a safety guarantee.
     */
    public static Origin origin(String destination,Set<String> expectedHosts) {
        if(expectedHosts==null || expectedHosts.isEmpty())throw new IllegalArgumentException("No expected hosts");
        if(destination==null || destination.length()>8192)return Origin.INVALID;
        try {
            URI u=new URI(destination);
            String host=u.getHost();
            if(host==null || u.getRawUserInfo()!=null || !"https".equalsIgnoreCase(u.getScheme()) ||
                    (u.getPort()!=-1 && u.getPort()!=443))return Origin.INVALID;
            return expectedHosts.contains(host.toLowerCase(Locale.ROOT))?Origin.EXPECTED:Origin.UNEXPECTED;
        } catch(URISyntaxException e){return Origin.INVALID;}
    }
    /** Only for an integration where a first-party origin is required. */
    public static Finding checkPage(String destination,String visibleText,Set<String> expectedHosts,
                                    boolean asksForCredentialsOrPayment){
        Finding observed=LocalSignals.inspect(visibleText);
        if(origin(destination,expectedHosts)==Origin.EXPECTED)return observed;
        EnumSet<Cue> c=EnumSet.of(Cue.LINK);
        c.addAll(observed.cues);
        return new Finding(asksForCredentialsOrPayment || observed.level==Level.WARNING?
                Level.WARNING:Level.REVIEW,c);
    }
    /** For a host-owned payment UI. The caller must bind the finding to the current session.
     *  This is advisory only. No overlay, automatic denial, or stored payment state. */
    public static Level paymentPrompt(Finding current,boolean newRecipient,boolean remoteControlActive){
        if(current==null)throw new IllegalArgumentException("Current finding required");
        if(current.level==Level.WARNING || (current.level==Level.REVIEW && remoteControlActive))
            return Level.WARNING;
        if(current.level==Level.REVIEW || (newRecipient && remoteControlActive))
            return Level.REVIEW;
        return Level.INCONCLUSIVE;
    }
}
