package com.tuchaaa.throwingdiscs;

import net.minecraft.ChatFormatting;

public enum DiscTier {
    WOODEN("wooden_disc", "Деревянный метательный диск",
            5.0f, 10.0, 14.0, 0, 1, 1,
            "Острота I", "Привязка I", ChatFormatting.GOLD, false),
    STONE("stone_disc", "Каменный метательный диск",
            6.5f, 12.0, 18.0, 1, 2, 1,
            "Острота I", "Привязка I", ChatFormatting.GRAY, false),
    COAL("coal_disc", "Угольный метательный диск",
            8.0f, 14.0, 20.0, 1, 2, 1,
            "Острота II", "Привязка I", ChatFormatting.DARK_GRAY, false),
    IRON("iron_disc", "Железный метательный диск",
            9.5f, 16.0, 24.0, 2, 3, 2,
            "Острота II", "Привязка I", ChatFormatting.WHITE, false),
    QUARTZ("quartz_disc", "Кварцевый метательный диск",
            11.0f, 18.0, 36.0, 2, 3, 3,
            "Острота III", "Привязка II", ChatFormatting.AQUA, false),
    DIAMOND("diamond_disc", "Алмазный метательный диск",
            13.0f, 22.0, 44.0, 4, 4, 2,
            "Острота IV", "Привязка III", ChatFormatting.BLUE, false),
    NETHERITE("netherite_disc", "Незеритовый метательный диск",
            15.5f, 26.0, 54.0, 5, 5, 2,
            "Острота V", "Привязка IV", ChatFormatting.DARK_PURPLE, false),
    GOD("god_disc", "Божественный метательный диск",
            20.0f, 36.0, 72.0, 8, 8, 0,
            "Острота X", "Привязка V", ChatFormatting.LIGHT_PURPLE, true);

    private final String id;
    private final String displayName;
    private final float damage;
    private final double throwRange;
    private final double grappleRange;
    private final int maxChains;
    private final int maxBounces;
    private final int killsToNext;
    private final String sharpnessLabel;
    private final String bindingLabel;
    private final ChatFormatting color;
    private final boolean launchesEnemies;

    DiscTier(String id, String displayName, float damage, double throwRange, double grappleRange,
             int maxChains, int maxBounces, int killsToNext,
             String sharpnessLabel, String bindingLabel, ChatFormatting color, boolean launchesEnemies) {
        this.id = id;
        this.displayName = displayName;
        this.damage = damage;
        this.throwRange = throwRange;
        this.grappleRange = grappleRange;
        this.maxChains = maxChains;
        this.maxBounces = maxBounces;
        this.killsToNext = killsToNext;
        this.sharpnessLabel = sharpnessLabel;
        this.bindingLabel = bindingLabel;
        this.color = color;
        this.launchesEnemies = launchesEnemies;
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public float getDamage() { return damage; }
    public double getThrowRange() { return throwRange; }
    public double getGrappleRange() { return grappleRange; }
    public int getMaxChains() { return maxChains; }
    public int getMaxBounces() { return maxBounces; }
    public int getKillsToNext() { return killsToNext; }
    public String getSharpnessLabel() { return sharpnessLabel; }
    public String getBindingLabel() { return bindingLabel; }
    public ChatFormatting getColor() { return color; }
    public boolean launchesEnemies() { return launchesEnemies; }

    public DiscTier getNextTier() {
        int nextOrdinal = this.ordinal() + 1;
        return nextOrdinal < values().length ? values()[nextOrdinal] : null;
    }
}
