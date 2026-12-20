package com.stephen.Tournament;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface Tournament_Match_Slot_Repository extends JpaRepository<Tournament_Match_Slot, Long> {

    List<Tournament_Match_Slot> findByTournamentMatchIdOrderBySlotNumberAsc(Long tournamentMatchId);

    @Query("SELECT slot FROM TournamentMatchSlot slot WHERE slot.sourceMatch.id = :sourceMatchId")
    Optional<Tournament_Match_Slot> findBySourceMatchId(@Param("sourceMatchId") Long sourceMatchId);
}
