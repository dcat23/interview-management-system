package xyz.catuns.imp.api.client.entity;

/**
 * How the client's name is treated when it appears in a proposed question's text or tags.
 * Whole words, case ignored, either way.
 */
public enum NameMatchMode {
    /** The default: the proposal is refused until the detail moves into the notes. */
    BLOCK,
    /** For names that are also common words or technologies: allowed, and shown to the reviewer. */
    WARN
}
