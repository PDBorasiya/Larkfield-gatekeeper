package com.larkfield.gatekeeper.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.larkfield.gatekeeper.entity.ControlEventEntity;
import com.larkfield.gatekeeper.repository.ControlEventRepository;
import java.io.BufferedReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

// Loads control_events.jsonl once so pause checks can run against SQLite.
@Component
public class ControlEventLoader implements ApplicationRunner {

    private final ControlEventRepository controlEventRepository;
    private final ObjectMapper objectMapper;
    private final String controlEventsPath;

    public ControlEventLoader(
            ControlEventRepository controlEventRepository,
            ObjectMapper objectMapper,
            @Value("${gatekeeper.control-events}") String controlEventsPath) {
        this.controlEventRepository = controlEventRepository;
        this.objectMapper = objectMapper;
        this.controlEventsPath = controlEventsPath;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        // Keep startup idempotent if control events were already loaded.
        if (controlEventRepository.count() > 0) {
            return;
        }
        List<ControlEventEntity> events = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(Path.of(controlEventsPath))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.isBlank()) {
                    events.add(objectMapper.readValue(line, ControlEventEntity.class));
                }
            }
        }
        controlEventRepository.saveAll(events);
    }
}
