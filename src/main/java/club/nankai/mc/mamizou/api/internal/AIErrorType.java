package club.nankai.mc.mamizou.api.internal;

/**
 * Unified error type enumeration returned by AI clients.
 * NONE 表示无错误（正常回复）。
 */
public enum AIErrorType {
    NONE,
    NETWORK,
    TIMEOUT,
    HTTP,
    PARSE,
    UNKNOWN
}