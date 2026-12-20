package Utility;

import java.util.Locale;
import java.util.ResourceBundle;

/**
 * Text shown to users. The wording lives in messages.properties under the constant's name, so it can
 * be edited in one place. Text only developers see, such as log lines, stays in the code.
 */
public enum Message {
    USAGE,
    MISSING_START_URL,
    UNKNOWN_OPTION,
    MISSING_VALUE,
    NOT_A_WHOLE_NUMBER,
    PORT_OUT_OF_RANGE,
    SERVER_STARTED,
    CANNOT_LISTEN,
    CRAWL_SUMMARY,
    INVALID_URL,
    TOO_SMALL,
    TOO_LARGE,
    SETTING_THREADS,
    SETTING_MAX_PAGES,
    SETTING_MAX_DEPTH,
    NEGATIVE_DELAY,
    DETAIL_LINKS,
    DETAIL_REDIRECT,
    DETAIL_HTTP_STATUS,
    DETAIL_TIMEOUT,
    DETAIL_TOO_LARGE,
    USE_POST,
    EMPTY_REQUEST,
    INVALID_JSON,
    CRAWL_FIELDS_REQUIRED,
    STOP_REQUEST_EXPECTED,
    NO_SUCH_CRAWL,
    NOT_FOUND,
    FOREIGN_REQUEST;

    static final String BUNDLE_NAME = "messages";
    private static final ResourceBundle TEXTS = ResourceBundle.getBundle(BUNDLE_NAME, Locale.ROOT);

    /**
     * Uses String.format rather than MessageFormat, which would need apostrophes doubled and would
     * print the port 65535 as "65,535".
     *
     * @param arguments values for the %s placeholders, in order
     */
    public String format(Object... arguments) {
        return String.format(Locale.ROOT, TEXTS.getString(name()), arguments);
    }
}
