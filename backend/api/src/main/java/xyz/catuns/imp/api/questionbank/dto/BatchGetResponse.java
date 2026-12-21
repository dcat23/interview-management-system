package xyz.catuns.imp.api.questionbank.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;
import java.util.UUID;

/** Items are current versions in request order, retired ones included; repeats appear once. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record BatchGetResponse(List<BankQuestion> items, List<UUID> missing) {
}
