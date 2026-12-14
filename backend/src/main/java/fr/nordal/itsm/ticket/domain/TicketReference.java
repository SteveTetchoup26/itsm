package fr.nordal.itsm.ticket.domain;

import fr.nordal.itsm.shared.InvalidValueException;
import java.time.Year;
import java.util.Arrays;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Business identifier shown to users: INC-2026-000123 or REQ-2026-000045. Unique, sequential per
 * type and per year, never reused (RG-11): the numbers come from {@link TicketReferenceGenerator}.
 */
public record TicketReference(TicketType type, Year year, long number) {

    static final long MAX_NUMBER = 999_999;

    private static final Pattern FORMAT = Pattern.compile("([A-Z]{3})-(\\d{4})-(\\d{6})");

    public TicketReference {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(year, "year");
        if (number < 1 || number > MAX_NUMBER) {
            throw new InvalidValueException("reference", "The number must be between 1 and " + MAX_NUMBER);
        }
    }

    public static TicketReference parse(String text) {
        Matcher matcher = FORMAT.matcher(text == null ? "" : text);
        if (!matcher.matches()) {
            throw new InvalidValueException("reference", "Expected a reference such as INC-2026-000123");
        }
        TicketType type = Arrays.stream(TicketType.values())
                .filter(candidate -> candidate.prefix().equals(matcher.group(1)))
                .findFirst()
                .orElseThrow(() -> new InvalidValueException("reference", "Unknown type " + matcher.group(1)));
        return new TicketReference(type, Year.parse(matcher.group(2)), Long.parseLong(matcher.group(3)));
    }

    @Override
    public String toString() {
        return "%s-%s-%06d".formatted(type.prefix(), year, number);
    }
}
