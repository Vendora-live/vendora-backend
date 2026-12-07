package com.vendora.utils;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Public display name for a reviewer. Users have no name fields, so it is derived from the
 * email's local part: "furkan.demirci@gmail.com" -> "F*** D***". The domain never leaks.
 */
public final class ReviewerName {

    private static final String MASK = "***";

    private ReviewerName() {
    }

    public static String fromEmail(String email) {
        if (email == null) return MASK;
        int at = email.indexOf('@');
        if (at < 1) return MASK;
        String name = Arrays.stream(email.substring(0, at).split("[._+-]+"))
                .filter(part -> !part.isEmpty())
                .limit(2)
                .map(part -> part.substring(0, 1).toUpperCase(Locale.ROOT) + MASK)
                .collect(Collectors.joining(" "));
        return name.isEmpty() ? MASK : name;
    }
}
