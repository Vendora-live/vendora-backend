package com.vendora.utils;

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
}
