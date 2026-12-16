package dev.danielstephenson.arbor.skills;

import dev.danielstephenson.arbor.api.ArborMod;
import dev.danielstephenson.arbor.api.ArgType;
import dev.danielstephenson.arbor.api.BlockPos;
import dev.danielstephenson.arbor.api.CommandSender;
import dev.danielstephenson.arbor.api.DataStore;
import dev.danielstephenson.arbor.api.EntityRef;
import dev.danielstephenson.arbor.api.ItemView;
import dev.danielstephenson.arbor.api.Location;
import dev.danielstephenson.arbor.api.ModContext;
import dev.danielstephenson.arbor.api.ModLogger;
import dev.danielstephenson.arbor.api.Player;
import dev.danielstephenson.arbor.api.Server;
import dev.danielstephenson.arbor.skills.PlacedSet.Move;
import dev.danielstephenson.arbor.skills.PlacedSet.Pos;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * {@code /skills}: skills that level up as players mine, dig, chop, farm, fight and more (a port of the
 * SimpleSkills plugin). Levels live in per-player data of the mod, in memory between saves (see {@link #flushAll}).
 */
public final class Skills implements ArborMod {
    private static final int TOP_SIZE = 10;
    private static final long STRENGTH_COOLDOWN_TICKS = 10;
    private static final long DUEL_COOLDOWN_TICKS = 12_000;
    private static final String PLACED_KEY = "placed";

    private ModContext ctx;
    private ModLogger log;
    private Server server;
    private Settings settings;
    private final Map<UUID, PlayerSkills> players = new HashMap<>();
    private final Set<UUID> warned = new HashSet<>();
    private final BreakTracker breaks = new BreakTracker();
    private final Cooldowns strengthHits = new Cooldowns(STRENGTH_COOLDOWN_TICKS);
    private final Cooldowns duels = new Cooldowns(DUEL_COOLDOWN_TICKS);
    private final Random random = new Random();
    private PlacedSet placed;
    private DataStore placedStore;
    private boolean placedReadOnly;
    private boolean bonusWarned;
    private boolean loadedAll;

    @Override
    public String id() {
        return "skills";
    }

    @Override
    public String name() {
        return "Skills";
    }

    @Override
    public void onLoad(ModContext context) {
        this.ctx = context;
        this.log = context.logger();
        this.server = context.server();
        this.settings = new Settings(context.config()::get);
        this.placed = new PlacedSet(settings.placedLimit);
        loadPlaced();

        var ev = context.events();
        ev.onServerStarted(s -> loadAllPlayers());
        ev.onPlayerJoin(this::onJoin);
        ev.onPlayerLeave(this::onLeave);
        ev.onBeforeBlockBreak(this::onBeforeBreak);
        ev.onBlockBreak(this::onBreak);
        ev.onBeforeBlockPlace(this::onBeforePlace);
        ev.onBeforePistonMove(this::onPiston);
        ev.onEntityDeath(this::onEntityDeath);
        ev.onPlayerDeath(this::onPlayerDeath);
        ev.onBeforeEntityDamage(this::onDamage);
        ev.onWorldSaved(w -> flushAll("world save" + (w.shutdown() ? " (shutdown)" : "")));
        ev.onServerStopping(s -> flushAll("server stopping"));
        context.scheduler().runEvery(Math.max(20L, settings.saveSeconds * 20L), () -> flushAll("timer"));
        try {
            context.config().onReload(c -> applyConfig());
        } catch (UnsupportedOperationException e) {
            log.warn("config reload callback unavailable: " + e.getMessage());
        }
        registerCommands();
        log.info("loaded: /skills, " + Skill.values().length + " skills, " + placed.size() + " remembered placed blocks (game "
                + context.gameVersion() + ")");
    }

    private void applyConfig() {
        Settings fresh = new Settings(ctx.config()::get);
        settings = fresh;
        log.info("config reloaded");
    }

    // ---- data ----

    private void loadPlaced() {
        placedStore = ctx.data("placed");
        String text;
        try {
            text = placedStore.get(PLACED_KEY).orElse(null);
        } catch (RuntimeException e) {
            placedReadOnly = true;
            log.warn("the placed-block file cannot be read (" + e.getMessage() + "): kept as it is, not overwritten");
            return;
        }
        if (text == null) {
            return;
        }
        try {
            placed.load(PlacedSet.decode(text));
        } catch (IllegalArgumentException e) {
            placedReadOnly = true;
            log.warn("placed-block list is unreadable (" + e.getMessage() + "): kept as it is, not overwritten; "
                    + "blocks placed from now on are remembered only until the server stops");
        }
    }

    private void loadAllPlayers() {
        if (loadedAll) {
            return;
        }
        loadedAll = true;
        for (UUID id : ctx.knownPlayers()) {
            skillsOf(id);
        }
        log.info("read skills of " + players.size() + " known player(s)");
    }

    private PlayerSkills skillsOf(UUID id) {
        PlayerSkills ps = players.get(id);
        if (ps == null) {
            DataStore store = ctx.playerData(id);
            ps = PlayerSkills.loadOrLock(k -> store.get(k).orElse(null), msg -> log.warn(id + ": " + msg));
            players.put(id, ps);
        }
        return ps;
    }

    /**
     * Writes everything that changed since the last write: per player in one {@code setAll}, and the placed-block list.
     * A crash loses what was gained since the last of: a world save, a player leaving, the timer ({@code saveSeconds}),
     * an admin command, or the server stopping.
     */
    private void flushAll(String why) {
        int n = 0;
        for (Map.Entry<UUID, PlayerSkills> e : players.entrySet()) {
            if (flush(e.getKey(), e.getValue())) {
                n++;
            }
        }
        if (placed.isDirty() && !placedReadOnly) {
            try {
                placedStore.set(PLACED_KEY, placed.encode());
                placed.clean();
            } catch (RuntimeException ex) {
                log.warn("could not write the placed-block list: " + ex);
            }
        }
        if (n > 0) {
            log.info("saved skills of " + n + " player(s) (" + why + ")");
        }
    }

    private boolean flush(UUID id, PlayerSkills ps) {
        if (!ps.isDirty()) {
            return false;
        }
        Map<String, String> changes = ps.pending();
        if (changes.isEmpty()) {
            return false;
        }
        try {
            ctx.playerData(id).setAll(changes);
            ps.written();
            return true;
        } catch (RuntimeException ex) {
            log.warn("could not save skills of " + id + " (kept in memory, tried again later): " + ex);
            return false;
        }
    }

    private void onJoin(Player p) {
        PlayerSkills ps = skillsOf(p.uuid());
        ps.setName(Format.clean(p.name(), 32));
        if (ps.anyLocked() && warned.add(p.uuid())) {
            log.warn(p.name() + " has stored skill data this version cannot read: those skills are not changed");
        }
    }

    private void onLeave(Player p) {
        breaks.forget(p.uuid());
        PlayerSkills ps = players.get(p.uuid());
        if (ps != null) {
            flush(p.uuid(), ps);
        }
        if (placed.isDirty() && !placedReadOnly) {
            flushAll("player left");
        }
    }

    // ---- awarding ----

    private void award(Player p, Skill s, int exp) {
        Settings.Rules r = settings.of(s);
        if (!r.enabled() || exp <= 0 || p.creative()) {
            return;
        }
        PlayerSkills ps = skillsOf(p.uuid());
        int before = ps.level(s);
        int gained = ps.add(s, exp, r);
        if (gained > 0 && settings.levelUpAlert) {
            p.sendMessage("Your " + s.display + " is now level " + ps.level(s) + ".");
            p.sendActionBar(s.display + " level " + ps.level(s));
            log.info(p.name() + " " + s.display + " " + before + " -> " + ps.level(s));
        }
    }

    private boolean benefitRoll(Player p, Skill s) {
        Settings.Rules r = settings.of(s);
        if (!r.enabled() || !r.benefit()) {
            return false;
        }
        return random.nextDouble() < settings.chance(skillsOf(p.uuid()).level(s));
    }

    private void giveBonus(Player p, Rewards.Reward rw) {
        if (rw.bonusItem() == null || rw.bonusCount() < 1) {
            return;
        }
        try {
            p.give(rw.bonusItem(), rw.bonusCount());
            if (settings.benefitAlert) {
                p.sendActionBar(rw.skill().display + ": bonus drop");
            }
        } catch (RuntimeException e) {
            if (!bonusWarned) {
                bonusWarned = true;
                log.warn("could not give bonus item " + rw.bonusItem() + ": " + e);
            }
        }
    }

    // ---- blocks ----

    private static String idOf(String state) {
        int i = state.indexOf('[');
        return i < 0 ? state : state.substring(0, i);
    }

    private static Pos pos(String dim, BlockPos b) {
        return new Pos(dim, b.x(), b.y(), b.z());
    }

    private static Location at(String dim, int x, int y, int z) {
        return new Location(dim, x, y, z, 0f, 0f);
    }

    private void onBeforeBreak(dev.danielstephenson.arbor.api.CancellableBlockEvent e) {
        if (e.isCancelled()) {
            return;
        }
        Player p = e.player();
        BlockPos b = e.pos();
        String state = server.blockState(at(e.dimension(), b.x(), b.y(), b.z())).orElse(null);
        if (state == null) {
            return;
        }
        if (Rewards.forBlock(idOf(state)).isEmpty()) {
            breaks.forget(p.uuid());
            return;
        }
        ItemView held = p.heldItem();
        boolean empty = held == null || held.isEmpty() || "minecraft:air".equals(held.id());
        breaks.before(p.uuid(), new BreakTracker.Pending(e.dimension(), b.x(), b.y(), b.z(), idOf(state), state,
                held == null ? "" : held.id(), empty, p.creative(), server.tickCount()));
    }

    private void onBreak(dev.danielstephenson.arbor.api.BlockEvent e) {
        Player p = e.player();
        BlockPos b = e.pos();
        Optional<BreakTracker.Pending> pending = breaks.confirm(p.uuid(), e.dimension(), b.x(), b.y(), b.z(), server.tickCount());
        if (pending.isEmpty()) {
            return;
        }
        BreakTracker.Pending pd = pending.get();
        Pos where = pos(e.dimension(), b);
        boolean wasPlaced = placed.remove(where);
        Optional<Rewards.Reward> reward = Rewards.forBlock(pd.blockId());
        if (reward.isEmpty() || pd.creative() || wasPlaced) {
            return;
        }
        Rewards.Reward rw = reward.get();
        if (!Rewards.toolOk(rw.tool(), pd.held(), pd.handEmpty()) || !Rewards.tierOk(pd.blockId(), pd.held())
                || !Rewards.mature(rw, pd.state())) {
            return;
        }
        award(p, rw.skill(), rw.exp());
        if (benefitRoll(p, rw.skill())) {
            giveBonus(p, rw);
            if (rw.replant()) {
                server.setBlockState(at(e.dimension(), b.x(), b.y(), b.z()), Rewards.replantState(pd.blockId()), true);
            }
        }
    }

    private void onBeforePlace(dev.danielstephenson.arbor.api.CancellableBlockEvent e) {
        if (e.isCancelled()) {
            return;
        }
        BlockPos b = e.pos();
        String dim = e.dimension();
        Location loc = at(dim, b.x(), b.y(), b.z());
        boolean wasReward = server.blockState(loc).map(s -> Rewards.forBlock(idOf(s)).isPresent()).orElse(true);
        if (wasReward) {
            return; // the position holds a rewarding block already: not where a new one goes
        }
        // another mod may still refuse the placement, so look again one tick later
        ctx.scheduler().runLater(1, () -> {
            boolean now = server.blockState(loc)
                    .flatMap(s -> Rewards.forBlock(idOf(s))).map(Rewards.Reward::trackPlaced).orElse(false);
            if (now) {
                placed.add(pos(dim, b));
            }
        });
    }

    private void onPiston(dev.danielstephenson.arbor.api.PistonMoveEvent e) {
        if (e.isCancelled()) {
            return;
        }
        int[] d = direction(e.direction());
        if (d == null) {
            return;
        }
        String dim = e.dimension();
        List<Move> moves = new ArrayList<>();
        for (BlockPos b : e.moved()) {
            Pos from = pos(dim, b);
            if (placed.contains(from)) {
                moves.add(new Move(from, new Pos(dim, b.x() + d[0], b.y() + d[1], b.z() + d[2])));
            }
        }
        List<Pos> destroyed = new ArrayList<>();
        for (BlockPos b : e.destroyed()) {
            if (placed.contains(pos(dim, b))) {
                destroyed.add(pos(dim, b));
            }
        }
        if (moves.isEmpty() && destroyed.isEmpty()) {
            return;
        }
        // the move may still be refused by another mod: look at the world a tick later
        ctx.scheduler().runLater(1, () -> {
            List<Move> done = new ArrayList<>();
            for (Move m : moves) {
                boolean arrived = server.blockState(at(dim, m.to().x(), m.to().y(), m.to().z()))
                        .flatMap(s -> Rewards.forBlock(idOf(s))).map(Rewards.Reward::trackPlaced).orElse(false);
                if (arrived) {
                    done.add(m);
                }
            }
            placed.moveAll(done);
            for (Pos g : destroyed) {
                boolean still = server.blockState(at(dim, g.x(), g.y(), g.z()))
                        .flatMap(s -> Rewards.forBlock(idOf(s))).map(Rewards.Reward::trackPlaced).orElse(false);
                if (!still) {
                    placed.remove(g);
                }
            }
        });
    }

    static int[] direction(String name) {
        return switch (name == null ? "" : name) {
            case "up" -> new int[] {0, 1, 0};
            case "down" -> new int[] {0, -1, 0};
            case "north" -> new int[] {0, 0, -1};
            case "south" -> new int[] {0, 0, 1};
            case "east" -> new int[] {1, 0, 0};
            case "west" -> new int[] {-1, 0, 0};
            default -> null;
        };
    }

    // ---- fighting ----

    private void onEntityDeath(dev.danielstephenson.arbor.api.EntityDeath d) {
        if (d.killer().isPresent() && Monsters.is(d.entity().typeId())) {
            award(d.killer().get(), Skill.HUNTING, 1);
        }
    }

    private void onPlayerDeath(dev.danielstephenson.arbor.api.PlayerDeath d) {
        Optional<Player> killer = d.killer();
        if (killer.isEmpty() || killer.get().uuid().equals(d.player().uuid())) {
            return;
        }
        if (duels.tryUse(killer.get().uuid() + ">" + d.player().uuid(), server.tickCount())) {
            award(killer.get(), Skill.DUELING, 1);
        }
    }

    private void onDamage(dev.danielstephenson.arbor.api.DamageEvent e) {
        if (e.isCancelled() || e.amount() <= 0) {
            return;
        }
        Optional<EntityRef> attacker = e.attacker();
        if (attacker.isEmpty() || attacker.get().player().isEmpty()) {
            return;
        }
        Optional<EntityRef> direct = e.directAttacker();
        if (direct.isPresent() && !direct.get().uuid().equals(attacker.get().uuid())) {
            return; // arrows, tridents and the like are not Strength
        }
        Player p = attacker.get().player().get();
        if (e.entity().uuid().equals(p.uuid())) {
            return;
        }
        if (strengthHits.tryUse(p.uuid().toString(), server.tickCount())) {
            award(p, Skill.STRENGTH, 1);
        }
    }

    // ---- commands ----

    private void registerCommands() {
        ctx.commands().command("skills")
                .literal("info", c -> c.optionalArgument("player", ArgType.WORD).executes(s -> info(s)))
                .literal("skill", c -> c.argument("skill", ArgType.WORD)
                        .suggests((s, partial) -> skillWords()).executes(s -> skill(s)))
                .literal("top", c -> c.optionalArgument("skill", ArgType.WORD)
                        .suggests((s, partial) -> skillWords()).executes(s -> top(s)))
                .literal("help", c -> c.executes(s -> help(s)))
                .literal("set", c -> c.permission("skills.admin", 2).argument("player", ArgType.WORD)
                        .argument("skill", ArgType.WORD).argument("level", ArgType.INTEGER).executes(s -> set(s)))
                .literal("reload", c -> c.permission("skills.admin", 2).executes(s -> reload(s)))
                .executes(s -> info(s));
    }

    private static List<String> skillWords() {
        List<String> out = new ArrayList<>();
        for (Skill s : Skill.values()) {
            out.add(s.key);
        }
        return out;
    }

    private void help(CommandSender s) {
        s.reply("Skills: /skills shows your levels. Commands:");
        s.reply("/skills info [player] - levels and progress of you or another player");
        s.reply("/skills skill <name> - settings of one skill");
        s.reply("/skills top [skill] - the best players");
        s.reply("Skills: " + String.join(", ", skillWords()));
        if (s.hasPermission("skills.admin", 2)) {
            s.reply("/skills set <player> <skill> <level>, /skills reload - for operators");
        }
    }

    private Optional<UUID> findPlayer(String name) {
        String clean = Format.clean(name, 32);
        Optional<Player> online = server.player(clean);
        if (online.isPresent()) {
            return Optional.of(online.get().uuid());
        }
        for (Map.Entry<UUID, PlayerSkills> e : players.entrySet()) {
            if (e.getValue().name().equalsIgnoreCase(clean)) {
                return Optional.of(e.getKey());
            }
        }
        return server.playerId(clean);
    }

    private void info(CommandSender s) {
        UUID target;
        String label;
        if (s.args().has("player")) {
            Optional<UUID> id = findPlayer(s.args().string("player"));
            if (id.isEmpty()) {
                s.reply("No player called " + Format.clean(s.args().string("player"), 32) + " is known.");
                return;
            }
            target = id.get();
            PlayerSkills ps = skillsOf(target);
            label = ps.name().isEmpty() ? Format.clean(s.args().string("player"), 32) : ps.name();
        } else if (s.player().isPresent()) {
            target = s.player().get().uuid();
            label = s.player().get().name();
        } else {
            s.reply("Name a player: /skills info <player>.");
            return;
        }
        PlayerSkills ps = skillsOf(target);
        s.reply("Skills of " + label + ":");
        for (Skill sk : Skill.values()) {
            Settings.Rules r = settings.of(sk);
            if (r.enabled()) {
                s.reply(Format.line(sk, ps.level(sk), ps.exp(sk), r) + (ps.isLocked(sk) ? " (stored value unreadable, not changed)" : ""));
            }
        }
    }

    private void skill(CommandSender s) {
        Optional<Skill> sk = Skill.parse(s.args().string("skill"));
        if (sk.isEmpty()) {
            s.reply("No skill called " + Format.clean(s.args().string("skill"), 32) + ". Skills: " + String.join(", ", skillWords()));
            return;
        }
        s.reply(Format.details(sk.get(), settings.of(sk.get())));
    }

    private void top(CommandSender s) {
        if (s.args().has("skill")) {
            Optional<Skill> sk = Skill.parse(s.args().string("skill"));
            if (sk.isEmpty()) {
                s.reply("No skill called " + Format.clean(s.args().string("skill"), 32) + ". Skills: " + String.join(", ", skillWords()));
                return;
            }
            List<Top.Entry> list = Top.of(players, sk.get(), TOP_SIZE);
            if (list.isEmpty()) {
                s.reply("Nobody has levelled " + sk.get().display + " yet.");
                return;
            }
            s.reply("Top players in " + sk.get().display + ":");
            int rank = 1;
            for (Top.Entry e : list) {
                s.reply(rank++ + ". " + e.name() + " - level " + e.level());
            }
            return;
        }
        List<Top.Entry> list = Top.overall(players, TOP_SIZE);
        if (list.isEmpty()) {
            s.reply("Nobody has any skill levels yet.");
            return;
        }
        s.reply("Top players overall (sum of levels):");
        int rank = 1;
        for (Top.Entry e : list) {
            s.reply(rank++ + ". " + e.name() + " - " + e.level());
        }
    }

    private void set(CommandSender s) {
        Optional<Skill> sk = Skill.parse(s.args().string("skill"));
        if (sk.isEmpty()) {
            s.reply("No skill called " + Format.clean(s.args().string("skill"), 32) + ".");
            return;
        }
        Optional<UUID> id = findPlayer(s.args().string("player"));
        if (id.isEmpty()) {
            s.reply("No player called " + Format.clean(s.args().string("player"), 32) + " is known.");
            return;
        }
        int level = s.args().integer("level");
        int max = settings.of(sk.get()).maxLevel();
        if (level < 0 || level > max) {
            s.reply("The level must be between 0 and " + max + ".");
            return;
        }
        PlayerSkills ps = skillsOf(id.get());
        if (!ps.setLevel(sk.get(), level)) {
            s.reply("That player's stored " + sk.get().display + " value is unreadable and is not changed.");
            return;
        }
        flush(id.get(), ps);
        s.reply("Set " + sk.get().display + " of " + (ps.name().isEmpty() ? id.get().toString() : ps.name()) + " to level " + level + ".");
    }

    private void reload(CommandSender s) {
        try {
            if (!ctx.config().reload()) {
                s.reply("The config file could not be read; the old values stay.");
                return;
            }
        } catch (UnsupportedOperationException e) {
            s.reply("Reload needs Arbor 0.8.0 or later.");
            return;
        }
        applyConfig();
        s.reply("Config reloaded. (The timer and the placed-block limit change on the next restart.)");
    }
}
