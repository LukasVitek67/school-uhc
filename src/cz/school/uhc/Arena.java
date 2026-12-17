package cz.school.uhc;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;

/** Hledání pevniny, předgenerování a rozmístění spawnů. */
final class Arena {
    private static final Set<Material> GROUND = Set.of(Material.GRASS_BLOCK, Material.DIRT, Material.COARSE_DIRT,
            Material.PODZOL, Material.MYCELIUM, Material.SAND, Material.RED_SAND, Material.STONE, Material.SNOW_BLOCK,
            Material.TERRACOTTA, Material.SANDSTONE, Material.GRAVEL);

    private final UhcPlugin plugin;
    private boolean preparing;

    Arena(UhcPlugin plugin) {
        this.plugin = plugin;
    }

    boolean preparing() {
        return preparing;
    }

    record Center(int x, int z, int size) {}

    Center center(World world) {
        ConfigurationSection saved = plugin.getConfig().getConfigurationSection("arena");
        if (saved == null || !world.getUID().toString().equals(saved.getString("world-id"))) return null;
        return new Center(saved.getInt("x"), saved.getInt("z"), saved.getInt("size"));
    }

    // ---------------------------------------------------------------- příprava

    /** how: null = použít dosavadní místo nebo najít nové, "new" = jiné místo, "here" = kolem pořadatele. */
    void prepare(CommandSender sender, World world, String how, Location here) {
        int size = plugin.value(Setting.BORDER_START);
        Center old = center(world);
        Center found;
        if (here != null) found = new Center(here.getBlockX(), here.getBlockZ(), size);
        else if (old != null && how == null) found = new Center(old.x, old.z, size);
        else {
            plugin.tell(sender, "Hledám pevninu…");
            found = search(world, size);
        }
        if (found == null) {
            plugin.tell(sender, "Vhodná pevnina poblízku není. Zkus jiný seed nebo /uhc prepare here.");
            return;
        }
        Location lobby = spot(world, found.x, found.z);
        if (lobby == null) {
            plugin.tell(sender, "Uprostřed není pevná zem. Zkus /uhc prepare new.");
            return;
        }
        world.setSpawnLocation(lobby);
        List<String> used = plugin.getConfig().getStringList("used-arenas");
        String mark = found.x + " " + found.z;
        if (!used.contains(mark)) used.add(mark);
        plugin.getConfig().set("used-arenas", used);
        plugin.getConfig().set("arena", null);
        plugin.saveConfig();
        plugin.tell(sender, "Střed arény je " + mark + ".");
        new Pregen(sender, world, found).start();
    }

    private Center search(World world, int size) {
        Location origin = world.getSpawnLocation();
        List<int[]> used = new ArrayList<>();
        for (String text : plugin.getConfig().getStringList("used-arenas")) {
            String[] parts = text.split(" ");
            if (parts.length == 2) used.add(new int[] {Integer.parseInt(parts[0]), Integer.parseInt(parts[1])});
        }
        for (int r = 0; r <= 90; r++) {
            for (int[] step : ring(r)) {
                int x = origin.getBlockX() + step[0] * 64;
                int z = origin.getBlockZ() + step[1] * 64;
                boolean free = true;
                for (int[] u : used) if (Math.max(Math.abs(u[0] - x), Math.abs(u[1] - z)) < size + 200) free = false;
                if (free && landAround(world, x, z, size)) return new Center(x, z, size);
            }
        }
        return null;
    }

    private static List<int[]> ring(int r) {
        List<int[]> result = new ArrayList<>();
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) if (Math.max(Math.abs(x), Math.abs(z)) == r) result.add(new int[] {x, z});
        }
        return result;
    }

    /** Biomy se počítají ze seedu, takže se tu negeneruje žádný chunk. */
    private static boolean landAround(World world, int x, int z, int size) {
        for (int dx = -40; dx <= 40; dx += 20) {
            for (int dz = -40; dz <= 40; dz += 20) if (wet(world, x + dx, z + dz)) return false;
        }
        int water = 0;
        for (int i = 0; i < 10; i++) {
            for (int j = 0; j < 10; j++) {
                if (wet(world, x - size / 2 + size * i / 9, z - size / 2 + size * j / 9) && ++water > 20) return false;
            }
        }
        return true;
    }

    private static boolean wet(World world, int x, int z) {
        String biome = world.getComputedBiome(x, 64, z).getKey().getKey();
        return biome.contains("ocean") || biome.contains("river") || biome.contains("swamp");
    }

    /** Vygeneruje celou arénu dopředu, ať se server neseká při rozběhnutí mnoha hráčů. */
    private final class Pregen {
        private final CommandSender sender;
        private final World world;
        private final Center center;
        private final int minX, minZ, width, total;
        private int next, done, reported;

        Pregen(CommandSender sender, World world, Center center) {
            this.sender = sender;
            this.world = world;
            this.center = center;
            int radius = center.size / 2 + 96;
            minX = (center.x - radius) >> 4;
            minZ = (center.z - radius) >> 4;
            width = ((center.x + radius) >> 4) - minX + 1;
            total = width * width;
        }

        void start() {
            preparing = true;
            say("Generuju arénu: " + total + " chunků. Počkej na hlášku Hotovo.");
            for (int i = 0; i < 24; i++) more();
        }

        private void more() {
            if (next >= total || !plugin.isEnabled()) return;
            int index = next++;
            world.getChunkAtAsync(minX + index % width, minZ + index / width, true).whenComplete((chunk, error) -> {
                done++;
                int percent = (int) (done * 100L / total);
                if (done == total) finish();
                else if (percent >= reported + 10) {
                    reported = percent - percent % 10;
                    say("Generování " + reported + " %");
                }
                more();
            });
        }

        private void finish() {
            preparing = false;
            var config = plugin.getConfig();
            config.set("arena.world-id", world.getUID().toString());
            config.set("arena.x", center.x);
            config.set("arena.z", center.z);
            config.set("arena.size", center.size);
            plugin.saveConfig();
            say("Hotovo, svět je připravený. Přihlaste se přes /uhc join.");
        }

        private void say(String text) {
            plugin.tell(sender, text);
            if (sender != Bukkit.getConsoleSender()) plugin.getLogger().info(text);
        }
    }

    // ---------------------------------------------------------------- spawny

    /** Rozmístí count stran po aréně. Vrátí null, když se nenajde dost bezpečných míst. */
    List<Location> scatter(World world, Center center, int size, int count) {
        double radius = size * 0.38;
        double turn = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
        double wanted = size / (2.5 * Math.sqrt(count));
        List<Location> result = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            // Do 12 stran je férový kruh, pro víc už by byli moc blízko, tak vyplní plochu.
            double angle = count <= 12 ? turn + Math.PI * 2 * i / count : turn + i * 2.399963;
            double distance = count <= 12 ? radius : radius * Math.sqrt(0.06 + 0.94 * (i + 0.5) / count);
            Location place = spot(world, center.x + (int) (Math.cos(angle) * distance), center.z + (int) (Math.sin(angle) * distance));
            double gap = place == null ? -1 : gap(place, result);
            // Spawn se mohl posunout kvůli vodě nebo stromu blízko k jinému, pak z pokusů vyhraje ten nejdál od ostatních.
            for (int attempt = 0; attempt < 40 && gap < wanted; attempt++) {
                angle = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
                distance = radius * Math.sqrt(ThreadLocalRandom.current().nextDouble(0.06, 1));
                Location other = spot(world, center.x + (int) (Math.cos(angle) * distance), center.z + (int) (Math.sin(angle) * distance));
                double otherGap = other == null ? -1 : gap(other, result);
                if (otherGap > gap) {
                    place = other;
                    gap = otherGap;
                }
            }
            if (place == null) return null;
            place.setYaw((float) Math.toDegrees(Math.atan2(place.getX() - center.x, center.z - place.getZ())));
            result.add(place);
        }
        return result;
    }

    private static double gap(Location place, List<Location> others) {
        double best = Double.MAX_VALUE;
        for (Location other : others) best = Math.min(best, other.distance(place));
        return best;
    }

    /** Střed bloku na povrchu v lobby. Na rohu bloku by se hráč mohl udusit ve vedlejší stěně. */
    static Location lobby(World world) {
        Location spawn = world.getSpawnLocation();
        Block ground = world.getHighestBlockAt(spawn.getBlockX(), spawn.getBlockZ(), HeightMap.MOTION_BLOCKING_NO_LEAVES);
        return ground.getLocation().add(0.5, 1, 0.5);
    }

    /** Místo pro dalšího spoluhráče pár bloků vedle, aby nestáli všichni v sobě. */
    static Location beside(Location base, int index) {
        if (index == 0) return base;
        double angle = index * 2.399963;
        double distance = 1.3 * Math.sqrt(index);
        Block ground = base.getWorld().getHighestBlockAt(base.getBlockX() + (int) Math.round(Math.cos(angle) * distance),
                base.getBlockZ() + (int) Math.round(Math.sin(angle) * distance), HeightMap.MOTION_BLOCKING_NO_LEAVES);
        if (!GROUND.contains(ground.getType()) || Math.abs(ground.getY() + 1 - base.getBlockY()) > 2) return base;
        Location place = stand(ground);
        if (place == null) return base;
        place.setYaw(base.getYaw());
        return place;
    }

    private static Location spot(World world, int x, int z) {
        for (int r = 0; r <= 10; r++) {
            for (int[] step : ring(r)) {
                Block ground = world.getHighestBlockAt(x + step[0] * 4, z + step[1] * 4, HeightMap.MOTION_BLOCKING_NO_LEAVES);
                if (!GROUND.contains(ground.getType()) || !flat(ground)) continue;
                Location place = stand(ground);
                if (place != null) return place;
            }
        }
        return null;
    }

    /** Odstraní trávu a květiny nad zemí a vrátí místo, jen pokud se tam hráč vejde. */
    private static Location stand(Block ground) {
        Block feet = ground.getRelative(0, 1, 0);
        for (Block block : List.of(feet.getRelative(0, 1, 0), feet)) {
            if (!block.getType().isAir() && block.isPassable() && !block.isLiquid()) block.setType(Material.AIR, false);
            if (!block.getType().isAir()) return null;
        }
        return feet.getLocation().add(0.5, 0, 0.5);
    }

    private static boolean flat(Block ground) {
        for (int[] d : new int[][] {{3, 0}, {-3, 0}, {0, 3}, {0, -3}}) {
            Block near = ground.getWorld().getHighestBlockAt(ground.getX() + d[0], ground.getZ() + d[1], HeightMap.MOTION_BLOCKING_NO_LEAVES);
            if (near.isLiquid() || Math.abs(near.getY() - ground.getY()) > 3) return false;
        }
        return true;
    }
}
