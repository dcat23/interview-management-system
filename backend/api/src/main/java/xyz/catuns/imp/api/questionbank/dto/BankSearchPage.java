package xyz.catuns.imp.api.questionbank.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BankSearchPage(List<BankQuestion> items, int page, int size, long total) {
}
