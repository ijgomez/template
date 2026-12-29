package org.myorganization.template.core.helper.csv;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAccessor;
import java.util.Locale;
import java.util.ResourceBundle;

/**
 * Settings of a CSV export: language of headers and labels, time zone of dates, field
 * separator and maximum number of rows.
 *
 * @param locale    language of headers and labels (the language selected by the user)
 * @param zone      time zone used to write dates (the user's time zone)
 * @param separator field separator (one of {@code , ; |})
 * @param maxRows   maximum number of data rows an export may contain
 */
public record CsvContext(Locale locale, ZoneId zone, String separator, int maxRows) {

    private static final String BUNDLE = "csv-export/messages";
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** Default settings: English, UTC, comma separator and 100000 rows. */
    public static CsvContext defaults() {
        return new CsvContext(Locale.ENGLISH, ZoneId.of("UTC"), ",", 100_000);
    }

    /**
     * Translates a message key into the export language.
     *
     * @param key the message key
     * @return the translated text, or the key itself when it is missing
     */
    public String text(String key) {
        ResourceBundle bundle = ResourceBundle.getBundle(BUNDLE, locale,
                ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));
        return bundle.containsKey(key) ? bundle.getString(key) : key;
    }

    /**
     * Formats an instant as {@code yyyy-MM-dd HH:mm:ss} in the export time zone.
     *
     * @param instant the date-time with offset
     * @return the formatted text
     */
    public String dateTime(TemporalAccessor instant) {
        return DATE_TIME.withZone(zone).format(instant);
    }
}
