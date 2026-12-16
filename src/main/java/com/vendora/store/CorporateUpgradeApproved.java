package com.vendora.store;

/**
 * Published, and handled synchronously inside the reviewing transaction, when an admin approves a
 * corporate application. A failing listener rolls the approval back.
 */
public record CorporateUpgradeApproved(Long userId) {
}
