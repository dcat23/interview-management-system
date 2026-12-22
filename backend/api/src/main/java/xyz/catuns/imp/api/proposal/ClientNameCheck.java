package xyz.catuns.imp.api.proposal;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import xyz.catuns.imp.api.client.entity.Client;
import xyz.catuns.imp.api.client.repository.ClientRepository;
import xyz.catuns.imp.api.proposal.dto.ClientNameHit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Finds client names in a draft's text and tags: whole words, case ignored, any run of whitespace
 * between a name's words. Every client counts, inactive ones too. Notes are not checked; client
 * details belong there. A guard, not a guarantee: reviewers still read what they approve.
 */
@Component
@RequiredArgsConstructor
public class ClientNameCheck {

    private final ClientRepository clientRepository;

    public List<ClientNameHit> check(String body, List<String> tags) {
        List<ClientNameHit> hits = new ArrayList<>();
        for (Client client : clientRepository.findAll()) {
            Pattern name = pattern(client.getName());
            if (name == null) {
                continue;
            }
            if (body != null && name.matcher(body).find()) {
                hits.add(hit(client, ClientNameHit.Field.BODY));
            }
            if (tags != null && tags.stream().anyMatch(tag -> name.matcher(tag).find())) {
                hits.add(hit(client, ClientNameHit.Field.TAG));
            }
        }
        return hits;
    }

    /** Whether the client's name is in the text, as {@link #check} compares. */
    static boolean inText(String clientName, String text) {
        Pattern name = pattern(clientName);
        return name != null && text != null && name.matcher(text).find();
    }

    /** Null for a blank name. */
    static Pattern pattern(String clientName) {
        if (clientName == null || clientName.isBlank()) {
            return null;
        }
        String words = Arrays.stream(clientName.trim().split("\\s+"))
                .map(Pattern::quote)
                .collect(Collectors.joining("\\s+"));
        return Pattern.compile("(?<![\\p{L}\\p{N}])" + words + "(?![\\p{L}\\p{N}])",
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    private static ClientNameHit hit(Client client, ClientNameHit.Field field) {
        return new ClientNameHit(client.getId(), client.getName(), client.getNameMatchMode(), field);
    }
}
