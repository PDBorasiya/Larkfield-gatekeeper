package com.larkfield.gatekeeper.service;

import static com.larkfield.gatekeeper.constant.GatekeeperConstants.MEMBER_CSV_COLUMNS;

import com.larkfield.gatekeeper.entity.MemberEntity;
import com.larkfield.gatekeeper.repository.MemberRepository;
import com.larkfield.gatekeeper.util.CsvValues;
import java.io.BufferedReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

// Loads members.csv once so status checks can run against SQLite.
@Component
public class MemberCsvLoader implements ApplicationRunner {

    private final MemberRepository memberRepository;
    private final String membersCsvPath;

    public MemberCsvLoader(
            MemberRepository memberRepository,
            @Value("${gatekeeper.members-csv}") String membersCsvPath) {
        this.memberRepository = memberRepository;
        this.membersCsvPath = membersCsvPath;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        // Keep startup idempotent if members were already loaded.
        if (memberRepository.count() > 0) {
            return;
        }
        List<MemberEntity> members = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(Path.of(membersCsvPath))) {
            reader.readLine(); // Skip the CSV header.
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.isBlank()) {
                    members.add(parse(line));
                }
            }
        }
        memberRepository.saveAll(members);
    }

    private static MemberEntity parse(String line) {
        String[] columns = line.split(",", -1);
        if (columns.length != MEMBER_CSV_COLUMNS) {
            throw new IllegalArgumentException("members.csv row has unexpected column count");
        }
        MemberEntity member = new MemberEntity();
        member.setMemberId(columns[0]);
        member.setClientId(columns[1]);
        member.setProgram(columns[2]);
        member.setEnrolledAt(columns[3]);
        member.setStatus(columns[4]);
        member.setStatusChangedAt(CsvValues.blankToNull(columns[5]));
        member.setTimezone(CsvValues.blankToNull(columns[6]));
        member.setDeviceOs(CsvValues.blankToNull(columns[7]));
        return member;
    }
}
