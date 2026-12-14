package fr.nordal.itsm.ticket.domain;

import fr.nordal.itsm.shared.InvalidValueException;

/** Rules shared by the text values of the domain. */
final class Text {

    private Text() {}

    /** The text without surrounding white space; refused if nothing is left. */
    static String required(String field, String value) {
        String stripped = value == null ? "" : value.strip();
        if (stripped.isEmpty()) {
            throw new InvalidValueException(field, "The " + field + " is required");
        }
        return stripped;
    }

    /**
     * Length as the user and Oracle (VARCHAR2 ... CHAR) count it: in characters (code points).
     * String.length() counts UTF-16 units, and an emoji takes two of them.
     */
    static int length(String value) {
        return value.codePointCount(0, value.length());
    }
}
