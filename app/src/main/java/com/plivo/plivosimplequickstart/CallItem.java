package com.plivo.plivosimplequickstart;

public class CallItem {
    private String number;
    private String timestamp;
    private String type; // "OUTGOING", "INCOMING", "MISSED"

    public CallItem(String number, String timestamp, String type) {
        this.number = number;
        this.timestamp = timestamp;
        this.type = type;
    }

    public String getNumber() {
        return number;
    }

    public String getTimestamp() {
        return timestamp;
    }

    public String getType() {
        return type;
    }
}
