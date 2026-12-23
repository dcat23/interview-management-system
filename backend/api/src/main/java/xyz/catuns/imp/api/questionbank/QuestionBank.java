package xyz.catuns.imp.api.questionbank;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import xyz.catuns.imp.api.questionbank.dto.BankQuestion;
import xyz.catuns.imp.api.questionbank.dto.BatchGetRequest;
import xyz.catuns.imp.api.questionbank.dto.BatchGetResponse;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

/** Bank reads that take more than one call. */
@Component
@RequiredArgsConstructor
public class QuestionBank {

    private final QuestionBankClient client;

    /**
     * Current versions of any number of questions, with tags, in the order of {@code ids}
     * (repeats once), retired ones included, in batch-get calls of at most 200 IDs.
     */
    public BatchGetResponse getAll(List<UUID> ids) {
        List<UUID> distinct = List.copyOf(new LinkedHashSet<>(ids));
        List<BankQuestion> items = new ArrayList<>(distinct.size());
        List<UUID> missing = new ArrayList<>();
        for (int from = 0; from < distinct.size(); from += BatchGetRequest.MAX_IDS) {
            List<UUID> chunk = distinct.subList(from, Math.min(from + BatchGetRequest.MAX_IDS, distinct.size()));
            BatchGetResponse response = client.batchGet(BatchGetRequest.withTags(chunk));
            items.addAll(response.items());
            missing.addAll(response.missing());
        }
        return new BatchGetResponse(items, missing);
    }
}
