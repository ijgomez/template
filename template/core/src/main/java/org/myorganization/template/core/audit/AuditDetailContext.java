package org.myorganization.template.core.audit;

import java.util.List;

import org.myorganization.template.domain.dto.AuditLogEntry;

/**
 * Thread-bound holder that lets an audited service method provide the detail text
 * and, optionally, the entity id of its audit entry (e.g. composite keys). {@link AuditAspect} consumes (and clears) it after the method
 * returns; if the method fails, {@link #clear()} must prevent stale values leaking.
 */
public final class AuditDetailContext {

    private static final ThreadLocal<String> DETAIL = new ThreadLocal<>();
    private static final ThreadLocal<Message> MESSAGE = new ThreadLocal<>();
    private static final ThreadLocal<String> ENTITY_ID = new ThreadLocal<>();

    /**
     * A localized detail: the key of a message in {@code audit/messages} and its arguments.
     *
     * @param key  the message key
     * @param args the message arguments, as text
     */
    public record Message(String key, List<String> args) {
    }

    private AuditDetailContext() {
    }

    /**
     * Sets a free-text detail. It is stored as is and never translated; prefer
     * {@link #setMessage(String, Object...)}.
     */
    public static void set(String detail) {
        DETAIL.set(detail);
    }

    /**
     * Sets a localized detail. The text is resolved when the audit log is read, in the language of
     * the reader. Takes precedence over a free-text detail.
     *
     * @param key  key of the message in {@code audit/messages}
     * @param args message arguments
     */
    public static void setMessage(String key, Object... args) {
        MESSAGE.set(new Message(key, AuditLogEntry.toText(args)));
    }

    /**
     * Returns the current localized detail and clears it.
     *
     * @return the message, or null if none was set
     */
    public static Message consumeMessage() {
        Message message = MESSAGE.get();
        MESSAGE.remove();
        return message;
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
        MESSAGE.remove();
        ENTITY_ID.remove();
    }
}
