package com.stephen.Tournament.KO;

import com.stephen.Tournament.PartyType;
import com.stephen.Tournament.Tournament_Entity;
import jakarta.persistence.*;
import java.util.List;

@Entity
@DiscriminatorValue("KO")
public class Tournament_KO extends Tournament_Entity {

    // Number of frames per match in each KO rounds
    @Column(name = "frame_count")
    private Integer frameCount;

    // --- JPA ---
    protected Tournament_KO() {}

    // --- CONSTRUCTOR ---
    public Tournament_KO(List<Long> partyIds, PartyType partyType, int frameCount) {
        super(partyIds, partyType);
        this.frameCount = frameCount;
    }

    // --- GETTERS ---
    public Integer getFrameCount() {
        return frameCount;
    }

    // --- SETTERS ---
    public void setFrameCount(Integer frameCount) {
        this.frameCount = frameCount;
    }
}
