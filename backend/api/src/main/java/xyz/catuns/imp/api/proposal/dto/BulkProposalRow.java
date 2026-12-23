package xyz.catuns.imp.api.proposal.dto;

import java.util.List;

/**
 * One row of a bulk upload. Not validated per field: a blank row is reported as {@code INVALID}
 * in the review list rather than refusing the whole upload.
 *
 * @param tags  the bank tags; the session's technology when empty
 * @param notes for the session's link, where client details belong; not checked for client names
 */
public record BulkProposalRow(String body, List<String> tags, String notes) {
}
