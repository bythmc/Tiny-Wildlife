package com.tinywildlife.population;

import com.tinywildlife.creature.Creature;
import com.tinywildlife.ecology.SpeciesDef;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;

/** Grilla de celdas de 8 bloques para preguntar "quien hay cerca" sin recorrer todas las entidades. */
public final class SpatialGrid {
    private static final int CELL_SHIFT = 3;
    /** Las celdas que quedaron vacias se acumulan al moverse el jugador; pasado este numero se tiran todas. */
    private static final int PRUNE_THRESHOLD = 256;

    private final Long2ObjectOpenHashMap<ArrayList<Creature>> cells = new Long2ObjectOpenHashMap<>();

    public void rebuild(List<Creature> all) {
        if (cells.size() > PRUNE_THRESHOLD) {
            cells.clear();
        } else {
            for (ArrayList<Creature> cell : cells.values()) {
                cell.clear();
            }
        }
        for (int i = 0; i < all.size(); i++) {
            insert(all.get(i));
        }
    }

    public void insert(Creature c) {
        long key = key(Mth.floor(c.x) >> CELL_SHIFT, Mth.floor(c.z) >> CELL_SHIFT);
        ArrayList<Creature> cell = cells.get(key);
        if (cell == null) {
            cell = new ArrayList<>(4);
            cells.put(key, cell);
        }
        cell.add(c);
    }

    public int count(double x, double z, double radius, SpeciesDef species) {
        double radiusSq = radius * radius;
        int found = 0;
        int minCellX = Mth.floor(x - radius) >> CELL_SHIFT;
        int maxCellX = Mth.floor(x + radius) >> CELL_SHIFT;
        int minCellZ = Mth.floor(z - radius) >> CELL_SHIFT;
        int maxCellZ = Mth.floor(z + radius) >> CELL_SHIFT;
        for (int cx = minCellX; cx <= maxCellX; cx++) {
            for (int cz = minCellZ; cz <= maxCellZ; cz++) {
                ArrayList<Creature> cell = cells.get(key(cx, cz));
                if (cell == null) {
                    continue;
                }
                for (int i = 0; i < cell.size(); i++) {
                    Creature c = cell.get(i);
                    if (c.species != species) {
                        continue;
                    }
                    double dx = c.x - x;
                    double dz = c.z - z;
                    if (dx * dx + dz * dz <= radiusSq) {
                        found++;
                    }
                }
            }
        }
        return found;
    }

    public boolean anyWithin(double x, double z, double distance) {
        double distanceSq = distance * distance;
        int minCellX = Mth.floor(x - distance) >> CELL_SHIFT;
        int maxCellX = Mth.floor(x + distance) >> CELL_SHIFT;
        int minCellZ = Mth.floor(z - distance) >> CELL_SHIFT;
        int maxCellZ = Mth.floor(z + distance) >> CELL_SHIFT;
        for (int cx = minCellX; cx <= maxCellX; cx++) {
            for (int cz = minCellZ; cz <= maxCellZ; cz++) {
                ArrayList<Creature> cell = cells.get(key(cx, cz));
                if (cell == null) {
                    continue;
                }
                for (int i = 0; i < cell.size(); i++) {
                    Creature c = cell.get(i);
                    double dx = c.x - x;
                    double dz = c.z - z;
                    if (dx * dx + dz * dz <= distanceSq) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Igual que count, pero la distancia es en 3D: en una cueva hay entidades en pisos distintos del mismo lugar. */
    public int count(double x, double y, double z, double radius, SpeciesDef species) {
        double radiusSq = radius * radius;
        int found = 0;
        int minCellX = Mth.floor(x - radius) >> CELL_SHIFT;
        int maxCellX = Mth.floor(x + radius) >> CELL_SHIFT;
        int minCellZ = Mth.floor(z - radius) >> CELL_SHIFT;
        int maxCellZ = Mth.floor(z + radius) >> CELL_SHIFT;
        for (int cx = minCellX; cx <= maxCellX; cx++) {
            for (int cz = minCellZ; cz <= maxCellZ; cz++) {
                ArrayList<Creature> cell = cells.get(key(cx, cz));
                if (cell == null) {
                    continue;
                }
                for (int i = 0; i < cell.size(); i++) {
                    Creature c = cell.get(i);
                    if (c.species != species) {
                        continue;
                    }
                    double dx = c.x - x;
                    double dy = c.y - y;
                    double dz = c.z - z;
                    if (dx * dx + dy * dy + dz * dz <= radiusSq) {
                        found++;
                    }
                }
            }
        }
        return found;
    }

    public boolean anyWithin(double x, double y, double z, double distance) {
        double distanceSq = distance * distance;
        int minCellX = Mth.floor(x - distance) >> CELL_SHIFT;
        int maxCellX = Mth.floor(x + distance) >> CELL_SHIFT;
        int minCellZ = Mth.floor(z - distance) >> CELL_SHIFT;
        int maxCellZ = Mth.floor(z + distance) >> CELL_SHIFT;
        for (int cx = minCellX; cx <= maxCellX; cx++) {
            for (int cz = minCellZ; cz <= maxCellZ; cz++) {
                ArrayList<Creature> cell = cells.get(key(cx, cz));
                if (cell == null) {
                    continue;
                }
                for (int i = 0; i < cell.size(); i++) {
                    Creature c = cell.get(i);
                    double dx = c.x - x;
                    double dy = c.y - y;
                    double dz = c.z - z;
                    if (dx * dx + dy * dy + dz * dz <= distanceSq) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * La presa (especie con prey) mas cercana en 3D dentro de radius, o null. Para que otras especies la busquen; la mosca
     * lo es. Sin asignaciones: recorre las celdas que toca el radio.
     */
    public Creature nearestPrey(double x, double y, double z, double radius) {
        double bestSq = radius * radius;
        Creature best = null;
        int minCellX = Mth.floor(x - radius) >> CELL_SHIFT;
        int maxCellX = Mth.floor(x + radius) >> CELL_SHIFT;
        int minCellZ = Mth.floor(z - radius) >> CELL_SHIFT;
        int maxCellZ = Mth.floor(z + radius) >> CELL_SHIFT;
        for (int cx = minCellX; cx <= maxCellX; cx++) {
            for (int cz = minCellZ; cz <= maxCellZ; cz++) {
                ArrayList<Creature> cell = cells.get(key(cx, cz));
                if (cell == null) {
                    continue;
                }
                for (int i = 0; i < cell.size(); i++) {
                    Creature c = cell.get(i);
                    if (!c.species.prey()) {
                        continue;
                    }
                    double dx = c.x - x;
                    double dy = c.y - y;
                    double dz = c.z - z;
                    double distSq = dx * dx + dy * dy + dz * dz;
                    if (distSq <= bestSq) {
                        bestSq = distSq;
                        best = c;
                    }
                }
            }
        }
        return best;
    }

    /**
     * Llena out con las de esa especie a radius en 3D (hasta out.length) y devuelve cuantas. Sin asignaciones: el arreglo lo pone
     * quien pregunta y lo reutiliza.
     */
    public int collect(double x, double y, double z, double radius, SpeciesDef species, Creature[] out) {
        double radiusSq = radius * radius;
        int found = 0;
        int minCellX = Mth.floor(x - radius) >> CELL_SHIFT;
        int maxCellX = Mth.floor(x + radius) >> CELL_SHIFT;
        int minCellZ = Mth.floor(z - radius) >> CELL_SHIFT;
        int maxCellZ = Mth.floor(z + radius) >> CELL_SHIFT;
        for (int cx = minCellX; cx <= maxCellX; cx++) {
            for (int cz = minCellZ; cz <= maxCellZ; cz++) {
                ArrayList<Creature> cell = cells.get(key(cx, cz));
                if (cell == null) {
                    continue;
                }
                for (int i = 0; i < cell.size() && found < out.length; i++) {
                    Creature c = cell.get(i);
                    if (c.species != species) {
                        continue;
                    }
                    double dx = c.x - x;
                    double dy = c.y - y;
                    double dz = c.z - z;
                    if (dx * dx + dy * dy + dz * dz <= radiusSq) {
                        out[found++] = c;
                    }
                }
            }
        }
        return found;
    }

    private static long key(int cellX, int cellZ) {
        return ((long) cellX << 32) | (cellZ & 0xFFFFFFFFL);
    }
}
