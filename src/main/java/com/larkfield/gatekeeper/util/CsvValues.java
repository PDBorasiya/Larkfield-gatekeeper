package com.larkfield.gatekeeper.util;

// CSV blanks become null so optional member fields stay absent in SQLite.
public final class CsvValues {

    private CsvValues() {
    }

    public static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
