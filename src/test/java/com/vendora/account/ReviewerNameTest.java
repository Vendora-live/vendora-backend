package com.vendora.account;

import com.vendora.account.domain.User;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ReviewerNameTest {

    @Test
    void dotted_local_part_gives_two_masked_initials() {
        assertEquals("F*** D***", ReviewerName.fromEmail("furkan.demirci@gmail.com"));
    }

    @Test
    void underscore_dash_and_plus_also_split_parts() {
        assertEquals("A*** B***", ReviewerName.fromEmail("ali_bey@x.com"));
        assertEquals("A*** B***", ReviewerName.fromEmail("ali-bey@x.com"));
        assertEquals("A*** B***", ReviewerName.fromEmail("ali+bey@x.com"));
    }

    @Test
    void single_part_gives_one_masked_initial() {
        assertEquals("F***", ReviewerName.fromEmail("furkan@gmail.com"));
    }

    @Test
    void only_first_two_parts_are_used() {
        assertEquals("A*** B***", ReviewerName.fromEmail("a.b.c@x.com"));
    }

    @Test
    void domain_and_rest_of_name_never_leak() {
        String name = ReviewerName.fromEmail("furkan.demirci@gmail.com");
        assertFalse(name.contains("gmail"));
        assertFalse(name.toLowerCase().contains("urkan"));
    }

    @Test
    void digits_are_kept_as_initial() {
        assertEquals("1***", ReviewerName.fromEmail("123@x.com"));
    }

    @Test
    void null_or_invalid_email_is_fully_masked() {
        assertEquals("***", ReviewerName.fromEmail(null));
        assertEquals("***", ReviewerName.fromEmail("not-an-email"));
        assertEquals("***", ReviewerName.fromEmail("@gmail.com"));
        assertEquals("***", ReviewerName.fromEmail("._@gmail.com"));
    }

    private static User user(String email, String first, String last) {
        User u = new User();
        u.setEmail(email);
        u.setFirstName(first);
        u.setLastName(last);
        return u;
    }

    @Test
    void of_uses_first_name_and_last_initial() {
        assertEquals("Furkan D.", ReviewerName.of(user("f@x.com", "Furkan", "Demirci")));
    }

    @Test
    void of_trims_and_uppercases_the_last_initial() {
        assertEquals("Furkan D.", ReviewerName.of(user("f@x.com", " Furkan ", " demirci ")));
    }

    @Test
    void of_falls_back_to_email_mask_when_names_are_missing() {
        assertEquals("F*** D***", ReviewerName.of(user("furkan.demirci@gmail.com", null, null)));
        assertEquals("F*** D***", ReviewerName.of(user("furkan.demirci@gmail.com", "Furkan", null)));
        assertEquals("F*** D***", ReviewerName.of(user("furkan.demirci@gmail.com", null, "Demirci")));
    }

    @Test
    void of_falls_back_to_email_mask_when_a_name_is_blank() {
        assertEquals("F*** D***", ReviewerName.of(user("furkan.demirci@gmail.com", "Furkan", "  ")));
        assertEquals("F*** D***", ReviewerName.of(user("furkan.demirci@gmail.com", "", "Demirci")));
    }

    @Test
    void of_null_user_gives_mask() {
        assertEquals("***", ReviewerName.of(null));
    }

    @Test
    void of_uppercases_turkish_dotted_i_with_the_users_language() {
        User u = user("f@x.com", "Ali", "ışık");
        u.setPreferredLanguage("tr");
        assertEquals("Ali I.", ReviewerName.of(u));
        User dotted = user("f@x.com", "Ali", "işık");
        dotted.setPreferredLanguage("tr");
        assertEquals("Ali \u0130.", ReviewerName.of(dotted));
    }

    @Test
    void of_uses_english_casing_for_english_users() {
        User u = user("f@x.com", "Ali", "iron");
        u.setPreferredLanguage("en");
        assertEquals("Ali I.", ReviewerName.of(u));
    }

    @Test
    void of_defaults_to_turkish_when_language_is_missing() {
        User u = user("f@x.com", "Ali", "işık");
        u.setPreferredLanguage(null);
        assertEquals("Ali \u0130.", ReviewerName.of(u));
    }

    @Test
    void of_does_not_split_surrogate_pairs() {
        assertEquals("Ali \uD83D\uDE00.", ReviewerName.of(user("f@x.com", "Ali", "\uD83D\uDE00x")));
    }
}
