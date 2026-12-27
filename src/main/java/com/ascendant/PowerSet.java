package com.ascendant;

public enum PowerSet {
    TITAN("Titan", 0xFF4040, a("Comet Dash", 15, 30), a("Ground Slam", 30, 80), a("Overdrive", 50, 600)),
    SOLAR("Solar", 0xFFC830, a("Solar Lance", 20, 20), a("Supernova", 70, 300), a("Sun Flight", 10, 20)),
    REALITY("Reality", 0x40FFE0, a("Rift Step", 15, 30), a("Gravity Warp", 35, 160), a("Dimension Shift", 60, 200)),
    SHADOW("Shadow & Soul", 0x7020C0, a("Void Tendrils", 25, 60), a("Soul Rip", 30, 80), a("Eclipse", 45, 300)),
    MIND("Mind", 0xFF60D0, a("Dominate", 35, 100), a("Telepathy", 15, 100), a("Memory Wipe", 25, 80)),
    VOID("Oblivion", 0xB0B0FF, a("Erase", 70, 200), a("Absorb", 20, 100), a("Event Horizon", 60, 300)),
    ELEMENTS("Elements", 0x40A0FF, a("Inferno", 25, 40), a("Tempest", 45, 200), a("Frost Nova", 30, 100)),
    SHIFTER("Shifter", 0x50FF70, a("Shapeshift", 20, 40), a("Possess / Release", 40, 40), a("Revert Form", 0, 10));

    public record Ability(String name, int cost, int cooldown) {}
    private static Ability a(String n, int c, int cd) { return new Ability(n, c, cd); }

    public final String title;
    public final int color;
    public final Ability[] abilities;

    PowerSet(String title, int color, Ability... abilities) {
        this.title = title;
        this.color = color;
        this.abilities = abilities;
    }

    public static PowerSet of(int i) { return values()[Math.floorMod(i, values().length)]; }
}
