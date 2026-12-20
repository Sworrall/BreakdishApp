package com.stephen.Tournament.KO;

import com.stephen.Tournament.*;
import com.stephen.Match.*;
import com.stephen.Match.Match_Entity;
import jakarta.transaction.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class KO_Tournament_Service {
    private static final Logger log = LoggerFactory.getLogger(KO_Tournament_Service.class);
    private final Tournament_Service tournamentCommon;
    private final Tournament_Repository tournamentRepository;
    private final Tournament_Match_Repository tournamentMatchRepository;
    private final Tournament_Match_Slot_Repository tournamentMatchSlotRepository;

    public KO_Tournament_Service(
            Tournament_Service tournamentCommon,
            Tournament_Repository tournamentRepository,
            Tournament_Match_Repository tournamentMatchRepository,
            Tournament_Match_Slot_Repository tournamentMatchSlotRepository) {
        this.tournamentCommon = tournamentCommon;
        this.tournamentRepository = tournamentRepository;
        this.tournamentMatchRepository = tournamentMatchRepository;
        this.tournamentMatchSlotRepository = tournamentMatchSlotRepository;
    }

    private boolean isPowerOf2(int n) {
        return n > 0 && (n & (n - 1)) == 0;
    }

    private int getRounds(int partyCount) {
        int rounds = 0;
        int size = partyCount;
        while (size > 1) { rounds++; size /= 2; }
        return rounds;
    }


    /** Creates a knockout tournament and builds the bracket fixtures it can determine. */
    @Transactional
    public Tournament_KO createKO(Tournament_KO_Request request) {
        List<Long> partyIds = preparePartyList(request.getPartyIds());
        PartyType partyType = request.getPartyType();
        int frameCount = request.getFrameCount();

        Tournament_KO tournament = new Tournament_KO(partyIds, partyType, frameCount);
        tournamentRepository.save(tournament);

        scaffoldKORounds(tournament, partyIds, partyType, frameCount);
        tournamentRepository.save(tournament);

        return tournament;
    }

    private List<Long> preparePartyList(List<Long> partiesList){
        List<Long> partyIds = new ArrayList<>(partiesList);
        while (!isPowerOf2(partyIds.size())) {
            partyIds.add(tournamentCommon.byeId());
        }
        if (partyIds.size() < 4) {
            log.error("KO tournament requires at least 4 parties, received {}", partyIds.size());
            throw new IllegalArgumentException("KO tournament requires at least 4 parties");
        }
        Collections.shuffle(partyIds);
        return partyIds;
    }

    /** Creates first-round matches and empty later-round fixtures linked to their feeder matches. */
    private void scaffoldKORounds(
            Tournament_KO tournament,
            List<Long> firstRoundParties,
            PartyType partyType,
            int frameCount) {

        int roundNumber = 0;
        List<Tournament_Match> previousRound = new ArrayList<>();

        for (int i = 0; i < firstRoundParties.size(); i += 2) {
            Long partyA = firstRoundParties.get(i);
            Long partyB = firstRoundParties.get(i + 1);
            Match_Entity match = tournamentCommon.createTournamentMatch(
                    partyA, partyB, partyType, frameCount);
            if (match.isBye()) tournamentCommon.resolveByeMatch(match);

            Tournament_Match fixture = tournamentMatchRepository.save(
                    new Tournament_Match(tournament, match, roundNumber, i / 2));
            tournamentMatchSlotRepository.save(new Tournament_Match_Slot(fixture, 1, partyA, null));
            tournamentMatchSlotRepository.save(new Tournament_Match_Slot(fixture, 2, partyB, null));
            previousRound.add(fixture);
        }

        roundNumber++;
        while (previousRound.size() > 1) {
            List<Tournament_Match> nextRound = new ArrayList<>();
            for (int matchIndex = 0; matchIndex < previousRound.size() / 2; matchIndex++) {
                Tournament_Match fixture = tournamentMatchRepository.save(
                        new Tournament_Match(tournament, null, roundNumber, matchIndex));
                Tournament_Match sourceA = previousRound.get(matchIndex * 2);
                Tournament_Match sourceB = previousRound.get(matchIndex * 2 + 1);
                tournamentMatchSlotRepository.save(
                        new Tournament_Match_Slot(fixture, 1, null, sourceA));
                tournamentMatchSlotRepository.save(
                        new Tournament_Match_Slot(fixture, 2, null, sourceB));
                nextRound.add(fixture);
            }
            previousRound.clear();
            previousRound = nextRound;
            roundNumber++;
        }

        // Propagate first-round byes after every destination slot has been created.
        tournamentMatchRepository.findByTournamentIdAndRoundNumberOrderBySequenceAsc(
                        tournament.getId(), 0).stream()
                .filter(fixture -> fixture.getMatch().isBye())
                .forEach(this::propagateKOWinner);
    }


    /** Assigns a completed fixture's winner to its destination slot and readies that match. */
    @Transactional
    public void recordKOMatchResult(Long matchId) {
        tournamentMatchRepository.findByMatchId(matchId).ifPresent(fixture -> {
            if (fixture.getTournament() instanceof Tournament_KO tournament) {
                propagateKOWinner(fixture);
                completeKOIfReady(tournament);
            }
        });
    }

    /** Checks the current knockout round and completes the tournament when it is final. */
    @Transactional
    public Tournament_KO advanceKORound(Long tournamentId) {
        Tournament_Entity tournament = tournamentCommon.getById(tournamentId);
        if (!(tournament instanceof Tournament_KO ko)) {
            throw new IllegalArgumentException("Tournament " + tournamentId + " is not a KO tournament");
        }
        if (ko.isComplete()) {
            log.warn("KO tournament {} is already complete", tournamentId);
            return ko;
        }

        Integer highestRound = tournamentMatchRepository.findMaxRoundNumber(tournamentId);
        if (highestRound == null) {
            throw new IllegalStateException("No fixtures found for tournament " + tournamentId);
        }
        int totalRounds = getRounds(ko.getPartyIds().size());
        for (int round = 0; round < totalRounds; round++) {
            List<Tournament_Match> fixtures = tournamentMatchRepository
                    .findByTournamentIdAndRoundNumberOrderBySequenceAsc(tournamentId, round);
            boolean allComplete = !fixtures.isEmpty() && fixtures.stream()
                    .map(Tournament_Match::getMatch)
                    .allMatch(match -> match != null && match.isPlayed());
            if (!allComplete) {
                throw new IllegalStateException("Not all matches in round " + round + " are complete");
            }
            if (round == totalRounds - 1) {
                resolveKOPodium(ko, fixtures);
                ko.setComplete(true);
                tournamentRepository.save(ko);
                log.info("KO tournament {} complete. Winner: {}", tournamentId, ko.getPlace1Id());
            }
        }

        return ko;
    }

    private void propagateKOWinner(Tournament_Match completedFixture) {
        Tournament_KO tournament = (Tournament_KO) completedFixture.getTournament();
        Tournament_Match current = completedFixture;
        int finalRound = getRounds(tournament.getPartyIds().size()) - 1;

        while (current.getRoundNumber() < finalRound) {
            Match_Entity sourceMatch = current.getMatch();
            Long winnerId = extractWinnerId(sourceMatch);
            if (winnerId == null && sourceMatch.isBye()) winnerId = tournamentCommon.byeId();
            if (winnerId == null) return;

            Tournament_Match_Slot destinationSlot = tournamentMatchSlotRepository
                    .findBySourceMatchId(current.getId()).orElse(null);
            if (destinationSlot == null) return;
            destinationSlot.setParticipantId(winnerId);
            tournamentMatchSlotRepository.save(destinationSlot);

            Tournament_Match destination = destinationSlot.getTournamentMatch();
            List<Tournament_Match_Slot> destinationSlots = tournamentMatchSlotRepository
                    .findByTournamentMatchIdOrderBySlotNumberAsc(destination.getId());
            if (destinationSlots.size() != 2 || destinationSlots.stream()
                    .anyMatch(slot -> slot.getParticipantId() == null)) return;

            Long partyA = destinationSlots.get(0).getParticipantId();
            Long partyB = destinationSlots.get(1).getParticipantId();
            Match_Entity nextMatch = tournamentCommon.createTournamentMatch(
                    partyA, partyB, tournament.getPartyType(), tournament.getFrameCount());
            if (nextMatch.isBye()) tournamentCommon.resolveByeMatch(nextMatch);
            destination.setMatch(nextMatch);
            tournamentMatchRepository.save(destination);

            if (!nextMatch.isBye()) return;
            current = destination;
        }
        completeKOIfReady(tournament);
    }

    /** Sets the podium and complete flag once the final knockout fixture has finished. */
    private void completeKOIfReady(Tournament_KO tournament) {
        if (tournament.isComplete()) return;
        int finalRound = getRounds(tournament.getPartyIds().size()) - 1;
        List<Tournament_Match> finalFixtures = tournamentMatchRepository
                .findByTournamentIdAndRoundNumberOrderBySequenceAsc(tournament.getId(), finalRound);
        if (finalFixtures.size() != 1 || finalFixtures.getFirst().getMatch() == null
                || !finalFixtures.getFirst().getMatch().isPlayed()) return;

        resolveKOPodium(tournament, finalFixtures);
        tournament.setComplete(true);
        tournamentRepository.save(tournament);
    }

    /** Copies final and semi-final match results into the tournament podium. */
    private void resolveKOPodium(Tournament_KO tournament, List<Tournament_Match> finalRoundFixtures) {
        if (finalRoundFixtures.size() == 1) {
            Match_Entity finalMatch = finalRoundFixtures.getFirst().getMatch();
            tournament.setPlace1Id(extractWinnerId(finalMatch));
            tournament.setPlace2Id(extractLoserId(finalMatch));
        }

        Integer finalRound = tournamentMatchRepository.findMaxRoundNumber(tournament.getId());
        if (finalRound != null && finalRound > 0) {
            List<Tournament_Match> semiFinals = tournamentMatchRepository
                    .findByTournamentIdAndRoundNumberOrderBySequenceAsc(
                            tournament.getId(), finalRound - 1);
            if (semiFinals.size() >= 2) {
                tournament.setPlace3Id(extractLoserId(semiFinals.get(0).getMatch()));
                tournament.setPlace4Id(extractLoserId(semiFinals.get(1).getMatch()));
            }
        }
    }

    /** Gets the winner's ID from a supported match subtype, if present. */
    private Long extractWinnerId(Match_Entity match) {
        return switch (match) {
            case Match_Singles m -> m.getWinner() != null ? m.getWinner().getId() : null;
            case Match_Doubles m -> m.getWinner() != null ? m.getWinner().getId() : null;
            case Match_Team m    -> m.getWinner() != null ? m.getWinner().getId() : null;
            default -> null;
        };
    }

    /** Gets the loser's ID from a supported match subtype, if present. */
    private Long extractLoserId(Match_Entity match) {
        return switch (match) {
            case Match_Singles m -> m.getLoser() != null ? m.getLoser().getId() : null;
            case Match_Doubles m -> m.getLoser() != null ? m.getLoser().getId() : null;
            case Match_Team m    -> m.getLoser() != null ? m.getLoser().getId() : null;
            default -> null;
        };
    }

}
