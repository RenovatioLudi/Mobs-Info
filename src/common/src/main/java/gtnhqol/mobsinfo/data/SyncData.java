package gtnhqol.mobsinfo.data;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Everything the server sends the client for the three pages: the switches and the mob, villager and
 * fishing tables. Items travel as a registry id and a count; the client builds the stacks.
 */
public final class SyncData {

    /** Message kinds: the first byte of every payload. */
    public static final int KIND_DATA = 0;
    public static final int KIND_KILLED = 1;
    public static final int KIND_MOB = 2;

    public boolean mobEnabled = true;
    public boolean villagerEnabled = true;
    public boolean fishingEnabled = true;
    public boolean hidden = false;
    public final List<Mob> mobs = new ArrayList<>();
    public final List<Fish> fishing = new ArrayList<>();
    public final List<Villager> villagers = new ArrayList<>();

    /** One item of the fishing page: type 0 fish, 1 junk, 2 treasure; chance is the share of one catch (0 to 1). */
    public static final class Fish {
        public String item = "minecraft:air";
        public int count = 1;
        /** The potion the stack holds, or empty. */
        public String potion = "";
        public int type;
        public double chance;
        public int enchant = -1;
        public boolean damage;
        /** Extra tooltip lines: conditions the analysis could not evaluate. */
        public final List<String> notes = new ArrayList<>();
        /** Remaining durability range (0 to 1) of a damaged stack; -1 for GTNH's equipment range. */
        public float damageMin = -1, damageMax = -1;
    }

    /** One trade of a villager profession; chances are shares (0 to 1). */
    public static final class Trade {
        public int level = 1;
        public String in1 = "minecraft:air";
        /** The stack sizes and enchanted states seen over many rolls, per input and output. */
        public final java.util.TreeSet<Integer> in1Sizes = new java.util.TreeSet<>(), in2Sizes = new java.util.TreeSet<>(),
                outSizes = new java.util.TreeSet<>();
        public boolean in1Enchanted, in2Enchanted, outEnchanted;
        public int in1Count = 1;
        public String in2 = "";
        public int in2Count;
        public String out = "minecraft:air";
        public int outCount = 1;
        /** The potions the output was seen to hold over many rolls. */
        public final java.util.TreeSet<String> outPotions = new java.util.TreeSet<>();
        /** Chance that the trade is offered once its level is reached. */
        public double chance;
        /** Chance of one pick landing on it. */
        public double realChance;
    }

    public static final class Villager {
        public String profession = "";
        public final List<Trade> trades = new ArrayList<>();
    }

    /** One drop of a mob (GTNH MobDrop). {@code chance} is in hundredths of a percent: 10000 is 100 %. */
    public static final class Drop {
        public static final int NORMAL = 0, RARE = 1, ADDITIONAL = 2;
        public String item = "minecraft:air";
        public int count = 1;
        public String potion = "";
        public int type = NORMAL;
        public int chance = 10000;
        public boolean lootable;
        public boolean playerOnly;
        /** Enchantment power when the stack is randomly enchanted, else -1. */
        public int enchant = -1;
        public boolean randomDamage;
        public float damageMin = -1, damageMax = -1;
        /** Extra tooltip lines, plain text (conditions the analysis could not evaluate). */
        public final List<String> notes = new ArrayList<>();
    }

    /** One mob page (GTNH MobRecipe). */
    public static final class Mob {
        public String id = "";
        public float maxHealth;
        public boolean boss;
        public boolean peaceful;
        /** Places the mob spawns, "b:<biome id>" or "s:<structure name>". */
        public final List<String> spawns = new ArrayList<>();
        public final List<Drop> drops = new ArrayList<>();
        /** The server is still counting what the code drops; {@link #drops} has the loot table's so far. */
        public boolean pending;
        /** The drops are counted, but whether Looting adds to them is checked once somebody looks at the page. */
        public boolean lootingUnchecked;
    }

    public byte[] toBytes() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bytes))) {
            out.writeByte(KIND_DATA);
            out.writeBoolean(mobEnabled);
            out.writeBoolean(villagerEnabled);
            out.writeBoolean(fishingEnabled);
            out.writeBoolean(hidden);
            out.writeInt(mobs.size());
            for (Mob m : mobs) writeMob(out, m);
            writeExtras(out);
        }
        return bytes.toByteArray();
    }

    private static void writeMob(DataOutputStream out, Mob m) throws IOException {
        out.writeUTF(m.id);
        out.writeFloat(m.maxHealth);
        out.writeBoolean(m.boss);
        out.writeBoolean(m.peaceful);
        out.writeBoolean(m.pending);
        out.writeBoolean(m.lootingUnchecked);
        out.writeInt(m.spawns.size());
        for (String s : m.spawns) out.writeUTF(s);
        out.writeInt(m.drops.size());
        for (Drop d : m.drops) {
            out.writeUTF(d.item);
            out.writeUTF(d.potion);
            out.writeInt(d.count);
            out.writeByte(d.type);
            out.writeInt(d.chance);
            out.writeBoolean(d.lootable);
            out.writeBoolean(d.playerOnly);
            out.writeInt(d.enchant);
            out.writeBoolean(d.randomDamage);
            out.writeFloat(d.damageMin);
            out.writeFloat(d.damageMax);
            out.writeInt(d.notes.size());
            for (String n : d.notes) out.writeUTF(n);
        }
    }

    private static Mob readMob(DataInputStream in) throws IOException {
        Mob m = new Mob();
        m.id = in.readUTF();
        m.maxHealth = in.readFloat();
        m.boss = in.readBoolean();
        m.peaceful = in.readBoolean();
        m.pending = in.readBoolean();
        m.lootingUnchecked = in.readBoolean();
        int s = in.readInt();
        for (int j = 0; j < s; j++) m.spawns.add(in.readUTF());
        int d = in.readInt();
        for (int j = 0; j < d; j++) {
            Drop drop = new Drop();
            drop.item = in.readUTF();
            drop.potion = in.readUTF();
            drop.count = in.readInt();
            drop.type = in.readByte();
            drop.chance = in.readInt();
            drop.lootable = in.readBoolean();
            drop.playerOnly = in.readBoolean();
            drop.enchant = in.readInt();
            drop.randomDamage = in.readBoolean();
            drop.damageMin = in.readFloat();
            drop.damageMax = in.readFloat();
            int notes = in.readInt();
            for (int k = 0; k < notes; k++) drop.notes.add(in.readUTF());
            m.drops.add(drop);
        }
        return m;
    }

    /** One finished page, replacing the one of the same mob. */
    public static byte[] mobToBytes(Mob mob) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bytes))) {
            out.writeByte(KIND_MOB);
            writeMob(out, mob);
        }
        return bytes.toByteArray();
    }

    public static Mob mobFromBytes(byte[] data) throws IOException {
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(data)))) {
            in.readByte(); // kind
            return readMob(in);
        }
    }

    private void writeExtras(DataOutputStream out) throws IOException {
        out.writeInt(fishing.size());
        for (Fish f : fishing) {
            out.writeUTF(f.item);
            out.writeUTF(f.potion);
            out.writeInt(f.count);
            out.writeByte(f.type);
            out.writeDouble(f.chance);
            out.writeInt(f.enchant);
            out.writeBoolean(f.damage);
            out.writeFloat(f.damageMin);
            out.writeFloat(f.damageMax);
            out.writeInt(f.notes.size());
            for (String note : f.notes) out.writeUTF(note);
        }
        out.writeInt(villagers.size());
        for (Villager v : villagers) {
            out.writeUTF(v.profession);
            out.writeInt(v.trades.size());
            for (Trade t : v.trades) {
                out.writeInt(t.level);
                out.writeUTF(t.in1);
                out.writeInt(t.in1Count);
                out.writeUTF(t.in2);
                out.writeInt(t.in2Count);
                out.writeUTF(t.out);
                out.writeInt(t.outCount);
                out.writeDouble(t.chance);
                out.writeDouble(t.realChance);
                writeSizes(out, t.in1Sizes);
                writeSizes(out, t.in2Sizes);
                writeSizes(out, t.outSizes);
                out.writeBoolean(t.in1Enchanted);
                out.writeBoolean(t.in2Enchanted);
                out.writeBoolean(t.outEnchanted);
                out.writeByte(t.outPotions.size());
                for (String p : t.outPotions) out.writeUTF(p);
            }
        }
    }

    private void readExtras(DataInputStream in) throws IOException {
        int n = in.readInt();
        for (int i = 0; i < n; i++) {
            Fish f = new Fish();
            f.item = in.readUTF();
            f.potion = in.readUTF();
            f.count = in.readInt();
            f.type = in.readByte();
            f.chance = in.readDouble();
            f.enchant = in.readInt();
            f.damage = in.readBoolean();
            f.damageMin = in.readFloat();
            f.damageMax = in.readFloat();
            int notes = in.readInt();
            for (int k = 0; k < notes; k++) f.notes.add(in.readUTF());
            fishing.add(f);
        }
        n = in.readInt();
        for (int i = 0; i < n; i++) {
            Villager v = new Villager();
            v.profession = in.readUTF();
            int t = in.readInt();
            for (int j = 0; j < t; j++) {
                Trade tr = new Trade();
                tr.level = in.readInt();
                tr.in1 = in.readUTF();
                tr.in1Count = in.readInt();
                tr.in2 = in.readUTF();
                tr.in2Count = in.readInt();
                tr.out = in.readUTF();
                tr.outCount = in.readInt();
                tr.chance = in.readDouble();
                tr.realChance = in.readDouble();
                readSizes(in, tr.in1Sizes);
                readSizes(in, tr.in2Sizes);
                readSizes(in, tr.outSizes);
                tr.in1Enchanted = in.readBoolean();
                tr.in2Enchanted = in.readBoolean();
                tr.outEnchanted = in.readBoolean();
                for (int k = in.readUnsignedByte(); k > 0; k--) tr.outPotions.add(in.readUTF());
                v.trades.add(tr);
            }
            villagers.add(v);
        }
    }

    private static void writeSizes(DataOutputStream out, java.util.Set<Integer> sizes) throws IOException {
        out.writeByte(sizes.size());
        for (int s : sizes) out.writeByte(s);
    }

    private static void readSizes(DataInputStream in, java.util.Set<Integer> sizes) throws IOException {
        int n = in.readUnsignedByte();
        for (int i = 0; i < n; i++) sizes.add(in.readUnsignedByte());
    }

    /** Reads a payload written by {@link #toBytes()}; the kind byte has been checked by the caller. */
    public static SyncData fromBytes(byte[] data) throws IOException {
        SyncData sync = new SyncData();
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(data)))) {
            in.readByte(); // kind
            sync.mobEnabled = in.readBoolean();
            sync.villagerEnabled = in.readBoolean();
            sync.fishingEnabled = in.readBoolean();
            sync.hidden = in.readBoolean();
            int n = in.readInt();
            for (int i = 0; i < n; i++) sync.mobs.add(readMob(in));
            sync.readExtras(in);
        }
        return sync;
    }

    /** The killed-mob list of one player (SaveData packet). */
    public static byte[] killedToBytes(java.util.Collection<String> killed) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bytes))) {
            out.writeByte(KIND_KILLED);
            out.writeInt(killed.size());
            for (String s : killed) out.writeUTF(s);
        }
        return bytes.toByteArray();
    }

    public static List<String> killedFromBytes(byte[] data) throws IOException {
        List<String> list = new ArrayList<>();
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(data)))) {
            in.readByte();
            int n = in.readInt();
            for (int i = 0; i < n; i++) list.add(in.readUTF());
        }
        return list;
    }

    /** The kind of a payload without unpacking all of it. */
    public static int kindOf(byte[] data) throws IOException {
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(data)))) {
            return in.readByte();
        }
    }
}
