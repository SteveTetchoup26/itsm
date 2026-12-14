package fr.nordal.itsm.ticket.domain;

import java.util.Objects;

/** P1 (critical) to P4 (low). Never entered by anyone: always computed (RG-01). */
public enum Priority {
    P1,
    P2,
    P3,
    P4;

    /**
     * The matrix of the functional specification §8.3, written as it is printed: one line per
     * impact, one column per urgency. A formula on the ordinals would also work, but would have to
     * be decoded to be checked against the specification.
     */
    public static Priority of(Impact impact, Urgency urgency) {
        Objects.requireNonNull(impact, "impact");
        Objects.requireNonNull(urgency, "urgency");
        return switch (impact) {
            case HIGH ->
                switch (urgency) {
                    case HIGH -> P1;
                    case MEDIUM -> P2;
                    case LOW -> P3;
                };
            case MEDIUM ->
                switch (urgency) {
                    case HIGH -> P2;
                    case MEDIUM -> P3;
                    case LOW -> P4;
                };
            case LOW ->
                switch (urgency) {
                    case HIGH -> P3;
                    case MEDIUM, LOW -> P4;
                };
        };
    }
}
