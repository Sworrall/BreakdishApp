package com.stephen.Tournament.RoundRobin;

import com.stephen.Tournament.*;
import com.stephen.Match.Match_Entity;
import jakarta.transaction.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class RoundRobin_Tournament_Service {
    private static final Logger log = LoggerFactory.getLogger(RoundRobin_Tournament_Service.class);
    private final Tournament_Service tournamentCommon;
    private final Tournament_Repository tournamentRepository;
    private final Tournament_Match_Repository tournamentMatchRepository;

    public RoundRobin_Tournament_Service(Tournament_Service tournamentCommon,
                       Tournament_Repository tournamentRepository,
                       Tournament_Match_Repository tournamentMatchRepository) {
        this.tournamentCommon = tournamentCommon;
        this.tournamentRepository = tournamentRepository;
        this.tournamentMatchRepository = tournamentMatchRepository;
    }


    /** Creates and persists fixtures for a round-robin tournament. */
    @Transactional
    public Tournament_RoundRobin createRoundRobin(Tournament_RoundRobin_Request request) {
        List<Long> partyIds = new ArrayList<>(request.getPartyIds());
        if (partyIds.size() % 2 == 1) {
            partyIds.add(tournamentCommon.byeId());
            log.info("RoundRobin: odd party count — bye party injected");
        }
        Collections.shuffle(partyIds);

        Tournament_RoundRobin tournament = new Tournament_RoundRobin(
                partyIds,
                request.getPartyType(),
                request.getFrameCount(),
                request.getIsTwoLeg());
        tournamentRepository.save(tournament);

        // All pairs — each party plays every other party once
        int sequence = 0;
        for (int i = 0; i < partyIds.size(); i++) {
            for (int j = i + 1; j < partyIds.size(); j++) {
                Match_Entity match = tournamentCommon.createTournamentMatch(partyIds.get(i), partyIds.get(j),
                        request.getPartyType(), request.getFrameCount());
                if (match.isBye()) tournamentCommon.resolveByeMatch(match);
                tournamentMatchRepository.save(
                        new Tournament_Match(tournament, match, 0, sequence++));
            }
        }

        log.info("RoundRobin tournament {} created with {} fixtures",
                tournament.getId(), sequence);
        return tournament;
    }

}
