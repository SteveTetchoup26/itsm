package fr.nordal.itsm.ticket.domain;

/** A person, by the stable identifier the identity provider gives them (never the username). */
public record UserId(String value) {

    public UserId {
        value = Text.required("user", value);
    }
}
