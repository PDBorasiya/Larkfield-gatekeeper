package com.larkfield.gatekeeper.service;

import static com.larkfield.gatekeeper.constant.GatekeeperConstants.CONSENT_CSV_COLUMNS;

import com.larkfield.gatekeeper.entity.ConsentEventEntity;
import com.larkfield.gatekeeper.repository.ConsentEventRepository;
import java.io.BufferedReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

// Loads consent_events.csv once so opt-out checks can run against SQLite.
@Component
public class ConsentCsvLoader implements ApplicationRunner {

    private final ConsentEventRepository consentEventRepository;
    private final String consentCsvPath;

    public ConsentCsvLoader(
            ConsentEventRepository consentEventRepository,
            @Value("${gatekeeper.consent-csv}") String consentCsvPath) {
        this.consentEventRepository = consentEventRepository;
        this.consentCsvPath = consentCsvPath;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        // Keep startup idempotent if consent events were already loaded.
        if (consentEventRepository.count() > 0) {
            return;
        }
        List<ConsentEventEntity> events = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(Path.of(consentCsvPath))) {
            reader.readLine(); // Skip the CSV header.
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.isBlank()) {
                    events.add(parse(line));
                }
            }
        }
        consentEventRepository.saveAll(events);
    }

    private static ConsentEventEntity parse(String line) {
        String[] columns = line.split(",", -1);
        if (columns.length != CONSENT_CSV_COLUMNS) {
            throw new IllegalArgumentException("consent_events.csv row has unexpected column count");
        }
        ConsentEventEntity event = new ConsentEventEntity();
        event.setMemberId(columns[0]);
        event.setChannel(columns[1]);
        event.setEvent(columns[2]);
        event.setOccurredAt(columns[3]);
        event.setSource(columns[4]);
        return event;
    }
}
