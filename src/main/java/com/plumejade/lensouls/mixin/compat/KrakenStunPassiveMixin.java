package com.plumejade.lensouls.mixin.compat;

import org.spongepowered.asm.mixin.Mixin;

/**
 * Kraken stun passive placeholder.
 * <p>
 * DS-6-01 verified against BossRise 2.1.2 bytecode ({@code KrakenEntity.java:992/1012}) that
 * {@code INVULNERABILITY_EFFECT} is only applied to players within 64 blocks, never to the Kraken
 * itself. Removing it from {@code this} during {@code hurt()} was a no-op and has been removed.
 * Keeping this empty Mixin shell preserves {@code lensouls.compat.mixins.json} stability.
 */
@Mixin(targets = "net.unusual.block_factorys_bosses.entity.boss.kraken.KrakenEntity", remap = false)
public abstract class KrakenStunPassiveMixin {
}
