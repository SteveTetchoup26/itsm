package fr.nordal.itsm.shared;

/**
 * Nothing to show: the resource does not exist, or the current user may not see it. Both cases
 * give the same 404, so that the answer never reveals what exists (RG-12).
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
