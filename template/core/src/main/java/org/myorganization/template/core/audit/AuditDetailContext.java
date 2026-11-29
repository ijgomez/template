package org.myorganization.template.core.audit;

/**
 * Thread-bound holder that lets an audited service method provide the detail text
 * of its audit entry. {@link AuditAspect} consumes (and clears) it after the method
 * returns; if the method fails, {@link #clear()} must prevent stale values leaking.
 */
public final class AuditDetailContext {

    private static final ThreadLocal<String> DETAIL = new ThreadLocal<>();

    private AuditDetailContext() {
    }

    public static void set(String detail) {
        DETAIL.set(detail);
    }

    /**
     * Returns the current detail and clears it.
     *
     * @return the detail, or null if none was set
     */
    public static String consume() {
        String detail = DETAIL.get();
        DETAIL.remove();
        return detail;
    }

    public static void clear() {
        DETAIL.remove();
    }
}
