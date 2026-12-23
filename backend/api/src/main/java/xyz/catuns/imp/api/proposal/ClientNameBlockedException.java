package xyz.catuns.imp.api.proposal;

import lombok.Getter;
import xyz.catuns.imp.api.proposal.dto.ClientNameHit;

import java.util.List;

/** A draft names a client in {@code BLOCK} mode: answered 422 {@code CLIENT_NAME_IN_QUESTION}. */
@Getter
public class ClientNameBlockedException extends RuntimeException {

    private final List<ClientNameHit> hits;

    public ClientNameBlockedException(List<ClientNameHit> hits) {
        super("The question names a client (" + hits.stream().map(ClientNameHit::clientName).distinct()
                .reduce((a, b) -> a + ", " + b).orElse("") + "). Move client details into the notes.");
        this.hits = hits;
    }
}
