package com.stephen.Tournament.GroupStage;

import com.stephen.Tournament.*;
import com.stephen.Match.Match_Entity;
import jakarta.transaction.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class GroupStage_Tournament_Service {
    private static final Logger log = LoggerFactory.getLogger(GroupStage_Tournament_Service.class);
    private final Tournament_Service tournamentCommon;
    private final Tournament_Repository tournamentRepository;
    private final Tournament_Match_Repository tournamentMatchRepository;

    public GroupStage_Tournament_Service(
            Tournament_Service tournamentCommon,
            Tournament_Repository tournamentRepository,
            Tournament_Match_Repository tournamentMatchRepository,
            Tournament_Match_Slot_Repository tournamentMatchSlotRepository) {
        this.tournamentCommon = tournamentCommon;
        this.tournamentRepository = tournamentRepository;
        this.tournamentMatchRepository = tournamentMatchRepository;
    }


    /** Splits participants into groups and creates round-robin fixtures within each group. */
    @Transactional
    public Tournament_GroupStage createGroupStage(Tournament_GroupStage_Request request) {
        int groupCount = request.getGroupCount();
        if (groupCount < 1) {
            throw new IllegalArgumentException("Group count must be at least one");
        }
        PartyType partyType = request.getPartyType();
        int frameCount = request.getFrameCount();
        List<Long> partyIds = preparePartyList(request);


        if (partyIds.size() < 4) {
            log.error("GroupStage requires at least 4 parties, received {}", partyIds.size());
            throw new IllegalArgumentException("GroupStage requires at least 4 parties");
        }

        // Pad to 4 * groupCount minimum
        while (partyIds.size() < 4 * groupCount) {
            partyIds.add(tournamentCommon.byeId());
            log.info("GroupStage: bye participants injected, size now {}", partyIds.size());
        }

        if (request.isRandom()) Collections.shuffle(partyIds);

        Tournament_GroupStage tournament = new Tournament_GroupStage(
                partyIds,
                partyType,
                request.getGroupCount(),
                frameCount,
                request.isRandom());
        tournamentRepository.save(tournament);

        scaffoldGroupSlots(tournament, request);
        tournamentRepository.save(tournament);

        log.info("GroupStage tournament {} created. Groups: {}, parties: {}",
                tournament.getId(),
                groupCount,
                partyIds.size());
        return tournament;
    }

    // PREP
    private List<Long> preparePartyList(Tournament_GroupStage_Request request){
        List<Long> partyIds = new ArrayList<>(request.getPartyIds());

        while (!(partyIds.size() % request.getGroupCount() == 0)) {
            partyIds.add(tournamentCommon.byeId());
        }
        if (request.isRandom()) Collections.shuffle(partyIds);
        return partyIds;
    }

    private void scaffoldGroupSlots(
            Tournament_GroupStage tournament,
            Tournament_GroupStage_Request request){

        int groupCount = request.getGroupCount();
        PartyType partyType = request.getPartyType();
        int frameCount = request.getFrameCount();
        List<Long> partyIds = tournament.getPartyIds();
        // Distribute parties into groups and generate round-robin fixtures per group
        int partiesPerGroup = partyIds.size() / groupCount;
        // group loop
        for (int i = 0; i < groupCount; i++) {
            List<Long> group = partyIds.subList(i * partiesPerGroup, (i + 1) * partiesPerGroup);
            int sequence = 0;
            // size of group loop
            for (int j = 0; j < group.size(); j++) {
                for (int k = j + 1; k < group.size(); k++) {
                    Match_Entity match = tournamentCommon.createTournamentMatch(
                            group.get(j),
                            group.get(k),
                            partyType,
                            frameCount);
                    if (match.isBye()) tournamentCommon.resolveByeMatch(match);
                    // roundNumber = group index
                    tournamentMatchRepository.save(new Tournament_Match(
                            tournament,
                            match,
                            i,
                            sequence++));
                }
            }
            log.info("GroupStage tournament {}: group {} fixtures generated", tournament.getId(), i);
        }
    }

}
