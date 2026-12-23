package xyz.catuns.imp.api.questionbank.dto;

import java.util.List;
import java.util.UUID;

/** At most {@link #MAX_IDS} IDs; {@code include} may name tags, intensity and approvals. */
public record BatchGetRequest(List<UUID> ids, List<String> include) {

    public static final int MAX_IDS = 200;

    public static BatchGetRequest withTags(List<UUID> ids) {
        return new BatchGetRequest(ids, List.of("tags"));
    }
}
