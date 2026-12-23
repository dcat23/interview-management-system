package xyz.catuns.imp.api.proposal.dto;

import xyz.catuns.imp.api.client.entity.NameMatchMode;

import java.util.UUID;

/**
 * A client's name found in a draft's text or tags. A {@code BLOCK} hit refuses the draft; a
 * {@code WARN} hit is kept on the proposal for the reviewer.
 */
public record ClientNameHit(UUID clientId, String clientName, NameMatchMode mode, Field field) {

    public enum Field { BODY, TAG }
}
