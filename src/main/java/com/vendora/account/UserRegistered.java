package com.vendora.account;

/**
 * Published, and handled synchronously inside the registering transaction, when a new user has been saved
 * (form registration, social sign-in). A failing listener rolls the registration back.
 */
public record UserRegistered(Long userId) {
}
