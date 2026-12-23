package xyz.catuns.imp.api.proposal.dto;

import java.util.List;
import java.util.Map;

/** The bulk upload's review list; nothing is saved. {@code counts} has every action, zero included. */
public record BulkCheckResponse(List<BulkCheckRow> rows, Map<BulkCheckRow.Action, Integer> counts) {
}
