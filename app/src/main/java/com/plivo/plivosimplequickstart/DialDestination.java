package com.plivo.plivosimplequickstart;

import java.util.Locale;

/** Normalizes Indian PSTN destinations and explicit Plivo SIP test addresses. */
public final class DialDestination {
    private DialDestination() {}

    public static String parse(String input) {
        String value = input == null ? "" : input.trim();
        if (value.indexOf('@') >= 0 || value.toLowerCase(Locale.ROOT).startsWith("sip:")) {
            return plivoSipUri(value);
        }
        // Do not silently strip letters, control characters or dialing extensions.
        if (!value.matches("[+0-9 ()-]+")) {
            throw new IllegalArgumentException("Enter an Indian phone number or a Plivo SIP address.");
        }
        String digits = value.replaceAll("[ ()-]", "");
        if (digits.matches("[1-9][0-9]{9}")) return "+91" + digits;
        if (digits.matches("0[1-9][0-9]{9}")) return "+91" + digits.substring(1);
        if (digits.matches("91[1-9][0-9]{9}")) return "+" + digits;
        if (digits.matches("0091[1-9][0-9]{9}")) return "+" + digits.substring(2);
        if (digits.matches("\\+91[1-9][0-9]{9}")) return digits;
        throw new IllegalArgumentException("Enter a 10-digit Indian number or +91 followed by 10 digits.");
    }

    private static String plivoSipUri(String value) {
        String uri = value.regionMatches(true, 0, "sip:", 0, 4) ? value.substring(4) : value;
        int at = uri.indexOf('@');
        if (at <= 0 || at != uri.lastIndexOf('@')) {
            throw new IllegalArgumentException("Enter a valid Plivo SIP address.");
        }
        String user = uri.substring(0, at);
        String host = uri.substring(at + 1).toLowerCase(Locale.ROOT);
        if (host.equals("app.plivo.com") && user.matches("[0-9]+")) return "sip:" + user + "@" + host;
        if (host.equals("phone.plivo.com") && user.matches("[A-Za-z0-9_.-]+")) return "sip:" + user + "@" + host;
        throw new IllegalArgumentException("Only Plivo endpoint or application SIP addresses are supported.");
    }

    public static String endpointUsername(String input) {
        String value = input == null ? "" : input.trim();
        if (value.indexOf('@') >= 0 || value.toLowerCase(Locale.ROOT).startsWith("sip:")) {
            String uri = plivoSipUri(value);
            if (!uri.endsWith("@phone.plivo.com")) {
                throw new IllegalArgumentException("Use an endpoint username, not an application ID.");
            }
            value = uri.substring(4, uri.indexOf('@'));
        }
        if (!value.matches("[A-Za-z0-9_.-]+")) {
            throw new IllegalArgumentException("Enter the full Plivo endpoint username from the console.");
        }
        return value;
    }
}
