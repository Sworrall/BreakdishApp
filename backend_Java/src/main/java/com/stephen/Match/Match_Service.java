package com.stephen.Match;

import com.stephen.Doubles.Doubles_Entity;
import com.stephen.Doubles.Doubles_Repository;
import com.stephen.Frame.Frame_Doubles;
import com.stephen.Frame.Frame_Repository;
import com.stephen.Frame.Frame_Singles;
import com.stephen.Player.Player_Entity;
import com.stephen.Player.Player_Repository;
import com.stephen.Player.PlayerNotFoundException;
import com.stephen.Team.Team_Entity;
import com.stephen.Team.Team_Repository;
import com.stephen.Team.TeamNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class Match_Service {

    private final Match_Repository matchRepo;
    private final Match_Repository_Slot slotRepo;
    private final Frame_Repository frameRepo;
    private final Player_Repository playerRepo;
    private final Team_Repository teamRepo;
    private final Doubles_Repository doublesRepo;

    public Match_Service(Match_Repository matchRepo,
                         Match_Repository_Slot slotRepo,
                         Frame_Repository frameRepo,
                         Player_Repository playerRepo,
                         Team_Repository teamRepo,
                         Doubles_Repository doublesRepo) {
        this.matchRepo = matchRepo;
        this.slotRepo = slotRepo;
        this.frameRepo = frameRepo;
        this.playerRepo = playerRepo;
        this.teamRepo = teamRepo;
        this.doublesRepo = doublesRepo;
    }

    // --- CREATE ---
    @Transactional
    public Match_Singles createSinglesMatch(Match_Request_Singles req) {
        Player_Entity playerA = playerRepo.findById(req.getPlayerAId())
                .orElseThrow(() -> new PlayerNotFoundException(req.getPlayerAId()));
        Player_Entity playerB = playerRepo.findById(req.getPlayerBId())
                .orElseThrow(() -> new PlayerNotFoundException(req.getPlayerBId()));

        Match_Singles match;
        if (req.getTeamAId() != null && req.getTeamBId() != null) {
            Team_Entity teamA = teamRepo.findById(req.getTeamAId())
                    .orElseThrow(() -> new TeamNotFoundException(req.getTeamAId()));
            Team_Entity teamB = teamRepo.findById(req.getTeamBId())
                    .orElseThrow(() -> new TeamNotFoundException(req.getTeamBId()));
            match = new Match_Singles(playerA, playerB, teamA, teamB);
        } else {
            match = new Match_Singles(playerA, playerB);
        }
        match.setFrameCount(req.getFrameCount());
        matchRepo.save(match);
        createSlots(match, req.getFrameCount());
        return match;
    }

    @Transactional
    public Match_Doubles createDoublesMatch(Match_Request_Doubles req) {
        Doubles_Entity doublesA = doublesRepo.findById(req.getDoublesAid())
                .orElseThrow(() -> new RuntimeException("Doubles not found: " + req.getDoublesAid()));
        Doubles_Entity doublesB = doublesRepo.findById(req.getDoublesBid())
                .orElseThrow(() -> new RuntimeException("Doubles not found: " + req.getDoublesBid()));

        Match_Doubles match = new Match_Doubles(doublesA, doublesB);
        match.setFrameCount(req.getFrameCount());
        matchRepo.save(match);
        createSlots(match, req.getFrameCount());
        return match;
    }

    @Transactional
    public Match_Team createTeamMatch(Match_Request_Team req) {
        Team_Entity teamA = teamRepo.findById(req.getTeamAid())
                .orElseThrow(() -> new TeamNotFoundException(req.getTeamAid()));
        Team_Entity teamB = teamRepo.findById(req.getTeamBid())
                .orElseThrow(() -> new TeamNotFoundException(req.getTeamBid()));

        Match_Team match = new Match_Team(teamA, teamB);
        match.setFrameCount(req.getFrameCount());
        matchRepo.save(match);
        createSlots(match, req.getFrameCount());
        return match;
    }

    private void createSlots(Match_Entity match, int frameCount) {
        for (int i = 1; i <= frameCount; i++) {
            Match_Slot slot = slotRepo.save(new Match_Slot(match, i));
            if (match instanceof Match_Singles singles) {
                slot.assignPlayerA(singles.getPlayerA());
                slot.assignPlayerB(singles.getPlayerB());
                slotRepo.save(slot);
                createFrameForSlot(slot);
            }
        }
    }

    // --- SLOT PLAYER ASSIGNMENT ---
    @Transactional
    public Match_Slot assignPlayerA(Long matchId, int slotNumber, Match_PlayerRequest_Slot req) {
        Match_Slot slot = getSlot(matchId, slotNumber);
        Player_Entity player = playerRepo.findById(req.getPlayerId())
                .orElseThrow(() -> new PlayerNotFoundException(req.getPlayerId()));
        slot.assignPlayerA(player);
        if (slot.getFrame() != null) {
            throw new IllegalStateException("Slot " + slotNumber + " already has a player assigned");
        }
        slotRepo.save(slot);
        if (slot.isReady()) createFrameForSlot(slot);
        return slot;
    }

    @Transactional
    public Match_Slot assignPlayerB(Long matchId, int slotNumber, Match_PlayerRequest_Slot req) {
        Match_Slot slot = getSlot(matchId, slotNumber);

        Player_Entity player = playerRepo.findById(req.getPlayerId())
                .orElseThrow(() -> new PlayerNotFoundException(req.getPlayerId()));

        slot.assignPlayerB(player);

        if (slot.getFrame() != null) {
            throw new IllegalStateException("Slot " + slotNumber + " already has a player assigned");
        }

        slotRepo.save(slot);
        if (slot.isReady()) createFrameForSlot(slot);
        return slot;
    }

    private void createFrameForSlot(Match_Slot slot) {
        Match_Entity match = slot.getMatch();

         if (match instanceof Match_Singles singlesMatch) {
            Frame_Singles frame = singlesMatch.hasTeamContext()
                ? new Frame_Singles(slot.getPlayerA(), slot.getPlayerB(),
                singlesMatch.getTeamA(), singlesMatch.getTeamB())
                : new Frame_Singles(slot.getPlayerA(), slot.getPlayerB());
            frameRepo.save(frame);
            slot.linkFrame(frame);
            slotRepo.save(slot);
        } else if (match instanceof Match_Doubles doublesMatch) {
            Frame_Doubles frame = new Frame_Doubles(
                    doublesMatch.getDoublesA(), doublesMatch.getDoublesB());
            frameRepo.save(frame);
            slot.linkFrame(frame);
            slotRepo.save(slot);
        } else if (match instanceof Match_Team teamMatch) {
            if (!teamMatch.getTeamA().getPlayers().contains(slot.getPlayerA())
                    || !teamMatch.getTeamB().getPlayers().contains(slot.getPlayerB())) {
                throw new IllegalArgumentException(
                        "Assigned players must belong to team A and team B respectively");
            }
            Frame_Singles frame = new Frame_Singles(
                    slot.getPlayerA(), slot.getPlayerB(),
                    teamMatch.getTeamA(), teamMatch.getTeamB());
            frameRepo.save(frame);
            slot.linkFrame(frame);
            slotRepo.save(slot);
        }
    }


    // --- QUERIES ---
    public Optional<Match_Entity> getById(Long id) {
        return matchRepo.findById(id);
    }

    public List<Match_Slot> getSlotsForMatch(Long id) {
        return slotRepo.findByMatchId(id);
    }

    public List<Match_Entity> getUnplayed() {
        return matchRepo.findByIsPlayed(false);
    }

    // --- HELPERS ---
    private Match_Slot getSlot(Long id, int slotNumber) {
        return slotRepo.findByMatchIdAndSlotNumber(id, slotNumber)
                .orElseThrow(() -> new RuntimeException(
                        "Slot " + slotNumber + " not found for match " + id));
    }
}
