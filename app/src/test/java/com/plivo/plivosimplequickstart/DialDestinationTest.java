package com.plivo.plivosimplequickstart;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

public class DialDestinationTest {
    @Test public void normalizesIndianNumbers() {
        assertEquals("+919876543210", DialDestination.parse("9876543210"));
        assertEquals("+919876543210", DialDestination.parse("+91 98765-43210"));
        assertEquals("+919876543210", DialDestination.parse("919876543210"));
        assertEquals("+919876543210", DialDestination.parse("00919876543210"));
        assertEquals("+919876543210", DialDestination.parse("09876543210"));
        assertEquals("+918012345678", DialDestination.parse("(080) 1234-5678"));
    }
    @Test public void keepsExplicitApplicationTestSeparateFromNumber() {
        assertEquals("sip:12345@app.plivo.com", DialDestination.parse("12345@app.plivo.com"));
        assertEquals("sip:staff123@phone.plivo.com", DialDestination.parse("SIP:staff123@PHONE.PLIVO.COM"));
    }
    @Test public void rejectsMalformedAndNonIndianDestinations() {
        for (String value : new String[] {"", null, "112", "+12025550123",
                "+919876543210;ext=1", "abc9876543210", "sip:12345@other.example",
                "sip:12345@app.plivo.com;transport=tcp", "12345@app.plivo.com@phone.plivo.com"}) {
            try {
                DialDestination.parse(value);
                fail("Unexpected accepted destination: " + value);
            } catch (IllegalArgumentException expected) { }
        }
    }
    @Test public void extractsFullEndpointUsernameButNotAppId() {
        assertEquals("staff123", DialDestination.endpointUsername("staff123"));
        assertEquals("staff123", DialDestination.endpointUsername("sip:staff123@phone.plivo.com"));
        try {
            DialDestination.endpointUsername("sip:12345@app.plivo.com");
            fail("An application ID is not an endpoint username");
        } catch (IllegalArgumentException expected) { }
    }
}
