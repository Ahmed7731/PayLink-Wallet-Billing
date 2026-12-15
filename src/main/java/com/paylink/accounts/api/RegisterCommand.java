package com.paylink.accounts.api;

/** Data needed to register a customer or an agent. The password is stored only as a hash. */
public record RegisterCommand(String name, String phone, String email, String password, String shopName) {
}
