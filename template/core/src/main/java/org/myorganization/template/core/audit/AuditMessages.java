package org.myorganization.template.core.audit;

import java.text.MessageFormat;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;

import org.myorganization.template.domain.dto.AuditLogEntry;

/**
 * Resolves audit detail messages from the {@code audit/messages} bundles.
 * <p>
 * The audit log stores a message key and its arguments, not the text. The text is resolved
 * when the log is read, in the language of the reader ({@link #resolve}). Application logs always
 * use the English text ({@link #english}), so a log line is never a bare key.
 * <p>
 * Keys are a stable contract: stored rows reference them. A key that is missing from the bundle
 * is rendered as the key followed by its arguments, so the row stays readable.
 */
public final class AuditMessages {

    /** Base name of the bundles ({@code audit/messages.properties}, {@code audit/messages_es.properties}). */
    public static final String BUNDLE = "audit/messages";

    private AuditMessages() {
    }

    /**
     * Resolves a message in English, the language of application logs.
     *
     * @param key  the message key
     * @param args the message arguments
     * @return the English text
     */
    public static String english(String key, Object... args) {
        return resolve(key, AuditLogEntry.toText(args), Locale.ENGLISH);
    }

    /**
     * Resolves a message in the given language. A language without a bundle falls back to English.
     *
     * @param key    the message key
     * @param args   the message arguments, as stored in the audit log
     * @param locale the language of the reader
     * @return the text, or the key followed by its arguments when the key is missing
     */
    public static String resolve(String key, List<String> args, Locale locale) {
        List<String> safeArgs = args == null ? List.of() : args;
        Locale target = locale == null ? Locale.ENGLISH : locale;
        // The no-fallback control skips the JVM default locale: a reader whose language has no
        // bundle gets English, never the language of the server.
        ResourceBundle bundle = ResourceBundle.getBundle(BUNDLE, target,
                ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));
        if (!bundle.containsKey(key)) {
            return safeArgs.isEmpty() ? key : key + " " + safeArgs;
        }
        return new MessageFormat(bundle.getString(key), target).format(safeArgs.toArray());
    }
}
