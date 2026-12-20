package com.stephen.Tournament.Killer;

import com.stephen.Tournament.*;
import com.stephen.Match.Match_Entity;
import jakarta.transaction.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class Killer_Tournament_Service {
    private static final Logger log = LoggerFactory.getLogger(Killer_Tournament_Service.class);
    private final Tournament_Service tournamentCommon;
    private final Tournament_Repository tournamentRepository;
    private final Tournament_Match_Repository tournamentMatchRepository;

    public Killer_Tournament_Service(Tournament_Service tournamentCommon,
                       Tournament_Repository tournamentRepository,
                       Tournament_Match_Repository tournamentMatchRepository) {
        this.tournamentCommon = tournamentCommon;
        this.tournamentRepository = tournamentRepository;
        this.tournamentMatchRepository = tournamentMatchRepository;
    }


    /** Creates and persists the initial fixtures for a Killer tournament. */
    @Transactional
    public Tournament_Killer createKiller(Tournament_Killer_Request request) {
        List<Long> partyIds = new ArrayList<>(request.getPartyIds());
        if (partyIds.size() % 2 == 1) {
            partyIds.add(tournamentCommon.byeId());
            log.info("Killer: odd party count — bye party injected");
        }
        if (request.isRandom()) Collections.shuffle(partyIds);

        Tournament_Killer tournament = new Tournament_Killer(
                partyIds, request.getPartyType(), request.isRandom());
        tournamentRepository.save(tournament);

        // Sequential pairing — party[0] vs party[1], party[2] vs party[3], ...
        for (int i = 0; i < partyIds.size(); i += 2) {
            Match_Entity match = tournamentCommon.createTournamentMatch(partyIds.get(i), partyIds.get(i + 1),
                    request.getPartyType(), 1); // Killer: 1 frame per match
            if (match.isBye()) tournamentCommon.resolveByeMatch(match);
            tournamentMatchRepository.save(new Tournament_Match(tournament, match, 0, i / 2));
        }

        log.info("Killer tournament {} created with {} fixtures",
                tournament.getId(), partyIds.size() / 2);
        return tournament;
    }

}
