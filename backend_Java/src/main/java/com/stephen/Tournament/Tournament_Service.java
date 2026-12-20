package com.stephen.Tournament;

import com.stephen.Doubles.Doubles_Entity;
import com.stephen.Doubles.DoublesNotFoundException;
import com.stephen.Doubles.Doubles_Repository;
import com.stephen.Frame.Frame_Doubles;
import com.stephen.Frame.Frame_Repository;
import com.stephen.Frame.Frame_Singles;
import com.stephen.Match.*;
import com.stephen.Match.Match_Entity;
import com.stephen.Player.Player_Entity;
import com.stephen.Player.Player_Repository;
import com.stephen.Player.PlayerNotFoundException;
import com.stephen.Team.Team_Entity;
import com.stephen.Team.Team_Repository;
import com.stephen.Team.TeamNotFoundException;
import jakarta.transaction.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class Tournament_Service {

    private static final Logger log = LoggerFactory.getLogger(Tournament_Service.class);

    private final Tournament_Repository tournamentRepository;
    private final Tournament_Match_Repository tournamentMatchRepository;
    private final Match_Repository matchRepository;
    private final Match_Repository_Slot matchSlotRepository;
    private final Frame_Repository frameRepository;
    private final Player_Repository playerRepository;
    private final Doubles_Repository doublesRepository;
    private final Team_Repository teamRepository;

    /** Connects the service to repositories for tournaments, matches, and participants. */
    public Tournament_Service(Tournament_Repository tournamentRepository,
                              Tournament_Match_Repository tournamentMatchRepository,
                              Match_Repository matchRepository,
                              Match_Repository_Slot matchSlotRepository,
                              Frame_Repository frameRepository,
                              Player_Repository playerRepository,
                              Doubles_Repository doublesRepository,
                              Team_Repository teamRepository) {
        this.tournamentRepository = tournamentRepository;
        this.tournamentMatchRepository = tournamentMatchRepository;
        this.matchRepository = matchRepository;
        this.matchSlotRepository = matchSlotRepository;
        this.frameRepository = frameRepository;
        this.playerRepository = playerRepository;
        this.doublesRepository = doublesRepository;
        this.teamRepository = teamRepository;
    }


    /** Loads one tournament or throws when its ID does not exist. */
    public Tournament_Entity getById(Long tournamentId) {
        return tournamentRepository.findById(tournamentId)
                .orElseThrow(() -> new TournamentNotFoundException(tournamentId));
    }

    /** Returns every tournament. */
    public List<Tournament_Entity> getAll() {
        return tournamentRepository.findAll();
    }

    /** Returns tournaments that use the requested party type. */
    public List<Tournament_Entity> getByPartyType(PartyType partyType) {
        return tournamentRepository.findByPartyType(partyType);
    }

    /** Returns tournaments that have not been marked complete. */
    public List<Tournament_Entity> getIncomplete() {
        return tournamentRepository.findByIsCompleteFalse();
    }

    /** Returns a tournament's fixtures grouped by round or group index. */
    public Map<Integer, List<Tournament_Match>> getFixturesByRound(Long tournamentId) {
        List<Tournament_Match> all = tournamentMatchRepository
                .findByTournamentIdOrderByRoundNumberAscSequenceAsc(tournamentId);
        return all.stream().collect(Collectors.groupingBy(Tournament_Match::getRoundNumber));
    }

    /** Returns the fixtures in one tournament round or group. */
    public List<Tournament_Match> getFixturesForRound(Long tournamentId, int roundNumber) {
        return tournamentMatchRepository
                .findByTournamentIdAndRoundNumberOrderBySequenceAsc(tournamentId, roundNumber);
    }

    /** Checks whether every fixture linked to a tournament has been played. */
    @Transactional
    public boolean checkAllComplete(Long tournamentId) {
        List<Tournament_Match> all = tournamentMatchRepository
                .findByTournamentIdOrderByRoundNumberAscSequenceAsc(tournamentId);
        return !all.isEmpty() && all.stream()
                .map(Tournament_Match::getMatch)
                .allMatch(match -> match != null && match.isPlayed());
    }

    /** Marks a tournament complete after confirming all its fixtures are played. */
    @Transactional
    public Tournament_Entity markComplete(Long tournamentId) {
        Tournament_Entity tournament = getById(tournamentId);
        if (!checkAllComplete(tournamentId)) {
            log.warn("Tournament {}: cannot mark complete — unplayed matches remain", tournamentId);
            throw new IllegalStateException("Not all matches are complete for tournament " + tournamentId);
        }
        tournament.setComplete(true);
        tournamentRepository.save(tournament);
        log.info("Tournament {} marked complete", tournamentId);
        return tournament;
    }

    /** Saves the ordered participant IDs supplied for the tournament podium. */
    @Transactional
    public Tournament_Entity setPositions(Long tournamentId, List<Long> positions) {
        Tournament_Entity tournament = getById(tournamentId);
        tournament.setPositions(positions);
        tournamentRepository.save(tournament);
        log.info("Tournament {} positions set: {}", tournamentId, positions);
        return tournament;
    }

    /** Returns the first requested number of IDs from the caller's ranking. */
    public List<Long> getPromoted(Long tournamentId, List<Long> rankedPartyIds, int promoteCount) {
        if (!checkAllComplete(tournamentId)) {
            throw new IllegalStateException("Cannot get promoted parties — not all matches complete");
        }
        if (promoteCount > rankedPartyIds.size()) {
            throw new IllegalArgumentException("promoteCount exceeds number of ranked parties");
        }
        return new ArrayList<>(rankedPartyIds.subList(0, promoteCount));
    }

    /** Returns the last requested number of IDs from the caller's ranking. */
    public List<Long> getDemoted(Long tournamentId, List<Long> rankedPartyIds, int demoteCount) {
        if (!checkAllComplete(tournamentId)) {
            throw new IllegalStateException("Cannot get demoted parties — not all matches complete");
        }
        if (demoteCount > rankedPartyIds.size()) {
            throw new IllegalArgumentException("demoteCount exceeds number of ranked parties");
        }
        return new ArrayList<>(rankedPartyIds.subList(rankedPartyIds.size() - demoteCount,
                rankedPartyIds.size()));
    }

    /** Builds a tournament match and creates its scoring slots and ready-to-play frames. */
    public Match_Entity createTournamentMatch(Long party1Id, Long party2Id,
                                              PartyType partyType, int frameCount) {
        if (frameCount < 1) {
            throw new IllegalArgumentException("A tournament match must have at least one frame");
        }

        Match_Entity match = switch (partyType) {
            case SINGLES -> {
                Player_Entity p1 = isBye(party1Id) ? null : playerRepository.findById(party1Id)
                        .orElseThrow(() -> new PlayerNotFoundException(party1Id));
                Player_Entity p2 = isBye(party2Id) ? null : playerRepository.findById(party2Id)
                        .orElseThrow(() -> new PlayerNotFoundException(party2Id));
                Match_Singles m = (p1 == null || p2 == null)
                        ? new Match_Singles(p1 != null ? p1 : p2)
                        : new Match_Singles(p1, p2);
                m.setBye(p1 == null || p2 == null);
                yield m;
            }
            case DOUBLES -> {
                Doubles_Entity d1 = isBye(party1Id) ? null : doublesRepository.findById(party1Id)
                        .orElseThrow(() -> new DoublesNotFoundException(party1Id));
                Doubles_Entity d2 = isBye(party2Id) ? null : doublesRepository.findById(party2Id)
                        .orElseThrow(() -> new DoublesNotFoundException(party2Id));
                Match_Doubles m = (d1 == null || d2 == null)
                        ? new Match_Doubles(d1 != null ? d1 : d2)
                        : new Match_Doubles(d1, d2);
                m.setBye(d1 == null || d2 == null);
                yield m;
            }
            case TEAM -> {
                Team_Entity t1 = isBye(party1Id) ? null : teamRepository.findById(party1Id)
                        .orElseThrow(() -> new TeamNotFoundException(party1Id));
                Team_Entity t2 = isBye(party2Id) ? null : teamRepository.findById(party2Id)
                        .orElseThrow(() -> new TeamNotFoundException(party2Id));
                Match_Team m = (t1 == null || t2 == null)
                        ? new Match_Team(t1 != null ? t1 : t2)
                        : new Match_Team(t1, t2);
                m.setBye(t1 == null || t2 == null);
                yield m;
            }
        };
        match.setFrameCount(frameCount);
        matchRepository.save(match);

        // Bye matches are resolved by the tournament format and have no playable frames.
        if (!match.isBye()) {
            for (int slotNumber = 1; slotNumber <= frameCount; slotNumber++) {
                Match_Slot slot = matchSlotRepository.save(new Match_Slot(match, slotNumber));

                if (match instanceof Match_Singles singles) {
                    slot.assignPlayerA(singles.getPlayerA());
                    slot.assignPlayerB(singles.getPlayerB());
                    Frame_Singles frame = singles.hasTeamContext()
                            ? new Frame_Singles(singles.getPlayerA(), singles.getPlayerB(),
                                    singles.getTeamA(), singles.getTeamB())
                            : new Frame_Singles(singles.getPlayerA(), singles.getPlayerB());
                    frameRepository.save(frame);
                    slot.linkFrame(frame);
                    slot.markReady();
                } else if (match instanceof Match_Doubles doubles) {
                    Frame_Doubles frame = new Frame_Doubles(
                            doubles.getDoublesA(), doubles.getDoublesB());
                    frameRepository.save(frame);
                    slot.linkFrame(frame);
                    slot.markReady();
                }

                // Team frames wait for the two players to be assigned to this slot.
                matchSlotRepository.save(slot);
            }
        }
        return match;
    }

    /** Returns the sentinel ID used to represent a bye participant. */
    public Long byeId() {
        return -1L;
    }

    /** Reports whether a participant ID is the bye sentinel. */
    public boolean isBye(Long partyId) {
        return partyId != null && partyId.equals(-1L);
    }

    /** Marks a tournament bye as played and records its only real participant as the winner. */
    public void resolveByeMatch(Match_Entity match) {
        if (!match.isBye()) {
            throw new IllegalArgumentException("Cannot resolve a match that is not a bye");
        }

        switch (match) {
            case Match_Singles singles -> {
                Player_Entity winner = singles.getPlayerA() != null
                        ? singles.getPlayerA() : singles.getPlayerB();
                if (winner != null) singles.setWinner(winner);
                else match.setDraw(true);
            }
            case Match_Doubles doubles -> {
                Doubles_Entity winner = doubles.getDoublesA() != null
                        ? doubles.getDoublesA() : doubles.getDoublesB();
                if (winner != null) doubles.setWinner(winner);
                else match.setDraw(true);
            }
            case Match_Team team -> {
                Team_Entity winner = team.getTeamA() != null
                        ? team.getTeamA() : team.getTeamB();
                if (winner != null) team.setWinner(winner);
                else match.setDraw(true);
            }
            default -> throw new IllegalArgumentException(
                    "Unsupported bye match type: " + match.getClass().getSimpleName());
        }

        match.setPlayed(true);
        matchRepository.save(match);
    }

}
