package dev.canary.backend.security;

/**
 * Scopes for Canary agent API keys.
 * READ < READ_WRITE < ACT — each level includes all permissions below it.
 * @author Saamarth Attray
 */
public enum ApiKeyScope {
    READ, READ_WRITE, ACT;

    public boolean canRead()  { return true; }
    public boolean canWrite() { return this == READ_WRITE || this == ACT; }
    public boolean canAct()   { return this == ACT; }

    public static ApiKeyScope fromString(String value) {
        if (value == null || value.isBlank()) return READ;
        try { return valueOf(value.toUpperCase()); }
        catch (IllegalArgumentException e) { return READ; }
    }
}
