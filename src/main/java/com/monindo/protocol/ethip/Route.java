package com.monindo.protocol.ethip;

import java.util.List;

/**
 * The hops from the addressed node to the node that executes a request. An empty route means the addressed node.
 *
 * @param hops port segments in order
 */
public record Route(List<CipPath.Port> hops) {

    /** Largest number of hops. */
    public static final int MAX_HOPS = 8;

    private static final Route NONE = new Route(List.of());

    /** Copies the hops. */
    public Route {
        hops = List.copyOf(hops);
        if (hops.size() > MAX_HOPS) {
            throw new IllegalArgumentException("too many hops");
        }
    }

    /**
     * No routing.
     *
     * @return the empty route
     */
    public static Route none() {
        return NONE;
    }

    /**
     * The route through the backplane (port 1) to a controller slot.
     *
     * @param slot slot number, 0 to 255
     * @return the route
     */
    public static Route backplane(int slot) {
        if (slot < 0 || slot > 255) {
            throw new IllegalArgumentException("slot out of range: " + slot);
        }
        return new Route(List.of(new CipPath.Port(1, CipData.of(new byte[] {(byte) slot}))));
    }

    /**
     * Returns whether the route is empty.
     *
     * @return {@code true} without hop
     */
    public boolean isEmpty() {
        return hops.isEmpty();
    }
}
