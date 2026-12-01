package org.myorganization.template.core.audit;

/**
 * Thread-bound holder that lets an audited service method provide the detail text
 * and, optionally, the entity id of its audit entry (e.g. composite keys). {@link AuditAspect} consumes (and clears) it after the method
 * returns; if the method fails, {@link #clear()} must prevent stale values leaking.
 */
public final class AuditDetailContext {

    private static final ThreadLocal<String> DETAIL = new ThreadLocal<>();
    private static final ThreadLocal<String> ENTITY_ID = new ThreadLocal<>();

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

    /**
     * Overrides the entity id that {@link AuditAspect} would otherwise infer from the
     * method result or arguments. Needed for composite keys.
     */
    public static void setEntityId(String entityId) {
        ENTITY_ID.set(entityId);
    }

    /**
     * Returns the current entity id override and clears it.
     *
     * @return the entity id, or null if none was set
     */
    public static String consumeEntityId() {
        String entityId = ENTITY_ID.get();
        ENTITY_ID.remove();
        return entityId;
    }

    public static void clear() {
        DETAIL.remove();
        ENTITY_ID.remove();
    }
}
