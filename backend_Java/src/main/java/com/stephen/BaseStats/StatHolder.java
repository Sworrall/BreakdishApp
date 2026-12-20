package com.stephen.BaseStats;

/**
 * Identifies a party that can accumulate stats.
 * Implemented by Player, Doubles, and Team.
 * Retained for leaderboard and ranking layer which needs to identify
 * and compare parties polymorphically by ID, name, and bye status.
 */
public interface StatHolder {

    Long getId();

    String getName();

    boolean isBye();
}
