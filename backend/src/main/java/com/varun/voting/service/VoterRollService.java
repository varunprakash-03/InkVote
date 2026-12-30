package com.varun.voting.service;

import com.varun.voting.dto.RegisterRequest;
import com.varun.voting.dto.VoterRollEntryRequest;
import com.varun.voting.dto.VoterRollEntryResponse;
import com.varun.voting.dto.VoterRollImportResponse;
import com.varun.voting.exception.ApiException;
import com.varun.voting.model.Constituency;
import com.varun.voting.model.VoterRollEntry;
import com.varun.voting.repository.ConstituencyRepository;
import com.varun.voting.repository.VoterRepository;
import com.varun.voting.repository.VoterRollRepository;
import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The official voter list: who may register, and where they vote. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VoterRollService {

    static final int MAX_ROWS = 10_000;
    private static final int PAGE_SIZE = 50;
    private static final int ERRORS_SHOWN = 5;
    private static final List<String> COLUMNS = List.of("voter_id", "full_name", "state", "constituency");
    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true)
            .setIgnoreHeaderCase(true).setIgnoreSurroundingSpaces(true).setTrim(true).get();

    private final VoterRollRepository rollRepository;
    private final VoterRepository voterRepository;
    private final ConstituencyRepository constituencyRepository;

    /**
     * Finds the entry this person claims to be. The message is the same whichever detail is wrong, so the
     * form cannot be used to find out who is on the list.
     */
    public VoterRollEntry match(RegisterRequest request) {
        return rollRepository.findByVoterId(normalId(request.voterId()))
                .filter(entry -> entry.getConstituency().getId().equals(request.constituencyId()))
                .filter(entry -> sameName(entry.getFullName(), request.fullName()))
                .orElseThrow(() -> ApiException.forbidden(
                        "These details do not match the voter list. Check your voter ID, full name and constituency."));
    }

    /** The first matches only. The admin narrows the search to see others. */
    public List<VoterRollEntryResponse> search(String text) {
        return rollRepository.search(text.strip(), Limit.of(PAGE_SIZE));
    }

    @Transactional
    public void add(VoterRollEntryRequest request) {
        String voterId = normalId(request.voterId());
        if (rollRepository.existsByVoterId(voterId)) {
            throw ApiException.conflict("This voter ID is already on the list");
        }
        Constituency constituency = constituencyRepository.findById(request.constituencyId())
                .orElseThrow(() -> ApiException.notFound("Constituency not found"));
        rollRepository.save(new VoterRollEntry(voterId, request.fullName().strip(), constituency));
    }

    @Transactional
    public void remove(Long id) {
        VoterRollEntry entry = rollRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Not found on the voter list"));
        if (voterRepository.existsByVoterIdIgnoreCase(entry.getVoterId())) {
            throw ApiException.conflict("This person has already registered and cannot be removed");
        }
        rollRepository.delete(entry);
    }

    /** Saves every row or none, so a file with a mistake never leaves half a list behind. */
    @Transactional
    public VoterRollImportResponse importCsv(byte[] file) {
        List<String> errors = new ArrayList<>();
        Map<String, Row> rows = read(file, errors);

        Map<String, Constituency> places = constituencyRepository.findAll().stream()
                .collect(Collectors.toMap(c -> placeKey(c.getState(), c.getName()), Function.identity()));
        Map<String, VoterRollEntry> existing = rollRepository.findByVoterIdIn(rows.keySet()).stream()
                .collect(Collectors.toMap(VoterRollEntry::getVoterId, Function.identity()));
        Set<String> registered = new HashSet<>(voterRepository.findRegisteredIds(rows.keySet()));

        List<VoterRollEntry> added = new ArrayList<>();
        int updated = 0;
        for (Row row : rows.values()) {
            Constituency place = places.get(placeKey(row.state(), row.constituency()));
            VoterRollEntry entry = existing.get(row.voterId());
            if (place == null) {
                errors.add("Line " + row.line() + ": add the constituency " + row.constituency() + " in " + row.state()
                        + " first");
            } else if (entry == null) {
                added.add(new VoterRollEntry(row.voterId(), row.fullName(), place));
            } else if (!entry.getFullName().equals(row.fullName())
                    || !entry.getConstituency().getId().equals(place.getId())) {
                if (registered.contains(row.voterId())) {
                    errors.add("Line " + row.line() + ": " + row.voterId()
                            + " has already registered, so their details cannot change");
                } else {
                    entry.update(row.fullName(), place);
                    updated++;
                }
            }
        }
        if (!errors.isEmpty()) {
            throw rejected(errors);
        }
        rollRepository.saveAll(added);
        return new VoterRollImportResponse(added.size(), updated, rows.size() - added.size() - updated);
    }

    private static Map<String, Row> read(byte[] file, List<String> errors) {
        Map<String, Row> rows = new LinkedHashMap<>();
        try (CSVParser parser = CSVParser.parse(new StringReader(decode(file)), FORMAT)) {
            if (!parser.getHeaderMap().keySet().containsAll(COLUMNS)) {
                throw badRequest("The first line must have these columns: " + String.join(", ", COLUMNS));
            }
            for (CSVRecord csv : parser) {
                long line = parser.getCurrentLineNumber();
                if (rows.size() >= MAX_ROWS) {
                    throw badRequest("The file has more than " + MAX_ROWS + " voters. Split it into smaller files.");
                }
                if (!csv.isConsistent()) {
                    errors.add("Line " + line + ": wrong number of columns");
                    continue;
                }
                Row row = new Row(line, normalId(csv.get("voter_id")), csv.get("full_name"), csv.get("state"),
                        csv.get("constituency"));
                if (!row.voterId().matches(RegisterRequest.VOTER_ID)) {
                    errors.add("Line " + line + ": the voter ID " + RegisterRequest.VOTER_ID_MESSAGE);
                } else if (row.fullName().isBlank() || row.fullName().length() > 100) {
                    errors.add("Line " + line + ": the full name must be 1 to 100 characters");
                } else if (rows.putIfAbsent(row.voterId(), row) != null) {
                    errors.add("Line " + line + ": " + row.voterId() + " is in the file twice");
                }
            }
        } catch (IOException | UncheckedIOException | IllegalArgumentException e) {
            throw badRequest("The file is not a valid CSV file");
        }
        if (rows.isEmpty() && errors.isEmpty()) {
            throw badRequest("The file has no voters");
        }
        return rows;
    }

    private static String decode(byte[] file) throws IOException {
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file)).toString();
            return text.startsWith("\uFEFF") ? text.substring(1) : text; // Excel adds this mark
        } catch (CharacterCodingException e) {
            throw badRequest("Save the file as CSV UTF-8 and try again");
        }
    }

    private static ApiException rejected(List<String> errors) {
        String shown = errors.stream().limit(ERRORS_SHOWN).collect(Collectors.joining(". "));
        int more = errors.size() - ERRORS_SHOWN;
        return badRequest("Nothing was imported. " + shown + (more > 0 ? ". And " + more + " more." : "."));
    }

    private static ApiException badRequest(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, message);
    }

    static String normalId(String voterId) {
        return voterId.strip().toUpperCase(Locale.ROOT);
    }

    /** Ignores capitals, dots and extra spaces, so "R. Devi" is the same as "r devi". */
    private static boolean sameName(String a, String b) {
        return normalName(a).equals(normalName(b));
    }

    private static String normalName(String name) {
        return name.replace('.', ' ').strip().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    private static String placeKey(String state, String name) {
        return (state + '\n' + name).toLowerCase(Locale.ROOT);
    }

    private record Row(long line, String voterId, String fullName, String state, String constituency) {
    }
}
