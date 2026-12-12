package dev.buildify;

import org.bukkit.Color;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

/** Draws the edges of a box with dust particles, visible only to one player. */
public final class ParticleBox {
    private ParticleBox() {}

    public static void draw(Player p, double x1, double y1, double z1,
                            double x2, double y2, double z2, Color color) {
        Particle.DustOptions opt = new Particle.DustOptions(color, 1.3f);
        double dx = x2 - x1, dy = y2 - y1, dz = z2 - z1;
        double step = Math.max(0.5, 4 * (dx + dy + dz) / 400.0);

        edge(p, opt, x1, y1, z1, x2, y1, z1, step);
        edge(p, opt, x1, y1, z2, x2, y1, z2, step);
        edge(p, opt, x1, y2, z1, x2, y2, z1, step);
        edge(p, opt, x1, y2, z2, x2, y2, z2, step);

        edge(p, opt, x1, y1, z1, x1, y2, z1, step);
        edge(p, opt, x2, y1, z1, x2, y2, z1, step);
        edge(p, opt, x1, y1, z2, x1, y2, z2, step);
        edge(p, opt, x2, y1, z2, x2, y2, z2, step);

        edge(p, opt, x1, y1, z1, x1, y1, z2, step);
        edge(p, opt, x2, y1, z1, x2, y1, z2, step);
        edge(p, opt, x1, y2, z1, x1, y2, z2, step);
        edge(p, opt, x2, y2, z1, x2, y2, z2, step);
    }

    private static void edge(Player p, Particle.DustOptions opt,
                             double ax, double ay, double az, double bx, double by, double bz, double step) {
        double len = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
        int n = Math.max(1, (int) Math.ceil(len / step));
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            p.spawnParticle(Particle.DUST, ax + (bx - ax) * t, ay + (by - ay) * t, az + (bz - az) * t,
                    1, 0, 0, 0, 0, opt);
        }
    }
}
