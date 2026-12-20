package com.stephen.Tournament;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.databind.deser.DataFormatReaders;
import com.stephen.Match.Match_Entity;
import jakarta.persistence.*;

/** One participant position in a tournament fixture, optionally fed by an earlier fixture. */
@Entity(name = "TournamentMatchSlot")
@Table(name = "tournament_match_slot", uniqueConstraints =
        @UniqueConstraint(columnNames = {"tournament_match_id", "slot_number"}),
        indexes = @Index(name = "idx_tms_source_match", columnList = "source_match_id"))
public class Tournament_Match_Slot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tournament_match_id", nullable = false)
    @JsonIgnore
    private Tournament_Match tournamentMatch;

    @Column(name = "slot_number", nullable = false)
    private int slotNumber;

    /** Participant ID when known; -1 represents an empty bye position. */
    @Column(name = "participant_id")
    private Long participantId;

    /** Earlier fixture whose winner fills this position. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_match_id")
    @JsonIgnore
    private Tournament_Match sourceMatch;

    private Match_Entity match;

    protected Tournament_Match_Slot() {}

    public Tournament_Match_Slot(Tournament_Match tournamentMatch, int slotNumber,
                                 Long participantId, Tournament_Match sourceMatch) {
        this.tournamentMatch = tournamentMatch;
        this.slotNumber = slotNumber;
        this.participantId = participantId;
        this.sourceMatch = sourceMatch;
    }

    public Long getId() { return id; }
    public Tournament_Match getTournamentMatch() { return tournamentMatch; }
    public int getSlotNumber() { return slotNumber; }
    public Long getParticipantId() { return participantId; }
    public Long getSourceMatchId() { return sourceMatch != null ? sourceMatch.getId() : null; }

    public void setParticipantId(Long participantId) {
        this.participantId = participantId;
    }
}
