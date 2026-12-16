package com.vendora.account;

import com.vendora.account.domain.User;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Public display name for a reviewer: "Furkan D." when the user has names, else derived from the
 * email's local part: "furkan.demirci@gmail.com" -> "F*** D***". The domain never leaks.
 */
public final class ReviewerName {

    private static final String MASK = "***";

    private ReviewerName() {
    }

    /** "Furkan D." when both names are set, otherwise the e-mail mask. */
    public static String of(User user) {
        if (user == null) return MASK;
        String first = user.getFirstName() == null ? "" : user.getFirstName().trim();
        String last = user.getLastName() == null ? "" : user.getLastName().trim();
        if (first.isEmpty() || last.isEmpty()) return fromEmail(user.getEmail());
        return first + " " + initial(last, locale(user)) + ".";
    }

    /** First code point (surrogate pairs stay whole), uppercased with the user's language ("i" -> "İ" for tr). */
    private static String initial(String name, Locale locale) {
        return new String(Character.toChars(name.codePointAt(0))).toUpperCase(locale);
    }

    private static Locale locale(User user) {
        String lang = user.getPreferredLanguage();
        return Locale.forLanguageTag(lang == null || lang.isBlank() ? "tr" : lang.trim());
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
