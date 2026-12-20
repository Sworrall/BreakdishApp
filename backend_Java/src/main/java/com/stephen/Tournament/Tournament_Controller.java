package com.stephen.Tournament;

import com.stephen.Tournament.GroupStage.GroupStage_Tournament_Service;
import com.stephen.Tournament.GroupStage.Tournament_GroupStage;
import com.stephen.Tournament.GroupStage.Tournament_GroupStage_Request;
import com.stephen.Tournament.Killer.Killer_Tournament_Service;
import com.stephen.Tournament.Killer.Tournament_Killer;
import com.stephen.Tournament.Killer.Tournament_Killer_Request;
import com.stephen.Tournament.KO.KO_Tournament_Service;
import com.stephen.Tournament.KO.Tournament_KO;
import com.stephen.Tournament.KO.Tournament_KO_Request;
import com.stephen.Tournament.RoundRobin.RoundRobin_Tournament_Service;
import com.stephen.Tournament.RoundRobin.Tournament_RoundRobin;
import com.stephen.Tournament.RoundRobin.Tournament_RoundRobin_Request;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/tournament")
public class Tournament_Controller {

    private static final Logger log = LoggerFactory.getLogger(Tournament_Controller.class);

    private final Tournament_Service tournamentService;
    private final KO_Tournament_Service koTournamentService;
    private final RoundRobin_Tournament_Service roundRobinTournamentService;
    private final Killer_Tournament_Service killerTournamentService;
    private final GroupStage_Tournament_Service groupStageTournamentService;

    public Tournament_Controller(Tournament_Service tournamentService,
                                 KO_Tournament_Service koTournamentService,
                                 RoundRobin_Tournament_Service roundRobinTournamentService,
                                 Killer_Tournament_Service killerTournamentService,
                                 GroupStage_Tournament_Service groupStageTournamentService) {
        this.tournamentService = tournamentService;
        this.koTournamentService = koTournamentService;
        this.roundRobinTournamentService = roundRobinTournamentService;
        this.killerTournamentService = killerTournamentService;
        this.groupStageTournamentService = groupStageTournamentService;
    }


    // -------------------------------------------------------------------------
    // CREATION
    // -------------------------------------------------------------------------

    @PostMapping("/roundrobin")
    public ResponseEntity<Tournament_RoundRobin> createRoundRobin(
            @RequestBody Tournament_RoundRobin_Request request) {
        log.info("POST /tournaments/roundrobin — partyType: {}, parties: {}, frames: {}",
                request.getPartyType(), request.getPartyIds().size(), request.getFrameCount());
        Tournament_RoundRobin tournament = roundRobinTournamentService.createRoundRobin(request);
        return ResponseEntity.ok(tournament);
    }

    @PostMapping("/ko")
    public ResponseEntity<Tournament_KO> createKO(
            @RequestBody Tournament_KO_Request request) {
        log.info("POST /tournaments/ko — partyType: {}, parties: {}, frames: {}",
                request.getPartyType(), request.getPartyIds().size(), request.getFrameCount());
        Tournament_KO tournament = koTournamentService.createKO(request);
        return ResponseEntity.ok(tournament);
    }

    @PostMapping("/killer")
    public ResponseEntity<Tournament_Killer> createKiller(
            @RequestBody Tournament_Killer_Request request) {
        log.info("POST /tournaments/killer — partyType: {}, parties: {}, random: {}",
                request.getPartyType(), request.getPartyIds().size(), request.isRandom());
        Tournament_Killer tournament = killerTournamentService.createKiller(request);
        return ResponseEntity.ok(tournament);
    }

    @PostMapping("/groupstage")
    public ResponseEntity<Tournament_GroupStage> createGroupStage(
            @RequestBody Tournament_GroupStage_Request request) {
        log.info("POST /tournaments/groupstage — partyType: {}, parties: {}, groups: {}",
                request.getPartyType(), request.getPartyIds().size(), request.getGroupCount());
        Tournament_GroupStage tournament = groupStageTournamentService.createGroupStage(request);
        return ResponseEntity.ok(tournament);
    }


    // -------------------------------------------------------------------------
    // READS
    // -------------------------------------------------------------------------

    @GetMapping("/{tournamentId}")
    public ResponseEntity<Tournament_Entity> getById(@PathVariable Long tournamentId) {
        return ResponseEntity.ok(tournamentService.getById(tournamentId));
    }

    @GetMapping
    public ResponseEntity<List<Tournament_Entity>> getAll() {
        return ResponseEntity.ok(tournamentService.getAll());
    }

    @GetMapping("/party-type/{partyType}")
    public ResponseEntity<List<Tournament_Entity>> getByPartyType(
            @PathVariable PartyType partyType) {
        return ResponseEntity.ok(tournamentService.getByPartyType(partyType));
    }

    @GetMapping("/incomplete")
    public ResponseEntity<List<Tournament_Entity>> getIncomplete() {
        return ResponseEntity.ok(tournamentService.getIncomplete());
    }

    /**
     * Returns all fixtures for a tournament, grouped by round/group index.
     * Reconstructs the original matchList structure for the client.
     */
    @GetMapping("/{tournamentId}/fixtures")
    public ResponseEntity<Map<Integer, List<Tournament_Match>>> getFixtures(
            @PathVariable Long tournamentId) {
        return ResponseEntity.ok(tournamentService.getFixturesByRound(tournamentId));
    }

    /**
     * Returns fixtures for a specific round or group index.
     */
    @GetMapping("/{tournamentId}/fixtures/round/{roundNumber}")
    public ResponseEntity<List<Tournament_Match>> getFixturesForRound(
            @PathVariable Long tournamentId,
            @PathVariable int roundNumber) {
        return ResponseEntity.ok(tournamentService.getFixturesForRound(tournamentId, roundNumber));
    }


    // -------------------------------------------------------------------------
    // PROGRESSION
    // -------------------------------------------------------------------------

    /**
     * Advances a KO tournament to the next round.
     * Validates all current round matches are complete before advancing.
     * Marks the tournament complete and resolves the podium when the final round is done.
     */
    @PostMapping("/{tournamentId}/ko/advance")
    public ResponseEntity<Tournament_KO> advanceKORound(@PathVariable Long tournamentId) {
        log.info("POST /tournaments/{}/ko/advance", tournamentId);
        return ResponseEntity.ok(koTournamentService.advanceKORound(tournamentId));
    }

    /**
     * Marks a RoundRobin, GroupStage, or Killer tournament complete.
     * Validates all matches are complete before marking.
     */
    @PostMapping("/{tournamentId}/complete")
    public ResponseEntity<Tournament_Entity> markComplete(@PathVariable Long tournamentId) {
        log.info("POST /tournaments/{}/complete", tournamentId);
        return ResponseEntity.ok(tournamentService.markComplete(tournamentId));
    }

    /**
     * Checks whether all matches in a tournament are complete.
     */
    @GetMapping("/{tournamentId}/complete/check")
    public ResponseEntity<Boolean> checkAllComplete(@PathVariable Long tournamentId) {
        return ResponseEntity.ok(tournamentService.checkAllComplete(tournamentId));
    }


    // -------------------------------------------------------------------------
    // PODIUM
    // -------------------------------------------------------------------------

    /**
     * Sets the podium positions for a tournament manually.
     * Body: ordered list of party Ids [place1, place2, place3, place4].
     */
    @PostMapping("/{tournamentId}/positions")
    public ResponseEntity<Tournament_Entity> setPositions(
            @PathVariable Long tournamentId,
            @RequestBody List<Long> positions) {
        log.info("POST /tournaments/{}/positions — {}", tournamentId, positions);
        return ResponseEntity.ok(tournamentService.setPositions(tournamentId, positions));
    }


    // -------------------------------------------------------------------------
    // PROMOTE / DEMOTE
    // -------------------------------------------------------------------------

    /**
     * Returns the top N promoted party Ids from a pre-ranked list.
     * The caller supplies the ranked list (from leaderboard/ranking service).
     */
    @PostMapping("/{tournamentId}/promote")
    public ResponseEntity<List<Long>> getPromoted(
            @PathVariable Long tournamentId,
            @RequestParam int count,
            @RequestBody List<Long> rankedPartyIds) {
        return ResponseEntity.ok(tournamentService.getPromoted(tournamentId, rankedPartyIds, count));
    }

    /**
     * Returns the bottom N demoted party Ids from a pre-ranked list.
     */
    @PostMapping("/{tournamentId}/demote")
    public ResponseEntity<List<Long>> getDemoted(
            @PathVariable Long tournamentId,
            @RequestParam int count,
            @RequestBody List<Long> rankedPartyIds) {
        return ResponseEntity.ok(tournamentService.getDemoted(tournamentId, rankedPartyIds, count));
    }


    // -------------------------------------------------------------------------
    // EXCEPTION HANDLING
    // -------------------------------------------------------------------------

    @ExceptionHandler(TournamentNotFoundException.class)
    public ResponseEntity<String> handleNotFound(TournamentNotFoundException ex) {
        return ResponseEntity.status(404).body(ex.getMessage());
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<String> handleIllegalState(IllegalStateException ex) {
        return ResponseEntity.status(409).body(ex.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<String> handleIllegalArgument(IllegalArgumentException ex) {
        return ResponseEntity.status(400).body(ex.getMessage());
    }
}
